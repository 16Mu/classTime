package com.wind.ggbond.classtime.ui.navigation

/**
 * 应用导航屏幕
 */
sealed class Screen(val route: String) {
    object Main : Screen("main?refresh={refresh}") {
        fun createRoute(refresh: Boolean = false): String {
            return if (refresh) "main?refresh=true" else "main"
        }
    }
    object CourseEdit : Screen("course_edit?courseId={courseId}&dayOfWeek={dayOfWeek}&startSection={startSection}&sectionCount={sectionCount}&weekNumber={weekNumber}&courseName={courseName}") {
        fun createRoute(
            courseId: Long? = null,
            dayOfWeek: Int? = null,
            startSection: Int? = null,
            sectionCount: Int? = null,
            weekNumber: Int? = null,
            courseName: String? = null
        ): String {
            val params = mutableListOf<String>()
            if (courseId != null) {
                params += "courseId=$courseId"
            }
            if (dayOfWeek != null) {
                params += "dayOfWeek=$dayOfWeek"
            }
            if (startSection != null) {
                params += "startSection=$startSection"
            }
            if (sectionCount != null) {
                params += "sectionCount=$sectionCount"
            }
            if (weekNumber != null) {
                params += "weekNumber=$weekNumber"
            }
            if (courseName != null) {
                params += "courseName=${encodeNavigationArgument(courseName)}"
            }
            return if (params.isEmpty()) {
                "course_edit"
            } else {
                "course_edit?" + params.joinToString("&")
            }
        }
    }
    object CourseInfoList : Screen("course_info_list")
    object CourseDetail : Screen("course_detail/{courseId}") {
        fun createRoute(courseId: Long): String = "course_detail/$courseId"
    }
    object SemesterManagement : Screen("semester_management?fromImport={fromImport}&fallSemesterStartDate={fallSemesterStartDate}&springSemesterStartDate={springSemesterStartDate}") {
        fun createRoute(
            fromImport: Boolean = false,
            fallSemesterStartDate: String? = null,
            springSemesterStartDate: String? = null
        ): String {
            val params = mutableListOf("fromImport=$fromImport")
            if (fallSemesterStartDate != null) {
                params += "fallSemesterStartDate=$fallSemesterStartDate"
            }
            if (springSemesterStartDate != null) {
                params += "springSemesterStartDate=$springSemesterStartDate"
            }
            return "semester_management?" + params.joinToString("&")
        }
    }
    object SectionCountConfig : Screen("section_count_config")
    object ClassTimeConfig : Screen("class_time_config?fromImport={fromImport}") {
        fun createRoute(fromImport: Boolean = false) = "class_time_config?fromImport=$fromImport"
    }
    object TimetableSettings : Screen("timetable_settings")
    object CourseCardStyle : Screen("course_card_style")
    object About : Screen("about")
    object Acknowledgements : Screen("acknowledgements")
    object RepoContributors : Screen("acknowledgements/{repoId}") {
        fun createRoute(repoId: String): String =
            "acknowledgements/${encodeNavigationArgument(repoId)}"
    }
    object ImportSchedule : Screen("import_schedule")
    object JsonImport : Screen("json_import")
    object ScheduleQr : Screen("schedule_qr")
    object ScheduleQrScan : Screen("schedule_qr_scan")
    object SchoolSelection : Screen("school_selection")
    object AdjustmentManagement : Screen("adjustment_management")
    object BatchCourseCreate : Screen("batch_course_create")
    object ReminderSettings : Screen("reminder_settings")
    object ShiguangAutoSync : Screen("shiguang_auto_sync")
    object ReminderManagement : Screen("reminder_management")
    object PermissionTutorial : Screen("permission_tutorial/{permissionType}") {
        fun createRoute(permissionType: String) = "permission_tutorial/$permissionType"
    }
    object BackgroundSettings : Screen("background_settings")
    object CourseColorSettings : Screen("course_color_settings")
    object ThemeColorSelection : Screen("theme_color_selection")
    object RandomColorScheme : Screen("random_color_scheme")
    object ManualColorAdjustment : Screen("manual_color_adjustment")
    object CourseColorPicker : Screen("course_color_picker/{courseName}") {
        fun createRoute(courseName: String): String =
            "course_color_picker/${encodeNavigationArgument(courseName)}"
    }
}

/** Navigation 2.8.x decodes route arguments once; encode spaces as %20, not form-style '+'. */
private fun encodeNavigationArgument(value: String): String =
    java.net.URLEncoder.encode(value, "UTF-8").replace("+", "%20")
