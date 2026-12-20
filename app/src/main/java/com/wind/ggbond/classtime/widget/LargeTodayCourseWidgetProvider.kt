package com.wind.ggbond.classtime.widget

import com.wind.ggbond.classtime.BuildConfig
/** 保留系统已绑定的组件名，大小尺寸统一使用日课表。 */
class LargeTodayCourseWidgetProvider : BaseWidgetReceiver() {
    override val glanceAppWidget = TodayCourseWidget()
    override val refreshAction = "${BuildConfig.APPLICATION_ID}.ACTION_REFRESH_LARGE_WIDGET"
}
