package com.wind.ggbond.classtime.data.model

import androidx.compose.runtime.Immutable
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser

// SCROLL 沿用旧版列表／今日存储，滚动周课表使用独立配置。
enum class CourseCardMode(val label: String) {
    GRID("总览"),
    GRID_SCROLL("滚动"),
    FOCUS("课程聚焦"),
    SCROLL("列表／今日");

    val isGrid get() = this != SCROLL

    companion object {
        fun gridMode(overview: Boolean, focus: Boolean) = when {
            focus -> FOCUS
            overview -> GRID
            else -> GRID_SCROLL
        }
    }
}

enum class CourseCardField(val label: String) {
    COURSE_NAME("课程名称"),
    CLASSROOM("教室"),
    TEACHER("教师"),
    COURSE_CODE("课程代码"),
    CREDIT("学分"),
    NOTE("备注"),
    WEEK_EXPRESSION("周次说明"),
}

enum class CourseCardFontFamily(val label: String) {
    DEFAULT("默认"),
    SANS_SERIF("无衬线"),
    SERIF("衬线"),
    MONOSPACE("等宽"),
}

enum class CourseCardHorizontalAlignment(val label: String) {
    START("左"),
    CENTER("中"),
    END("右"),
}

enum class CourseCardHeightMode(val label: String) {
    CONTENT("内容自适应"),
    FIXED("固定高度"),
    MINIMUM("最小高度"),
    MAXIMUM("最大高度"),
}

@Immutable
data class CourseCardFieldStyle(
    val visible: Boolean,
    val fontSizeSp: Float,
    val letterSpacingSp: Float = 0f,
    val maxLines: Int = 1,
    val widthFraction: Float = 1f,
    val horizontalAlignment: CourseCardHorizontalAlignment = CourseCardHorizontalAlignment.START,
)

@Immutable
data class CourseCardStyle(
    val fieldOrder: List<CourseCardField>,
    val fieldStyles: Map<CourseCardField, CourseCardFieldStyle>,
    val fontFamily: CourseCardFontFamily = CourseCardFontFamily.DEFAULT,
    val lineHeightScale: Float = 1f,
    val fieldSpacingDp: Float,
    val horizontalPaddingDp: Float,
    val verticalPaddingDp: Float,
    val cornerRadiusDp: Float,
    val heightMode: CourseCardHeightMode = CourseCardHeightMode.CONTENT,
    val heightDp: Float = 128f,
    val cellDp: Float = 0f,
    val sidebarDp: Float = 40f,
    val headerDp: Float = 48f,
    val hideDates: Boolean = false,
    val hideTimes: Boolean = false,
    val hideLines: Boolean = false,
    val timeline: Boolean = false,
    val pageInk: Int? = null,
    val cardInk: Int? = null,
    val showStart: Boolean = false,
    val prefixAt: Boolean = false,
    val centerX: Boolean = false,
    val centerY: Boolean = false,
    val outline: Int = 0,
    val textScale: Float = 1f,
    val marginDp: Float = 1f,
    val opacity: Float = 1f,
)

@Immutable
data class TimetableCardStyles(
    val grid: CourseCardStyle,
    val scroll: CourseCardStyle,
    val scrollingGrid: CourseCardStyle = CourseCardStyleDefaults.forMode(CourseCardMode.GRID_SCROLL),
    val focus: CourseCardStyle = CourseCardStyleDefaults.forMode(CourseCardMode.FOCUS),
) {
    fun forMode(mode: CourseCardMode): CourseCardStyle = when (mode) {
        CourseCardMode.GRID -> grid
        CourseCardMode.GRID_SCROLL -> scrollingGrid
        CourseCardMode.FOCUS -> focus
        CourseCardMode.SCROLL -> scroll
    }

    fun withStyle(mode: CourseCardMode, style: CourseCardStyle): TimetableCardStyles = when (mode) {
        CourseCardMode.GRID -> copy(grid = style)
        CourseCardMode.GRID_SCROLL -> copy(scrollingGrid = style)
        CourseCardMode.FOCUS -> copy(focus = style)
        CourseCardMode.SCROLL -> copy(scroll = style)
    }

    companion object {
        val Default = TimetableCardStyles(
            grid = CourseCardStyleDefaults.forMode(CourseCardMode.GRID),
            scroll = CourseCardStyleDefaults.forMode(CourseCardMode.SCROLL),
        )
    }
}

