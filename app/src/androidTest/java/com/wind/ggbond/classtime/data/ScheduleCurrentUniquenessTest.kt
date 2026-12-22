package com.wind.ggbond.classtime.data

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.wind.ggbond.classtime.data.local.database.CourseDatabase
import com.wind.ggbond.classtime.data.local.entity.Schedule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

/**
 * 当前课表唯一性：无论从哪条写入路径进来，最多只能有一行 isCurrent=1。
 */
class ScheduleCurrentUniquenessTest {
    private lateinit var db: CourseDatabase

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, CourseDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() = db.close()

    private fun schedule(name: String, current: Boolean = false) = Schedule(
        name = name,
        startDate = LocalDate.of(2026, 9, 7),
        endDate = LocalDate.of(2027, 1, 24),
        totalWeeks = 20,
        isCurrent = current
    )

    private suspend fun currentCount(): Int =
        db.scheduleDao().getAllSchedulesList().count { it.isCurrent }

    @Test
    fun 切换当前课表后只剩一张_current() = runBlocking {
        val first = db.scheduleDao().insertCurrentSchedule(schedule("第一张"))
        val second = db.scheduleDao().insertCurrentSchedule(schedule("第二张"))

        assertEquals(1, currentCount())
        assertEquals(second, db.scheduleDao().getCurrentSchedule()?.id)

        db.scheduleDao().switchCurrentSchedule(first)
        assertEquals(1, currentCount())
        assertEquals(first, db.scheduleDao().getCurrentSchedule()?.id)
    }

    @Test
    fun 添加课表时仅在缺少当前课表的情况下自动设为当前() = runBlocking {
        val first = db.scheduleDao().insertScheduleWithCurrentRule(schedule("第一张"))
        assertEquals(first, db.scheduleDao().getCurrentSchedule()?.id)

        val second = db.scheduleDao().insertScheduleWithCurrentRule(schedule("第二张"))
        assertEquals(1, currentCount())
        assertEquals("已有当前课表时，新表不应抢占", first, db.scheduleDao().getCurrentSchedule()?.id)

        db.scheduleDao().deleteScheduleById(first)
        val third = db.scheduleDao().insertScheduleWithCurrentRule(schedule("第三张"))
        assertEquals("没有当前课表时，新表应自动成为当前", third, db.scheduleDao().getCurrentSchedule()?.id)
        assertEquals(1, currentCount())
    }

    @Test
    fun 更新课表内容不会把过期_current_写回() = runBlocking {
        val first = db.scheduleDao().insertCurrentSchedule(schedule("第一张"))
        val second = db.scheduleDao().insertCurrentSchedule(schedule("第二张"))

        // 模拟 UI 持有的是切换前的旧快照（isCurrent=true），再整行更新它。
        val stale = db.scheduleDao().getScheduleById(first)!!.copy(isCurrent = true, name = "改名后")
        db.scheduleDao().updateSchedule(stale)

        assertEquals("更新非当前课表不应产生第二张 current", 1, currentCount())
        assertEquals(second, db.scheduleDao().getCurrentSchedule()?.id)
        assertEquals("改名后", db.scheduleDao().getScheduleById(first)?.name)
    }

    @Test
    fun 当前课表查询在历史脏数据下仍稳定返回同一行() = runBlocking {
        // 直接插入两行 current，模拟历史版本遗留的脏数据。
        db.scheduleDao().insertSchedule(schedule("旧A", current = true))
        db.scheduleDao().insertSchedule(schedule("旧B", current = true))

        val first = db.scheduleDao().getCurrentSchedule()
        val again = db.scheduleDao().getCurrentSchedule()
        assertNotNull(first)
        assertEquals(first?.id, again?.id)
        assertEquals(first?.id, db.scheduleDao().getCurrentScheduleFlow().first()?.id)
    }
}
