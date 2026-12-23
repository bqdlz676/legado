package io.legado.app.ui.main.bookshelf

import io.legado.app.core.host.bookcardgrid.CardItem
import io.legado.app.core.host.bookcardgrid.CardSize
import io.legado.app.core.host.bookcardgrid.GridMark
import io.legado.app.core.host.bookcardgrid.GridStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架网格桥接行为单测：经 [BookCardGridBridge] 对 core 网格状态机做断言。
 * 断言对象为列表 / 计数 / 状态枚举 / 列数行数，数值按 core 实现真实输出手算得出，
 * 改坏行为即变红，不做子串放宽。
 */
class BookCardGridBridgeTest {

    private fun bridge() = BookCardGridBridge()

    private fun item(id: Long, title: String?, author: String?, percent: Int) =
        CardItem(id = id, title = title, author = author, readPercent = percent)

    @Test
    fun `initial empty normal three span zero rows`() {
        val bridge = bridge()
        assertEquals(GridStage.Empty, bridge.stage())
        assertEquals(CardSize.NORMAL, bridge.snapshot().size)
        assertEquals(3, bridge.snapshot().spanCount)
        assertEquals(0, bridge.snapshot().layoutRows)
        assertTrue(bridge.snapshot().items.isEmpty())
    }

    @Test
    fun `data ready five items normal three columns two rows`() {
        val bridge = bridge()
        bridge.dataReady(
            listOf(
                item(1, "甲", "作者甲", 10),
                item(2, "乙", "作者乙", 20),
                item(3, "丙", "作者丙", 30),
                item(4, "丁", "作者丁", 40),
                item(5, "戊", "作者戊", 50),
            ),
        )
        assertEquals(GridStage.Ready, bridge.stage())
        assertEquals(3, bridge.snapshot().spanCount)
        assertEquals(2, bridge.snapshot().layoutRows)
        assertEquals(1, bridge.stats().derivedCount)
    }

    @Test
    fun `compact four and large two at reference width`() {
        val bridge = bridge()
        bridge.setSize(CardSize.COMPACT)
        assertEquals(4, bridge.snapshot().spanCount)
        bridge.setSize(CardSize.LARGE)
        assertEquals(2, bridge.snapshot().spanCount)
    }

    @Test
    fun `resize scales up and floors at two columns`() {
        val bridge = bridge()
        bridge.resize(720)
        assertEquals(6, bridge.snapshot().spanCount)
        bridge.resize(180)
        assertEquals(2, bridge.snapshot().spanCount)
    }

    @Test
    fun `resize non positive rejected keeps old span`() {
        val bridge = bridge()
        bridge.resize(0)
        assertEquals(3, bridge.snapshot().spanCount)
        assertEquals(1, bridge.stats().rejectedCount)
        assertEquals(GridMark.REJECTED, bridge.lastMark())
    }

    @Test
    fun `read percent above and below bounds clamp`() {
        val bridge = bridge()
        bridge.dataReady(listOf(item(1, "甲", "作者甲", 150)))
        assertEquals(100, bridge.snapshot().items.first().readPercent)
        assertEquals(1, bridge.stats().clampedCount)
        assertEquals(GridMark.CLAMPED, bridge.lastMark())

        val lower = bridge()
        lower.dataReady(listOf(item(2, "甲", "作者甲", -20)))
        assertEquals(0, lower.snapshot().items.first().readPercent)
        assertEquals(1, lower.stats().clampedCount)
    }

    @Test
    fun `blank title and null author fall back through core`() {
        val bridge = bridge()
        bridge.dataReady(listOf(item(1, "", "作者甲", 10)))
        assertEquals("未知书名", bridge.displayTitle(bridge.snapshot().items.first()))
        assertEquals(1, bridge.stats().fallbackCount)
        assertEquals(GridMark.FALLBACK, bridge.lastMark())

        val author = bridge()
        author.dataReady(listOf(item(2, "甲", null, 10)))
        assertEquals("佚名", author.displayAuthor(author.snapshot().items.first()))
        assertEquals(1, author.stats().fallbackCount)
    }

    @Test
    fun `empty list lands empty and rows zero`() {
        val bridge = bridge()
        bridge.dataReady(emptyList())
        assertEquals(GridStage.Empty, bridge.stage())
        assertEquals(0, bridge.snapshot().layoutRows)
    }

    @Test
    fun `data missing keeps items and fails`() {
        val bridge = bridge()
        bridge.dataReady(
            listOf(
                item(1, "甲", "作者甲", 10),
                item(2, "乙", "作者乙", 20),
                item(3, "丙", "作者丙", 30),
            ),
        )
        bridge.dataMissing("offline")
        assertEquals(GridStage.Failed, bridge.stage())
        assertEquals(3, bridge.snapshot().items.size)
        assertEquals(GridMark.FAILED, bridge.lastMark())
    }

    @Test
    fun `layout rows ceiling division for seven items`() {
        val bridge = bridge()
        bridge.dataReady(
            listOf(
                item(1, "甲", "作者甲", 10),
                item(2, "乙", "作者乙", 20),
                item(3, "丙", "作者丙", 30),
                item(4, "丁", "作者丁", 40),
                item(5, "戊", "作者戊", 50),
                item(6, "己", "作者己", 60),
                item(7, "庚", "作者庚", 70),
            ),
        )
        assertEquals(3, bridge.snapshot().layoutRows)
    }

    @Test
    fun `degraded after fallback or clamp`() {
        val bridge = bridge()
        bridge.dataReady(listOf(item(1, "", "作者甲", 150)))
        assertEquals(GridStage.Degraded, bridge.stage())
    }

    @Test
    fun `reset restores empty while events retained`() {
        val bridge = bridge()
        bridge.dataReady(listOf(item(1, "甲", "作者甲", 10)))
        bridge.reset()
        assertEquals(GridStage.Empty, bridge.stage())
        assertTrue(bridge.snapshot().items.isEmpty())
        assertEquals(3, bridge.snapshot().spanCount)
        assertTrue(bridge.stats().eventTotal > 0)
    }
}
