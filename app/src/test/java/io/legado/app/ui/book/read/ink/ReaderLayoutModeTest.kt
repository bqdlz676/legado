package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 排版方向 → 翻页形态 / 边缘方向纯策略单测（纯 JVM，离线可跑）。
 *
 * 口径锚：R17 手势随排版方向、与书类型无关；ZoneClassifier 中性边缘判定不动。
 */
class ReaderLayoutModeTest {

    @Test
    fun `竖排映射掀角 横排映射滑动`() {
        assertEquals(PageTurnStyle.PeelCorner, ReaderLayoutPolicy.turnStyle(ReaderLayoutMode.Vertical))
        assertEquals(PageTurnStyle.Slide, ReaderLayoutPolicy.turnStyle(ReaderLayoutMode.Horizontal))
    }

    private val modes = listOf(ReaderLayoutMode.Vertical, ReaderLayoutMode.Horizontal)

    @Test
    fun `两种方向左右边缘方向口径一致 左 Prev 右 Next`() {
        modes.forEach { mode ->
            assertEquals(
                EdgeDirection.Prev,
                ReaderLayoutPolicy.edgeDirection(mode, ReaderZone.LeftEdge),
            )
            assertEquals(
                EdgeDirection.Next,
                ReaderLayoutPolicy.edgeDirection(mode, ReaderZone.RightEdge),
            )
        }
    }

    @Test
    fun `中部与底栏区不产翻页方向`() {
        modes.forEach { mode ->
            assertNull(ReaderLayoutPolicy.edgeDirection(mode, ReaderZone.Center))
            assertNull(ReaderLayoutPolicy.edgeDirection(mode, ReaderZone.BottomBar))
        }
    }
}
