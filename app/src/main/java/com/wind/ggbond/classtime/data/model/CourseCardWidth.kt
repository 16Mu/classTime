package com.wind.ggbond.classtime.data.model

/** 相对于当天列的左右边界；宽度只影响呈现，不改变上课日期。 */
data class CourseCardWidth(val start: Float = 0f, val end: Float = 1f) {
    val fraction: Float get() = end - start

    fun normalized(): CourseCardWidth {
        if (!start.isFinite() || !end.isFinite()) return Full
        val left = start.coerceIn(0f, 1f - MIN_FRACTION)
        return CourseCardWidth(left, end.coerceIn(left + MIN_FRACTION, 1f))
    }

    companion object {
        const val MIN_FRACTION = .6f
        val Full = CourseCardWidth()
    }
}
