package com.wind.ggbond.classtime.widget

import android.appwidget.*
import android.content.ComponentName
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.toArgb
import androidx.glance.appwidget.*
import androidx.datastore.preferences.core.edit
import androidx.test.platform.app.InstrumentationRegistry
import com.wind.ggbond.classtime.MainActivity
import com.wind.ggbond.classtime.data.repository.TimetableQuery
import com.wind.ggbond.classtime.data.local.entity.*
import com.wind.ggbond.classtime.domain.usecase.TimetableResolver
import com.wind.ggbond.classtime.widget.data.WidgetDatabaseProvider
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import com.wind.ggbond.classtime.widget.preferences.WidgetPreferencesManager
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.*

class WidgetRenderingTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val output get() = File(context.filesDir, "refinement-review").apply { mkdirs() }

    @OptIn(ExperimentalGlanceRemoteViewsApi::class)
    @Test fun 预览由正式布局生成且包含课程与时间() = runBlocking {
        for (dark in listOf(false, true)) for (type in WidgetPinHelper.WidgetType.entries) {
            val size = WidgetPreview.size(type)
            val configuration = Configuration(context.resources.configuration).apply {
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                    if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            }
            val themed = context.createConfigurationContext(configuration)
            val remote = GlanceRemoteViews().compose(themed, size) { WidgetPreview.Content(type) }.remoteViews
            compose.runOnUiThread {
                val parent = FrameLayout(compose.activity)
                val view = remote.apply(themed, parent)
                val text = texts(view).joinToString(" ")
                assertTrue("${type.name} 预览不能是空壳：$text", text.contains(if (type == WidgetPinHelper.WidgetType.NEXT_CLASS) "EDA" else "嵌入式"))
                render(view, size, "${type.name.lowercase()}${if (dark) "-dark" else ""}-preview.png")
                if (type == WidgetPinHelper.WidgetType.WEEK_GRID) {
                    val names = WidgetPreview.state.snapshot!!.timetable.week(1).map { it.course.courseName }.toSet()
                    fun checkTitle(child: View) {
                        if (child is TextView && child.text.toString() in names) {
                            val layout = child.layout
                            assertTrue("周网格课名不应省略：${child.text}", (0 until layout.lineCount).all { layout.getEllipsisCount(it) == 0 })
                            assertTrue("课名需要完整高度：${child.text}", layout.getLineBottom(layout.lineCount - 1) <= child.height - child.paddingTop - child.paddingBottom + 1)
                        }
                        if (child is TextView && child.text.toString() in setOf("11", "12")) {
                            assertTrue("第${child.text}节的行高不能裁掉节号", child.height >= child.lineHeight)
                            assertTrue("第${child.text}节节号不能省略", (0 until child.layout.lineCount).all { child.layout.getEllipsisCount(it) == 0 })
                        }
                        if (child is ViewGroup) for (index in 0 until child.childCount) checkTitle(child.getChildAt(index))
                    }
                    checkTitle(view)
                }
            }
        }
    }

    @Test fun 系统边界闹钟自动切课且进度只局部更新() = runBlocking {
        val db = WidgetDatabaseProvider.getDatabase(context)
        val previous = db.scheduleDao().getCurrentSchedule()
        val now = LocalDateTime.now()
        val today = now.toLocalDate()
        val monday = today.minusDays(today.dayOfWeek.value - 1L)
        val scheduleId = db.scheduleDao().insertSchedule(Schedule(name = "系统时钟验收", startDate = monday, endDate = monday.plusWeeks(20)))
        val host = AppWidgetHost(compose.activity, 72308)
        val manager = AppWidgetManager.getInstance(context)
        var id = AppWidgetManager.INVALID_APPWIDGET_ID
        var frame: FrameLayout? = null
        val dataStore = com.wind.ggbond.classtime.data.datastore.DataStoreManager.getSettingsDataStore(context)
        val themeKeys = com.wind.ggbond.classtime.data.datastore.DataStoreManager.SettingsKeys
        val themePrefs = dataStore.data.first()
        val originalWallpaperJson = themePrefs[themeKeys.BACKGROUNDS_JSON_KEY]
        val wallpaperIdKey = androidx.datastore.preferences.core.stringPreferencesKey("active_background_id")
        val originalWallpaperId = themePrefs[wallpaperIdKey]
        val originalWallpaperEnabled = themePrefs[themeKeys.USE_DYNAMIC_THEME_KEY] ?: false
        val defaultColorsKey = androidx.datastore.preferences.core.stringPreferencesKey("default_theme_course_colors")
        val originalDefaultColors = themePrefs[defaultColorsKey]
        try {
            val base = Course(scheduleId = scheduleId, courseName = "正在上的课程", classroom = "综合实训室", dayOfWeek = today.dayOfWeek.value,
                startSection = 1, sectionCount = 2, weeks = listOf(1), reminderEnabled = false,
                customStartTime = now.minusMinutes(3).toLocalTime(), customEndTime = now.plusSeconds(18).toLocalTime())
            db.courseDao().insertCourses(listOf(base, base.copy(courseName = "接下来的课程", startSection = 3,
                customStartTime = now.plusSeconds(28).toLocalTime(), customEndTime = now.plusMinutes(5).toLocalTime())))
            db.scheduleDao().switchCurrentSchedule(scheduleId)
            val cardColors = mapOf(base.courseName to "#D65364", "接下来的课程" to "#36A87A")
            compose.activity.backgroundThemeManager.setManualCourseColors(scheduleId, cardColors)
            id = host.allocateAppWidgetId()
            val size = DpSize(300.dp, 190.dp)
            val options = Bundle().apply {
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 300); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 300)
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 190); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 190)
            }
            assertTrue(manager.bindAppWidgetIdIfAllowed(id, ComponentName(context, NextClassWidgetReceiver::class.java), options))
            lateinit var view: AppWidgetHostView
            compose.runOnUiThread {
                host.startListening()
                view = host.createView(compose.activity, id, manager.getAppWidgetInfo(id)).apply { setPadding(0, 0, 0, 0) }
                frame = FrameLayout(compose.activity)
                compose.activity.addContentView(frame, ViewGroup.LayoutParams(-1, -1))
                val density = context.resources.displayMetrics.density
                frame!!.addView(view, FrameLayout.LayoutParams(
                    (size.width.value * density).toInt(), (size.height.value * density).toInt()))
            }
            WidgetRefreshHelper.refreshNow(context)
            awaitView("上课中提前显示下一门课程卡片") {
                !view.isLayoutRequested && view.width > 0 &&
                    texts(view).containsAll(listOf("上课中", "接下来的课程"))
            }
            var progress = 0
            compose.runOnUiThread {
                val countdown = view.findViewById<TextView>(com.wind.ggbond.classtime.R.id.widget_countdown)
                assertEquals("正在上课时保留分钟倒计时", "1", countdown.text.toString())
                assertEquals("分钟单位独立排版", "分钟", view.findViewById<TextView>(com.wind.ggbond.classtime.R.id.widget_countdown_minute_unit).text.toString())
                val currentAccent = widgetAccent(parseCourseColor(cardColors.getValue(base.courseName)), isWidgetDark(context)).toArgb()
                val nextAccent = widgetAccent(parseCourseColor(cardColors.getValue("接下来的课程")), isWidgetDark(context)).toArgb()
                assertEquals("倒计时跟随用户设置的当前课程颜色", currentAccent, countdown.currentTextColor)
                assertEquals("分钟单位跟随用户设置的当前课程颜色", currentAccent,
                    view.findViewById<TextView>(com.wind.ggbond.classtime.R.id.widget_countdown_minute_unit).currentTextColor)
                progress = progressFillPixels(view, currentAccent)
                assertTrue("进度条保留当前课程的颜色和进度", progress > 0)
                assertEquals("课程卡片色条提前使用下一门课程颜色", nextAccent, courseStripeColor(view))
                render(view, size, "next-before-boundary-host.png")
            }
            kotlinx.coroutines.delay(1000)
            WidgetRefreshHelper.onClock(context, minuteTick = true)
            val currentAccent = widgetAccent(parseCourseColor(cardColors.getValue(base.courseName)), isWidgetDark(context)).toArgb()
            awaitView("局部更新应推进同色进度条") { progressFillPixels(view, currentAccent) > progress }
            // 以下等待期间不调用刷新，验证系统 AlarmManager 真正送达了上下课边界。
            awaitView("下课后自动显示下一门，不能停留在上一门") { texts(view).containsAll(listOf("即将上课", "接下来的课程")) }
            awaitView("到点自动进入上课状态") { texts(view).containsAll(listOf("上课中", "接下来的课程")) }
            compose.runOnUiThread {
                val nextAccent = widgetAccent(parseCourseColor(cardColors.getValue("接下来的课程")), isWidgetDark(context)).toArgb()
                assertEquals("切课后倒计时跟随下一门课程颜色", nextAccent,
                    view.findViewById<TextView>(com.wind.ggbond.classtime.R.id.widget_countdown).currentTextColor)
            }
            // 课程刚开始时进度为0，等出可见进度后再确认分钟级局部更新使用同一课程色。
            kotlinx.coroutines.delay(2000)
            WidgetRefreshHelper.onClock(context, minuteTick = true)
            val nextAccent = widgetAccent(parseCourseColor(cardColors.getValue("接下来的课程")), isWidgetDark(context)).toArgb()
            awaitView("切课后进度条使用下一门课程颜色") { progressFillPixels(view, nextAccent) > 0 }
            compose.runOnUiThread { render(view, size, "next-boundary-host.png") }
        } finally {
            // 必须先解绑再停止监听：系统在仍有已绑定 id 时停止监听会去解析 provider 并抛 NPE。
            compose.runOnUiThread { frame?.let { (it.parent as? ViewGroup)?.removeView(it) } }
            if (id != AppWidgetManager.INVALID_APPWIDGET_ID) runCatching { host.deleteAppWidgetId(id) }
            runCatching { compose.runOnUiThread { host.stopListening() } }
            compose.activity.backgroundThemeManager.setManualCourseColors(scheduleId,
                mapOf("正在上的课程" to null, "接下来的课程" to null))
            dataStore.edit { prefs ->
                if (originalWallpaperJson == null) prefs.remove(themeKeys.BACKGROUNDS_JSON_KEY) else prefs[themeKeys.BACKGROUNDS_JSON_KEY] = originalWallpaperJson!!
                if (originalWallpaperId == null) prefs.remove(wallpaperIdKey) else prefs[wallpaperIdKey] = originalWallpaperId
                prefs[themeKeys.USE_DYNAMIC_THEME_KEY] = originalWallpaperEnabled
                if (originalDefaultColors == null) prefs.remove(defaultColorsKey) else prefs[defaultColorsKey] = originalDefaultColors
            }
            db.scheduleDao().getScheduleById(scheduleId)?.let { db.scheduleDao().deleteSchedule(it) }
            previous?.let { db.scheduleDao().switchCurrentSchedule(it.id) }
            WidgetRefreshHelper.refreshNow(context)
        }
    }

    @OptIn(ExperimentalGlanceRemoteViewsApi::class)
    @Test fun 正在上课但没有后续课程时卡片和两种强调色都留在当前课() = runBlocking {
        val source = WidgetPreview.state.snapshot!!
        val now = WidgetPreview.date.atTime(8, 45)
        val currentCourse = source.timetable.day(now.toLocalDate())
            .first { it.course.courseName == "嵌入式技术及应用" }.course
        val resolver = TimetableResolver(source.timetable.schedule, listOf(currentCourse), emptyList(),
            source.timetable.times(now.toLocalDate()))
        val courseColor = "#D65364"
        val state = WidgetLoad(TimetableQuery.Snapshot(resolver, mapOf(currentCourse.courseName to courseColor)))
        val size = DpSize(300.dp, 190.dp)
        val lightConfiguration = Configuration(context.resources.configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_NO
        }
        val themed = context.createConfigurationContext(lightConfiguration)
        val remote = GlanceRemoteViews().compose(themed, size) {
            androidx.glance.GlanceTheme { NextWidgetContent(state, now) }
        }.remoteViews

        compose.runOnUiThread {
            val view = remote.apply(themed, FrameLayout(compose.activity))
            render(view, size, "next-no-following-course.png")
            assertTrue(texts(view).containsAll(listOf("上课中", "嵌入式技术及应用")))
            assertFalse("无后续课程时不能显示别的课程", texts(view).any { it == "C语言复习" || it == "EDA技术与应用" })
            val expectedAccent = widgetAccent(parseCourseColor(courseColor), isWidgetDark(themed)).toArgb()
            assertEquals("倒计时跟随当前课程", expectedAccent,
                view.findViewById<TextView>(com.wind.ggbond.classtime.R.id.widget_countdown).currentTextColor)
            assertTrue("当前课程进度仍可见", progressFillPixels(view, expectedAccent) > 0)
            assertEquals("没有下一课时色条继续使用当前课程颜色", expectedAccent, courseStripeColor(view))
        }
    }

    @OptIn(ExperimentalGlanceRemoteViewsApi::class)
    @Test fun 十轮课程状态与配色场景连续通过() = runBlocking {
        data class Scenario(
            val name: String,
            val state: WidgetLoad,
            val now: LocalDateTime,
            val timerCourse: String,
            val cardCourse: String,
            val status: String,
            val countdown: String,
            val progressing: Boolean,
        )

        val source = WidgetPreview.state.snapshot!!
        val date = WidgetPreview.date
        val day = source.timetable.day(date)
        val current = day.first { it.course.courseName == "嵌入式技术及应用" }.course
        val upcoming = day.first { it.course.courseName == "C语言复习" }.course
        val currentColor = "#D65364"
        val upcomingColor = "#36A87A"
        val coloredState = WidgetLoad(TimetableQuery.Snapshot(source.timetable,
            mapOf(current.courseName to currentColor, upcoming.courseName to upcomingColor)))
        val onlyCurrentResolver = TimetableResolver(source.timetable.schedule, listOf(current), emptyList(),
            source.timetable.times(date))
        val onlyCurrentState = WidgetLoad(TimetableQuery.Snapshot(onlyCurrentResolver,
            mapOf(current.courseName to currentColor)))
        val scenarios = listOf(
            Scenario("上课且有下一课", coloredState, date.atTime(8, 45), current.courseName, upcoming.courseName,
                "上课中", "75", progressing = true),
            Scenario("上课但当天没有后续课", onlyCurrentState, date.atTime(8, 45), current.courseName, current.courseName,
                "上课中", "75", progressing = true),
            Scenario("未上课等待下一课", coloredState, date.atTime(10, 10), upcoming.courseName, upcoming.courseName,
                "即将上课", "10", progressing = false),
            Scenario("刚过上一课下课边界", coloredState, date.atTime(10, 0), upcoming.courseName, upcoming.courseName,
                "即将上课", "20", progressing = false),
        )

        for (round in 1..10) {
            val dark = round % 2 == 0
            val size = if (round % 3 == 0) DpSize(180.dp, 110.dp) else DpSize(300.dp, 190.dp)
            val fontScale = if (round % 4 == 0) 1.2f else 1f
            val configuration = Configuration(context.resources.configuration).apply {
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                    if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
                this.fontScale = fontScale
            }
            val themed = context.createConfigurationContext(configuration)
            for (scenario in scenarios) {
                val remote = GlanceRemoteViews().compose(themed, size) {
                    androidx.glance.GlanceTheme { NextWidgetContent(scenario.state, scenario.now) }
                }.remoteViews
                compose.runOnUiThread {
                    val view = remote.apply(themed, FrameLayout(compose.activity))
                    layoutView(view, size)
                    assertTrue("第${round}轮 ${scenario.name}：状态或课程名错误 ${texts(view)}",
                        texts(view).containsAll(listOf(scenario.status, scenario.cardCourse)))
                    val timerAccent = widgetAccent(parseCourseColor(
                        if (scenario.timerCourse == current.courseName) currentColor else upcomingColor
                    ), dark).toArgb()
                    val cardAccent = widgetAccent(parseCourseColor(
                        if (scenario.cardCourse == current.courseName) currentColor else upcomingColor
                    ), dark).toArgb()
                    val countdown = view.findViewById<TextView>(com.wind.ggbond.classtime.R.id.widget_countdown)
                    assertEquals("第${round}轮 ${scenario.name}：倒计时值", scenario.countdown, countdown.text.toString())
                    assertEquals("第${round}轮 ${scenario.name}：倒计时颜色只跟计时课程", timerAccent, countdown.currentTextColor)
                    assertEquals("第${round}轮 ${scenario.name}：侧边色条跟卡片课程", cardAccent, courseStripeColor(view))
                    if (scenario.progressing) {
                        assertTrue("第${round}轮 ${scenario.name}：进度条保留计时课程颜色",
                            progressFillPixels(view, timerAccent) > 0)
                        if (timerAccent != cardAccent) assertEquals("第${round}轮 ${scenario.name}：进度不跟随下一课换色",
                            0, progressFillPixels(view, cardAccent))
                    } else {
                        assertNull("第${round}轮 ${scenario.name}：未上课不显示进度条",
                            view.findViewById<ImageView>(com.wind.ggbond.classtime.R.id.widget_course_progress))
                    }
                    if (round == 1) render(view, size, "next-scenarios-${scenario.name}.png")
                }
            }
        }
    }

    @OptIn(ExperimentalGlanceRemoteViewsApi::class)
    @Test fun 下节课在最小尺寸深色和大字号中保持内容层级() = runBlocking {
        data class Case(val name: String, val size: DpSize, val dark: Boolean = false, val font: Float = 1f)
        for (case in listOf(Case("next-minimum-preview", DpSize(180.dp, 110.dp)),
            Case("next-dark-preview", DpSize(300.dp, 190.dp), dark = true),
            Case("next-large-font-preview", DpSize(300.dp, 250.dp), font = 1.3f))) {
            val configuration = Configuration(context.resources.configuration).apply {
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                    if (case.dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
                fontScale = case.font
            }
            val themed = context.createConfigurationContext(configuration)
            val remote = GlanceRemoteViews().compose(themed, case.size) {
                androidx.glance.GlanceTheme { NextWidgetContent(WidgetPreview.state, WidgetPreview.now) }
            }.remoteViews
            compose.runOnUiThread {
                val view = remote.apply(themed, FrameLayout(compose.activity))
                render(view, case.size, "${case.name}.png")
                assertTrue(texts(view).containsAll(listOf("即将上课", "120", "分钟", "后上课", "EDA技术与应用", "7–10节", "14:30–17:50")))
                val countdown = view.findViewById<TextView>(com.wind.ggbond.classtime.R.id.widget_countdown)
                val courseColor = WidgetPreview.state.snapshot!!.colors["EDA技术与应用"]
                val expectedAccent = widgetAccent(parseCourseColor(courseColor), case.dark).toArgb()
                assertEquals("倒计时使用当前课程卡片的强调色", expectedAccent, countdown.currentTextColor)
                assertEquals("分钟单位与倒计时保持同色", expectedAccent,
                    view.findViewById<TextView>(com.wind.ggbond.classtime.R.id.widget_countdown_minute_unit).currentTextColor)
                assertEquals("非上课时色条与倒计时都跟随待上课程", expectedAccent, courseStripeColor(view))
                fun checkBounds(child: View, offset: Int = 0) {
                    val top = offset + child.top
                    if (child is TextView && child.text.isNotBlank()) {
                        assertTrue("${case.name} 的文字被上下裁切：${child.text}", top >= 0 && top + child.height <= view.height + 1)
                    }
                    if (child is ViewGroup) for (index in 0 until child.childCount) checkBounds(child.getChildAt(index), top)
                }
                checkBounds(view)
            }
        }
    }

    @Test fun 三类和旧大尺寸实例在真实桌面宿主中载入() = runBlocking {
        val db = WidgetDatabaseProvider.getDatabase(context)
        val previous = db.scheduleDao().getCurrentSchedule()
        val today = LocalDate.now()
        val monday = today.minusDays(today.dayOfWeek.value - 1L)
        val config = "widget-refinement-test"
        val scheduleId = db.scheduleDao().insertSchedule(Schedule(name = "小部件验收", startDate = monday, endDate = monday.plusWeeks(20), classTimeConfigName = config))
        val host = AppWidgetHost(compose.activity, 72307)
        val ids = mutableListOf<Int>()
        var frame: FrameLayout? = null
        try {
            db.classTimeDao().insertClassTimes((1..12).map { ClassTime(sectionNumber = it, configName = config,
                startTime = LocalTime.of(8, 0).plusMinutes((it - 1) * 50L), endTime = LocalTime.of(8, 40).plusMinutes((it - 1) * 50L)) })
            val base = Course(scheduleId = scheduleId, courseName = "嵌入式技术及应用", classroom = "电子产品开发综合实训室1", teacher = "教师", dayOfWeek = today.dayOfWeek.value,
                startSection = 1, sectionCount = 2, weeks = (1..20).toList(), reminderEnabled = false)
            val courseIds = db.courseDao().insertCourses(listOf(base, base.copy(courseName = "C语言复习", startSection = 3),
                base.copy(courseName = "EDA技术与应用", startSection = 7, sectionCount = 4,
                    customStartTime = LocalTime.now().plusMinutes(3), customEndTime = LocalTime.now().plusMinutes(40))))
            db.scheduleDao().switchCurrentSchedule(scheduleId)
            val manager = AppWidgetManager.getInstance(context)
            compose.runOnUiThread { host.startListening() }
            val cases = listOf(
                Triple(TodayCourseWidgetReceiver::class.java, DpSize(340.dp, 160.dp), "day-small"),
                Triple(TodayCourseWidgetReceiver::class.java, DpSize(340.dp, 300.dp), "day-large"),
                Triple(TodayCourseWidgetReceiver::class.java, DpSize(180.dp, 110.dp), "day-minimum"),
                Triple(NextClassWidgetReceiver::class.java, DpSize(250.dp, 170.dp), "next"),
                Triple(NextClassWidgetReceiver::class.java, DpSize(180.dp, 110.dp), "next-minimum"),
                Triple(WeekGridViewWidgetReceiver::class.java, DpSize(340.dp, 340.dp), "week"),
                Triple(LargeTodayCourseWidgetProvider::class.java, DpSize(340.dp, 300.dp), "legacy-large"),
                Triple(TomorrowCourseWidgetReceiver::class.java, DpSize(340.dp, 300.dp), "legacy-auto"))
            for ((provider, size, name) in cases) {
                val id = host.allocateAppWidgetId().also(ids::add)
                val options = Bundle().apply {
                    putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, size.width.value.toInt())
                    putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, size.width.value.toInt())
                    putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, size.height.value.toInt())
                    putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, size.height.value.toInt())
                }
                assertTrue("宿主需要系统绑定许可", manager.bindAppWidgetIdIfAllowed(id, ComponentName(context, provider), options))
                val widget = when (provider) {
                    NextClassWidgetReceiver::class.java -> NextClassWidget()
                    WeekGridViewWidgetReceiver::class.java -> WeekGridViewWidget()
                    else -> TodayCourseWidget()
                }
                var view: AppWidgetHostView? = null
                compose.runOnUiThread {
                    frame?.let { (it.parent as? ViewGroup)?.removeView(it) }
                    frame = FrameLayout(compose.activity).apply { setBackgroundColor(android.graphics.Color.rgb(210, 220, 225)) }
                    compose.activity.addContentView(frame, ViewGroup.LayoutParams(-1, -1))
                    // options 表示内容区域，测试宿主不再重复加系统默认的外围8dp。
                    view = host.createView(compose.activity, id, manager.getAppWidgetInfo(id)).apply { setPadding(0, 0, 0, 0) }
                    val density = context.resources.displayMetrics.density
                    frame!!.addView(view, FrameLayout.LayoutParams((size.width.value * density).toInt(), (size.height.value * density).toInt()).apply { topMargin = (70 * density).toInt() })
                }
                if (provider == NextClassWidgetReceiver::class.java) WidgetRefreshHelper.refreshNow(context)
                else widget.update(context, GlanceAppWidgetManager(context).getGlanceIdBy(id))
                val deadline = System.currentTimeMillis() + 60000
                var loaded = false
                while (!loaded && System.currentTimeMillis() < deadline) {
                    InstrumentationRegistry.getInstrumentation().waitForIdleSync()
                    compose.runOnUiThread { loaded = texts(view!!).any { it.contains("EDA") || it.contains("嵌入式") } }
                    if (!loaded) kotlinx.coroutines.delay(250)
                }
                compose.runOnUiThread {
                    val allText = texts(view!!).joinToString(" ")
                    render(view!!, size, "$name-host.png")
                    assertTrue("$name 未载入课程：$allText", loaded)
                    assertFalse("$name 布局加载失败", allText.contains("Problem loading"))
                    if (name == "week") {
                        assertTrue("周课表必须保留第11、12节", texts(view!!).containsAll(listOf("11", "12")))
                    }
                }
                assertTrue("共享数据必须保留连堂节次", WidgetDataProvider.current(context)!!.timetable.day(today).any { it.course.startSection == 7 && it.course.sectionCount == 4 })

                if (name == "day-large") {
                    val original = db.courseDao().getAllCoursesBySchedule(scheduleId).first().first { it.id == courseIds.first() }
                    db.courseDao().updateCourse(original.copy(courseName = "会话内更新课程"))
                    widget.update(context, GlanceAppWidgetManager(context).getGlanceIdBy(id))
                    awaitView("课程修改后必须刷新当前活跃会话") { texts(view!!).contains("会话内更新课程") }
                    db.courseDao().updateCourse(original)
                    awaitView("恢复后同一宿主仍应刷新") { texts(view!!).contains(original.courseName) }

                    val rows = db.courseDao().getAllCoursesBySchedule(scheduleId).first()
                    rows.forEach { db.courseDao().updateCourse(it.copy(customStartTime = LocalTime.MIDNIGHT, customEndTime = LocalTime.of(0, 1))) }
                    WidgetPreferencesManager.setShowTomorrow(context, id, true)
                    widget.update(context, GlanceAppWidgetManager(context).getGlanceIdBy(id))
                    awaitView("保存选项后立即显示明日") { texts(view!!).contains("明日") && texts(view!!).contains("明日无课") }
                    WidgetPreferencesManager.setShowTomorrow(context, id, false)
                    awaitView("关闭选项后立即恢复今天") { texts(view!!).contains(original.courseName) }
                    rows.forEach { db.courseDao().updateCourse(it) }
                    WidgetPreferencesManager.remove(context, id)
                }
            }
        } finally {
            // 必须先解绑再停止监听：系统在仍有已绑定 id 时停止监听会去解析 provider 并抛 NPE。
            compose.runOnUiThread { frame?.let { (it.parent as? ViewGroup)?.removeView(it) } }
            ids.forEach { runCatching { host.deleteAppWidgetId(it) } }
            runCatching { compose.runOnUiThread { host.stopListening() } }
            db.scheduleDao().getScheduleById(scheduleId)?.let { db.scheduleDao().deleteSchedule(it) }
            db.classTimeDao().deleteAllByConfig(config)
            previous?.let { db.scheduleDao().switchCurrentSchedule(it.id) }
        }
    }

    private suspend fun awaitView(message: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 30000
        var matched = false
        while (!matched && System.currentTimeMillis() < deadline) {
            compose.runOnUiThread { matched = condition() }
            if (!matched) kotlinx.coroutines.delay(150)
        }
        assertTrue(message, matched)
    }

    private fun texts(view: View): List<String> = buildList {
        if (view is TextView) add(view.text.toString())
        if (view is ViewGroup) for (index in 0 until view.childCount) addAll(texts(view.getChildAt(index)))
    }
    private fun progressFillPixels(view: View, accent: Int): Int {
        val image = view.findViewById<ImageView>(com.wind.ggbond.classtime.R.id.widget_course_progress)
        val bitmap = (image.drawable as BitmapDrawable).bitmap
        val row = bitmap.height / 2
        return (0 until bitmap.width).count { bitmap.getPixel(it, row) == accent }
    }
    private fun courseStripeColor(view: View): Int {
        val density = context.resources.displayMetrics.density
        var result: Int? = null
        fun find(child: View) {
            if (child is ImageView && child.width in 1..(8 * density).toInt() && child.height > (20 * density).toInt()) {
                val bitmap = Bitmap.createBitmap(child.width, child.height, Bitmap.Config.ARGB_8888)
                child.draw(Canvas(bitmap))
                result = bitmap.getPixel(bitmap.width / 2, bitmap.height / 2)
                bitmap.recycle()
            }
            if (child is ViewGroup) for (index in 0 until child.childCount) find(child.getChildAt(index))
        }
        find(view)
        return requireNotNull(result) { "未找到竖向课程色条" }
    }
    private fun render(view: View, size: DpSize, name: String) {
        layoutView(view, size)
        val density = context.resources.displayMetrics.density
        val width = (size.width.value * density).toInt()
        val height = (size.height.value * density).toInt()
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File(output, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }
    private fun layoutView(view: View, size: DpSize) {
        val density = context.resources.displayMetrics.density
        val width = (size.width.value * density).toInt()
        val height = (size.height.value * density).toInt()
        view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, width, height)
    }
}
