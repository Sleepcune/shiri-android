package com.hubra.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Color
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4

/** 旧 API tint(SRC_ATOP) 把 65% 透明度变成混白；用中心 alpha 直接复现。 */
@RunWith(AndroidJUnit4::class)
class WidgetBackgroundTest {
    @Test fun paperBitmapPreservesAlphaInsteadOfTintingAnOpaqueShape() {
        for (alpha in listOf(166, 255)) {
            val expected = Color.argb(alpha, 24, 24, 24)
            // 复现原 ImageView tint 的 SRC_ATOP 路径，而不是伪造新实现。
            val opaque = Bitmap.createBitmap(120, 100, Bitmap.Config.ARGB_8888)
            opaque.eraseColor(Color.WHITE)
            val filtered = Bitmap.createBitmap(120, 100, Bitmap.Config.ARGB_8888)
            Canvas(filtered).drawBitmap(opaque, 0f, 0f, Paint().apply {
                colorFilter = android.graphics.PorterDuffColorFilter(expected, android.graphics.PorterDuff.Mode.SRC_ATOP)
            })
            assertEquals("opaque tint is the historical failure control", 255, Color.alpha(filtered.getPixel(60, 50)))
            val actual = com.hubra.app.widgets.widgetPaperBitmap(120, 100, 22f, expected)
            assertEquals(alpha, Color.alpha(actual.getPixel(60, 50)))
            assertEquals(0, Color.alpha(actual.getPixel(0, 0)))
        }
    }
}
