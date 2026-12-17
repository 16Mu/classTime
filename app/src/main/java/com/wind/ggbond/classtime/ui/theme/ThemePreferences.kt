package com.wind.ggbond.classtime.ui.theme

import java.time.LocalTime

enum class ThemeMode { SYSTEM, MANUAL, SCHEDULED }

data class ThemePreferences(
    val mode: ThemeMode = ThemeMode.SYSTEM,
    val manualDark: Boolean = false,
    val darkStart: LocalTime = LocalTime.of(22, 0),
    val darkEnd: LocalTime = LocalTime.of(7, 0),
) {
    init {
        require(darkStart != darkEnd) { "开始和结束时间不能相同" }
    }

    fun isDark(systemDark: Boolean, now: LocalTime): Boolean = when (mode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.MANUAL -> manualDark
        ThemeMode.SCHEDULED -> if (darkStart < darkEnd) {
            now >= darkStart && now < darkEnd
        } else {
            now >= darkStart || now < darkEnd
        }
    }
}
