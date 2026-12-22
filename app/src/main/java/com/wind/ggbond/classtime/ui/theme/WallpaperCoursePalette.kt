package com.wind.ggbond.classtime.ui.theme

import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.util.CourseColorPalette
import java.util.Locale
import kotlin.math.pow

/** 分配统一主题生成的课程色；保留手动覆盖和导入色，再按感知色距避让。 */
internal object WallpaperCoursePalette {
    fun colors(courses: List<Course>, theme: WallpaperCourseTheme): Map<String, String> =
        assign(courses, theme, emptyList())

    /** 周课表按整学期分配经典色，切换周次或调课时同一门课保持同色。 */
    fun gridColors(courses: List<Course>, theme: WallpaperCourseTheme): Map<String, String> =
        assign(courses, theme, if (theme.fromWallpaper) emptyList() else CourseColorPalette.getAllColors())

    private fun assign(courses: List<Course>, theme: WallpaperCourseTheme, classic: List<String>): Map<String, String> {
        val palette = SeedTheme(theme.seedColor)
        val manual = theme.manualColors
        val groups = courses.groupBy(Course::courseName).toSortedMap()
        val result = linkedMapOf<String, String>()
        val used = mutableListOf<Lab>()
        groups.keys.forEach { name ->
            val value = manual[name] ?: return@forEach
            val rgb = rgbValue(value) ?: return@forEach
            result[name] = value
            used += lab(rgb)
        }
        fun reserve(name: String, value: String?) {
            if (name in result || value == null) return
            val rgb = rgbValue(value) ?: return
            val sample = lab(rgb)
            if (used.none { it.distance(sample) < minColorDistance }) {
                result[name] = value
                used += sample
            }
        }
        if (!theme.fromWallpaper) groups.forEach { (name, rows) ->
            reserve(name, rows.firstNotNullOfOrNull(Course::importedColor))
        }
        if (classic.isNotEmpty()) {
            // 旧版将已分配的颜色直接存在课程里。通用占位蓝不参与保留。
            groups.forEach { (name, rows) -> reserve(name, rows.firstOrNull { it.color in classic }?.color) }
            val remaining = classic.iterator()
            for (name in groups.keys) {
                while (name !in result && remaining.hasNext()) reserve(name, remaining.next())
            }
        }
        if (result.size == groups.size) return result
        val candidates = palette.courseCandidates.map { Candidate(it, lab(it)) }.toMutableList()
        candidates.forEach { candidate -> used.forEach { candidate.measure(it) } }
        val usedRgb = result.values.mapNotNull { it.removePrefix("#").toIntOrNull(16) }.toHashSet()
        groups.keys.forEachIndexed { index, name ->
            if (name in result) return@forEachIndexed
            val best = candidates.firstOrNull { it.closest >= minColorDistance }
                ?: candidates.maxByOrNull { it.closest }
            val rgb = if (best != null) {
                candidates.remove(best)
                candidates.forEach { it.measure(best.lab) }
                best.rgb
            } else palette.additionalCourseColor(index)
            var color = rgb
            while (!usedRgb.add(color)) color = (color + 0x010101) and 0xFFFFFF
            result[name] = String.format(Locale.ROOT, "#%06X", color)
        }
        return result
    }

    private const val minColorDistance = 0.004

    fun tooClose(first: String, second: String): Boolean {
        val a = rgbValue(first) ?: return false
        val b = rgbValue(second) ?: return false
        return lab(a).distance(lab(b)) < minColorDistance
    }

    private fun rgbValue(value: String): Int? =
        if (value.length == 7 && value.startsWith('#')) value.substring(1).toIntOrNull(16) else null

    private class Candidate(val rgb: Int, val lab: Lab) {
        var closest = Double.POSITIVE_INFINITY
            private set
        fun measure(used: Lab) { closest = minOf(closest, lab.distance(used)) }
    }

    private data class Lab(val l: Double, val a: Double, val b: Double) {
        fun distance(other: Lab) = (l - other.l).pow(2) + (a - other.a).pow(2) + (b - other.b).pow(2)
    }

    private fun lab(rgb: Int): Lab {
        fun linearizer(shift: Int): Double {
            val value = ((rgb shr shift) and 255) / 255.0
            return if (value <= .04045) value / 12.92 else ((value + .055) / 1.055).pow(2.4)
        }
        val r = linearizer(16)
        val g = linearizer(8)
        val b = linearizer(0)
        val l = Math.cbrt(.4122214708 * r + .5363325363 * g + .0514459929 * b)
        val m = Math.cbrt(.2119034982 * r + .6806995451 * g + .1073969566 * b)
        val s = Math.cbrt(.0883024619 * r + .2817188376 * g + .6299787005 * b)
        return Lab(.2104542553 * l + .7936177850 * m - .0040720468 * s,
            1.9779984951 * l - 2.4285922050 * m + .4505937099 * s,
            .0259040371 * l + .7827717662 * m - .8086757660 * s)
    }

}
