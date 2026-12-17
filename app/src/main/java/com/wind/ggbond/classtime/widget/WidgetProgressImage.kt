package com.wind.ggbond.classtime.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF

/** 小部件 RemoteViews 不支持在受支持的最低 API 上动态设置 ProgressBar tint，故生成小型同色进度图。 */
internal fun widgetProgressImage(progress: Int, fillColor: Int, trackColor: Int): Bitmap {
    val width = 1200
    val height = 12
    val radius = height / 2f
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = trackColor
    canvas.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), radius, radius, paint)

    val fillWidth = (progress.coerceIn(0, 1000) / 1000f * width).coerceAtLeast(0f)
    if (fillWidth > 0f) {
        paint.color = fillColor
        canvas.drawRoundRect(RectF(0f, 0f, fillWidth, height.toFloat()), minOf(radius, fillWidth / 2f), radius, paint)
    }
    return bitmap
}
