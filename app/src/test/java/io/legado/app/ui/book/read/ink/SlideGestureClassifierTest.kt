package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 横排滑动翻页手势纯判定单测（纯 JVM，离线可跑）。
 *
 * 口径锚：R17 手势随排版方向；竖排不接滑动翻页，横排横向位移过阈值才判方向。
 */
class SlideGestureClassifierTest {

    @Test
    fun `竖排模式任何滑动位移都不翻页`() {
        assertNull(
            SlideGestureClassifier.classify(
                dx = -120f, dy = 0f, mode = ReaderLayoutMode.Vertical,
            ),
        )
        assertNull(
            SlideGestureClassifier.classify(
                dx = 120f, dy = 0f, mode = ReaderLayoutMode.Vertical,
            ),
        )
    }

    @Test
    fun `横排向左滑出 Next 向右滑出 Prev`() {
        assertEquals(
            EdgeDirection.Next,
            SlideGestureClassifier.classify(
                dx = -80f, dy = 0f, mode = ReaderLayoutMode.Horizontal,
            ),
        )
        assertEquals(
            EdgeDirection.Prev,
            SlideGestureClassifier.classify(
                dx = 80f, dy = 0f, mode = ReaderLayoutMode.Horizontal,
            ),
        )
    }

    @Test
    fun `位移不足阈值不翻页`() {
        assertNull(
            SlideGestureClassifier.classify(
                dx = 30f, dy = 0f, mode = ReaderLayoutMode.Horizontal,
            ),
        )
    }

    @Test
    fun `纵向分量压过横向视为滚动意图 不横向翻页`() {
        assertNull(
            SlideGestureClassifier.classify(
                dx = 70f, dy = 120f, mode = ReaderLayoutMode.Horizontal,
            ),
        )
    }

    @Test
    fun `非法数值不翻页不抛异常`() {
        assertNull(
            SlideGestureClassifier.classify(
                dx = Float.NaN, dy = 0f, mode = ReaderLayoutMode.Horizontal,
            ),
        )
        assertNull(
            SlideGestureClassifier.classify(
                dx = Float.POSITIVE_INFINITY, dy = 0f, mode = ReaderLayoutMode.Horizontal,
            ),
        )
    }
}