object CourseCardStyleDefaults {
    private val allFields = CourseCardField.values().toList()

    fun forMode(mode: CourseCardMode): CourseCardStyle {
        val isGrid = mode.isGrid
        val visibleByDefault = if (isGrid) {
            setOf(CourseCardField.COURSE_NAME, CourseCardField.CLASSROOM, CourseCardField.TEACHER, CourseCardField.CREDIT)
        } else {
            setOf(CourseCardField.COURSE_NAME, CourseCardField.CLASSROOM, CourseCardField.TEACHER)
        }
        val sizes = if (isGrid) {
            mapOf(
                CourseCardField.COURSE_NAME to 12f,
                CourseCardField.CLASSROOM to 11f,
                CourseCardField.TEACHER to 10f,
                CourseCardField.COURSE_CODE to 10f,
                CourseCardField.CREDIT to 10f,
                CourseCardField.NOTE to 9f,
                CourseCardField.WEEK_EXPRESSION to 9f,
            )
        } else {
            mapOf(
                CourseCardField.COURSE_NAME to 16f,
                CourseCardField.CLASSROOM to 14f,
                CourseCardField.TEACHER to 12f,
                CourseCardField.COURSE_CODE to 12f,
                CourseCardField.CREDIT to 12f,
                CourseCardField.NOTE to 12f,
                CourseCardField.WEEK_EXPRESSION to 12f,
            )
        }
        return CourseCardStyle(
            fieldOrder = allFields,
            fieldStyles = allFields.associateWith { field ->
                CourseCardFieldStyle(
                    visible = field in visibleByDefault,
                    fontSizeSp = sizes.getValue(field),
                    maxLines = defaultMaxLines(mode, field),
                )
            },
            fontFamily = CourseCardFontFamily.DEFAULT,
            lineHeightScale = 1f,
            fieldSpacingDp = if (isGrid) 4f else 6f,
            horizontalPaddingDp = if (isGrid) 4f else 14f,
            verticalPaddingDp = if (isGrid) 4f else 14f,
            cornerRadiusDp = if (isGrid) 8f else 16f,
            heightMode = CourseCardHeightMode.CONTENT,
            heightDp = 128f,
        )
    }

    fun defaultMaxLines(mode: CourseCardMode, field: CourseCardField): Int = when (mode) {
        CourseCardMode.GRID, CourseCardMode.GRID_SCROLL, CourseCardMode.FOCUS -> when (field) {
            CourseCardField.COURSE_NAME -> 4
            CourseCardField.CLASSROOM -> 6
            CourseCardField.TEACHER -> 2
            CourseCardField.NOTE -> 2
            else -> 1
        }
        CourseCardMode.SCROLL -> when (field) {
            CourseCardField.COURSE_NAME, CourseCardField.CLASSROOM, CourseCardField.TEACHER -> 3
            CourseCardField.NOTE -> 2
            else -> 1
        }
    }

    fun maximumLines(field: CourseCardField): Int = when (field) {
        CourseCardField.COURSE_NAME -> 6
        CourseCardField.CLASSROOM, CourseCardField.TEACHER -> 6
        CourseCardField.NOTE, CourseCardField.WEEK_EXPRESSION -> 4
        CourseCardField.COURSE_CODE, CourseCardField.CREDIT -> 2
    }

    fun maximumFontSize(field: CourseCardField): Float =
        if (field == CourseCardField.COURSE_NAME) 28f else 24f
}

