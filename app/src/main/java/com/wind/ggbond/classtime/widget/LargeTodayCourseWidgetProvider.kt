package com.wind.ggbond.classtime.widget

/** 保留系统已绑定的组件名，大小尺寸统一使用日课表。 */
class LargeTodayCourseWidgetProvider : BaseWidgetReceiver() {
    override val glanceAppWidget = TodayCourseWidget()
    override val refreshAction = "com.wind.ggbond.classtime.ACTION_REFRESH_LARGE_WIDGET"
}
