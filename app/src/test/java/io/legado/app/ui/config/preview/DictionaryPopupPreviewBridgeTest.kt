package io.legado.app.ui.config.preview

import io.legado.app.core.host.dictionarypopup.DictMark
import io.legado.app.core.host.dictionarypopup.DictStage
import io.legado.app.core.host.dictionarypopup.PopupPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 查词弹窗状态对照桥单测：经 [DictionaryPopupPreviewBridge] 对 core `dictionarypopup`
 * 状态机做断言，覆盖加载 / 去重 / STALE 丢弃 / 缓存复用 / 非法落点。
 */
class DictionaryPopupPreviewBridgeTest {

    private fun bridge() = DictionaryPopupPreviewBridge()

    @Test
    fun `initial snapshot is idle empty`() {
        val view = bridge().snapshot()
        assertEquals(PopupPhase.IDLE, view.phase)
        assertEquals(DictStage.Empty, view.stage)
        assertNull(view.currentQuery)
        assertNull(view.result)
        assertEquals(DictMark.PLAIN, view.lastMark)
        assertEquals(0, view.stats.eventTotal)
    }

    @Test
    fun `new query enters loading and repeat while loading dedups`() {
        val bridge = bridge()
        bridge.query("世界")
        assertEquals(PopupPhase.LOADING, bridge.snapshot().phase)
        bridge.query("世界")
        val view = bridge.snapshot()
        assertEquals(DictMark.DEDUP, view.lastMark)
        assertEquals(1, view.stats.dedupCount)
        assertEquals(2, view.stats.eventTotal)
    }

    @Test
    fun `matching result becomes ready and mismatched result stale dropped`() {
        val bridge = bridge()
        bridge.query("世界")
        bridge.deliverResult("世界", null, listOf("天地万物的总称"), "预览")
        assertEquals(PopupPhase.READY, bridge.snapshot().phase)
        bridge.deliverResult("其他", null, listOf("不应采用"), "预览")
        val view = bridge.snapshot()
        assertEquals(DictMark.STALE, view.lastMark)
        assertEquals(1, view.stats.staleCount)
        // stale 结果不覆盖既有 READY 快照。
        assertEquals("世界", view.result?.word)
    }

    @Test
    fun `blank query rejected with reason`() {
        val bridge = bridge()
        bridge.query("  ")
        val view = bridge.snapshot()
        assertEquals(DictMark.REJECTED, view.lastMark)
        assertEquals(1, view.stats.rejectedCount)
        assertTrue(view.reason != null)
    }

    @Test
    fun `timeout fails keeps word and retry returns loading same word`() {
        val bridge = bridge()
        bridge.query("世界")
        bridge.timeout()
        assertEquals(PopupPhase.FAILED, bridge.snapshot().phase)
        assertEquals("世界", bridge.snapshot().currentQuery)
        bridge.retry()
        val view = bridge.snapshot()
        assertEquals(PopupPhase.LOADING, view.phase)
        assertEquals("世界", view.currentQuery)
    }

    @Test
    fun `dismiss keeps cache and repeat query hits cache`() {
        val bridge = bridge()
        bridge.query("世界")
        bridge.deliverResult("世界", null, listOf("释义"), "预览")
        bridge.dismiss()
        assertEquals(PopupPhase.IDLE, bridge.snapshot().phase)
        assertNull(bridge.snapshot().result)
        bridge.query("世界")
        val view = bridge.snapshot()
        assertEquals(PopupPhase.READY, view.phase)
        assertEquals(DictMark.CACHED, view.lastMark)
        assertEquals(1, view.stats.cachedCount)
    }

    @Test
    fun `empty definitions lands not found not failed`() {
        val bridge = bridge()
        bridge.query("生僻词")
        bridge.deliverResult("生僻词", null, emptyList(), "预览")
        val view = bridge.snapshot()
        assertEquals(PopupPhase.NOT_FOUND, view.phase)
        assertEquals(DictStage.Ready, view.stage)
    }
}