fun CourseCardStyle.normalized(mode: CourseCardMode): CourseCardStyle {
    val defaults = CourseCardStyleDefaults.forMode(mode)
    val storedOrder = fieldOrder.orEmpty()
    val ordered = (storedOrder.filter { it in CourseCardField.values() } + CourseCardField.values()).distinct()
    val storedStyles = fieldStyles.orEmpty()
    val styles = CourseCardField.values().associateWith { field ->
        val stored = storedStyles[field]
        val default = defaults.fieldStyles.getValue(field)
        CourseCardFieldStyle(
            visible = stored?.visible ?: default.visible,
            fontSizeSp = stored?.fontSizeSp?.takeIf(Float::isFinite)
                ?.coerceIn(8f, CourseCardStyleDefaults.maximumFontSize(field)) ?: default.fontSizeSp,
            letterSpacingSp = stored?.letterSpacingSp?.takeIf(Float::isFinite)?.coerceIn(-0.5f, 2f)
                ?: default.letterSpacingSp,
            maxLines = stored?.maxLines?.takeIf { it > 0 }
                ?.coerceIn(1, CourseCardStyleDefaults.maximumLines(field))
                ?: default.maxLines,
            widthFraction = stored?.widthFraction?.takeIf { it.isFinite() && it > 0f }?.coerceIn(0.25f, 1f)
                ?: default.widthFraction,
            horizontalAlignment = stored?.horizontalAlignment ?: default.horizontalAlignment,
        )
    }
    return copy(
        fieldOrder = ordered,
        cellDp = if (cellDp > 0) cellDp.coerceIn(44f, 144f) else 0f,
        sidebarDp = sidebarDp.takeIf { it > 0 }?.coerceIn(32f, 68f) ?: 40f,
        headerDp = headerDp.takeIf { it > 0 }?.coerceIn(36f, 80f) ?: 48f,
        textScale = textScale.takeIf { it > 0 }?.coerceIn(.7f, 1.6f) ?: 1f,
        opacity = opacity.takeIf { it > 0 }?.coerceIn(.1f, 1f) ?: 1f,
        marginDp = marginDp.coerceIn(0f, 8f),
        outline = outline.coerceIn(0, 2),
        fieldStyles = styles,
        fontFamily = fontFamily ?: defaults.fontFamily,
        lineHeightScale = lineHeightScale.takeIf { it.isFinite() && it > 0f }?.coerceIn(0.8f, 1.8f)
            ?: defaults.lineHeightScale,
        fieldSpacingDp = fieldSpacingDp.takeIf(Float::isFinite)?.coerceIn(0f, 16f)
            ?: defaults.fieldSpacingDp,
        horizontalPaddingDp = horizontalPaddingDp.takeIf(Float::isFinite)?.coerceIn(0f, 24f)
            ?: defaults.horizontalPaddingDp,
        verticalPaddingDp = verticalPaddingDp.takeIf(Float::isFinite)?.coerceIn(0f, 24f)
            ?: defaults.verticalPaddingDp,
        cornerRadiusDp = cornerRadiusDp.takeIf(Float::isFinite)?.coerceIn(0f, 28f)
            ?: defaults.cornerRadiusDp,
        heightMode = if (mode.isGrid) CourseCardHeightMode.CONTENT else heightMode ?: defaults.heightMode,
        heightDp = heightDp.takeIf { it.isFinite() && it > 0f }?.coerceIn(72f, 320f) ?: defaults.heightDp,
    )
}

internal object CourseCardStyleCodec {
    private val gson = Gson()

    fun encode(style: CourseCardStyle, mode: CourseCardMode): String = gson.toJson(style.normalized(mode))

    fun decode(value: String?, mode: CourseCardMode): CourseCardStyle {
        if (value.isNullOrBlank()) return CourseCardStyleDefaults.forMode(mode)
        val defaults = CourseCardStyleDefaults.forMode(mode)
        return runCatching {
            val json = JsonParser.parseString(value).asJsonObject
            val stored = gson.fromJson(json, CourseCardStyle::class.java)
            stored.copy(
                marginDp = json.floatOrDefault("marginDp", defaults.marginDp),
                fieldSpacingDp = json.floatOrDefault("fieldSpacingDp", defaults.fieldSpacingDp),
                horizontalPaddingDp = json.floatOrDefault("horizontalPaddingDp", defaults.horizontalPaddingDp),
                verticalPaddingDp = json.floatOrDefault("verticalPaddingDp", defaults.verticalPaddingDp),
                cornerRadiusDp = json.floatOrDefault("cornerRadiusDp", defaults.cornerRadiusDp),
            ).normalized(mode)
        }.getOrNull() ?: CourseCardStyleDefaults.forMode(mode)
    }

    private fun JsonObject.floatOrDefault(name: String, default: Float): Float =
        get(name)?.takeUnless { it.isJsonNull }?.asFloat ?: default
}
