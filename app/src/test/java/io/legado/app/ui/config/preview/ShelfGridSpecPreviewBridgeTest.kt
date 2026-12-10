package io.legado.app.ui.config.preview

import io.legado.app.core.host.bookcardgrid.CardItem
import io.legado.app.core.host.bookcardgrid.CardSize
import io.legado.app.core.host.bookcardgrid.GridMark
import io.legado.app.core.host.bookcardgrid.GridStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书卡网格规格桥单测：经 [ShelfGridSpecPreviewBridge] 对 core `bookcardgrid`
 * Host 做断言。断言对象为列数 / 行数、四态、处置标记与兜底 / 钳制计数；数值按 core 实现
 * 真实输出手算得出，改坏行为即变红，不做子串放宽。
 */
class ShelfGridSpecPreviewBridgeTest {

    private fun bridge() = ShelfGridSpecPreviewBridge()

    private fun item(id: Long, title: String?, author: String?, percent: Int) =
        CardItem(id = id, title = title, author = author, readPercent = percent)

    private fun fiveItems() = listOf(
        item(1, "alpha", "作者甲", 10),
        item(2, "beta", "作者乙", 20),
        item(3, "gamma", "作者丙", 30),
        item(4, "delta", "作者丁", 40),
        item(5, "epsilon", "作者戊", 50),
    )

    @Test
    fun `initial snapshot empty normal three span zero rows`() {
        val view = bridge().snapshot()
        assertEquals(GridStage.Empty, view.stage)
        assertEquals(CardSize.NORMAL, view.size)
        assertEquals(3, view.spanCount)
        assertEquals(0, view.layoutRows)
        assertEquals(0, view.itemCount)
        assertEquals(0, view.stats.eventTotal)
        assertTrue(view.appNote.isNotEmpty())
    }

    @Test
    fun `five items normal three columns derive two rows`() {
        val bridge = bridge()
        val view = bridge.applySpec(fiveItems(), CardSize.NORMAL, 360)

        assertEquals(GridStage.Ready, view.stage)
        assertEquals(3, view.spanCount)
        assertEquals(2, view.layoutRows)
        assertEquals(5, view.itemCount)
        // 桥确实被调：DataReady / SetSize / Resize 三条事件都进入 Host。
        assertTrue(view.stats.eventTotal >= 3)
    }

    @Test
    fun `non positive width rejected and previous span kept`() {
        val bridge = bridge()
        val view = bridge.applySpec(fiveItems(), CardSize.NORMAL, 0)

        assertEquals(GridMark.REJECTED, view.lastMark)
        assertEquals(1, view.stats.rejectedCount)
        assertEquals(3, view.spanCount)
    }

    @Test
    fun `blank title author fallback and out of range progress clamped`() {
        val bridge = bridge()
        val view = bridge.applySpec(
            items = listOf(
                item(1, null, "作者甲", 150),
                item(2, "beta", null, -20),
            ),
            size = CardSize.NORMAL,
            widthDp = 360,
        )

        assertEquals(GridStage.Degraded, view.stage)
        assertTrue(view.stats.fallbackCount >= 1)
        assertTrue(view.stats.clampedCount >= 1)
        assertEquals(listOf("未知书名", "beta"), view.sampleTitles)
    }

    @Test
    fun `empty items lands empty state`() {
        val bridge = bridge()
        val view = bridge.applySpec(emptyList(), CardSize.NORMAL, 360)
        assertEquals(GridStage.Empty, view.stage)
        assertEquals(0, view.layoutRows)
        assertTrue(view.sampleTitles.isEmpty())
    }

    @Test
    fun `data missing keeps items and lands failed`() {
        val bridge = bridge()
        bridge.applySpec(fiveItems(), CardSize.NORMAL, 360)
        val view = bridge.dataMissing("书架数据未就绪")

        assertEquals(GridStage.Failed, view.stage)
        assertEquals(5, view.itemCount)
        assertEquals("书架数据未就绪", view.reason)
        assertEquals(GridMark.FAILED, view.lastMark)
    }
}
