package com.hubra.app.widgets

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint

/** 不用 ImageView 的 SRC_ATOP 染色：把真实 alpha 写入像素，旧 API 也能透出壁纸。 */
internal fun widgetPaperBitmap(widthPx: Int, heightPx: Int, radiusPx: Float, argb: Int): Bitmap {
    val width = widthPx.coerceIn(1, 2048)
    val height = heightPx.coerceIn(1, 2048)
    return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
        Canvas(bitmap).drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), radiusPx, radiusPx,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = argb })
    }
}
