package io.legado.app.core.text.layout.axle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 轴头装饰裁决单测：相交裁边、太矮放弃装饰。纯 JVM 夹具。
 */
class HeadDecorTest {

    private val body = AxleRect(x = 0f, y = 50f, w = 272f, h = 210f)

    // ⑩ 装饰区与正文相交：判 overlap，高度压到正文上沿之上，标 trimmed；裁后不再相交。
    @Test
    fun `overlapping decor is trimmed to stop above body`() {
        val tallHead = AxleSpec.of(
            headPx = 80f, tailPx = 30f, rollPx = 20f,
            headGapPx = 10f, rollGapPx = 8f, side = AxleSide.RIGHT, pageHeightPx = 300f,
        )
        val decor = HeadDecor.decor(tallHead, body)
        assertTrue(decor.overlap)
        assertTrue(decor.trimmed)
        assertFalse(decor.noDecor)
        // 装饰下沿收到正文上沿 y=50；裁后高度 50，与正文不相交。
        assertEquals(50f, decor.rect.h, 1e-6f)
        assertTrue(decor.rect.bottom <= body.y + 1e-6f)
        assertEquals(body.w, decor.rect.w, 1e-6f)
    }

    // ⑩ 轴头高在正文上沿之内：不相交，保留整条轴头高，不裁。
    @Test
    fun `decor inside head band keeps full height`() {
        val slimHead = AxleSpec.of(
            headPx = 40f, tailPx = 30f, rollPx = 20f,
            headGapPx = 10f, rollGapPx = 8f, side = AxleSide.RIGHT, pageHeightPx = 300f,
        )
        val decor = HeadDecor.decor(slimHead, body)
        assertFalse(decor.overlap)
        assertFalse(decor.trimmed)
        assertFalse(decor.noDecor)
        assertEquals(40f, decor.rect.h, 1e-6f)
    }

    // ⑩ 轴头低于最小装饰高：标 noDecor 返空矩形，宁可不做装饰也不压字。
    @Test
    fun `too short head yields no decor with empty rectangle`() {
        const val minDecor = HeadDecor.MIN_DECOR_PX
        val stubHead = AxleSpec.of(
            headPx = minDecor - 3f, tailPx = 30f, rollPx = 20f,
            headGapPx = 10f, rollGapPx = 8f, side = AxleSide.RIGHT, pageHeightPx = 300f,
        )
        val decor = HeadDecor.decor(stubHead, body)
        assertTrue(decor.noDecor)
        assertFalse(decor.overlap)
        assertFalse(decor.trimmed)
        assertEquals(0f, decor.rect.w, 1e-6f)
        assertEquals(0f, decor.rect.h, 1e-6f)

        // 版心为空：装饰无对齐参照，同样不出装饰。
        val emptyBody = HeadDecor.decor(stubHead, AxleRect.Empty)
        assertTrue(emptyBody.noDecor)
    }
}
