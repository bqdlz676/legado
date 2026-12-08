package io.legado.app.core.host.dictionarypopup

import io.legado.app.core.host.dictionarypopup.DictMark
import io.legado.app.core.host.dictionarypopup.DictResult
import io.legado.app.core.host.dictionarypopup.DictStage
import io.legado.app.core.host.dictionarypopup.DictionaryEvent
import io.legado.app.core.host.dictionarypopup.DictionaryPopupHost
import io.legado.app.core.host.dictionarypopup.PopupPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 词典弹窗状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class DictionaryPopupHostTest {

    private fun host() = DictionaryPopupHost()

    private fun result(word: String, definitions: List<String>, source: String = "kjd") =
        DictResult(word = word, phonetic = null, definitions = definitions, source = source)

    @Test
    fun `query new word enters loading`() {
        val h = host()
        h.dispatch(DictionaryEvent.Query("沧浪"))
        assertEquals(PopupPhase.LOADING, h.phase)
        assertEquals("沧浪", h.currentQuery)
        assertEquals(DictStage.Ready, h.stage)
    }

    @Test
    fun `repeat query while loading is dedup without resend`() {
        val h = host()
        h.dispatch(DictionaryEvent.Query("孤舟"))
        h.dispatch(DictionaryEvent.Query("孤舟"))
        assertEquals(PopupPhase.LOADING, h.phase)
        assertEquals(DictMark.DEDUP, h.lastMark)
        assertEquals(1, h.stats.dedupCount)
    }

    @Test
    fun `result matching query becomes ready`() {
        val h = host()
        h.dispatch(DictionaryEvent.Query("蓑衣"))
        h.dispatch(DictionaryEvent.Result(result("蓑衣", listOf("防雨衣具"))))
        assertEquals(PopupPhase.READY, h.phase)
        assertEquals("防雨衣具", h.result?.definitions?.first())
        assertEquals(DictMark.PLAIN, h.lastMark)
    }

    @Test
    fun `empty definitions is not found not failed`() {
        val h = host()
        h.dispatch(DictionaryEvent.Query("杳渺"))
        h.dispatch(DictionaryEvent.Result(result("杳渺", emptyList())))
        assertEquals(PopupPhase.NOT_FOUND, h.phase)
        assertEquals(DictStage.Ready, h.stage)
    }

    @Test
    fun `mismatched result is stale and dropped`() {
        val h = host()
        h.dispatch(DictionaryEvent.Query("洞庭"))
        h.dispatch(DictionaryEvent.Result(result("潇湘", listOf("地名"))))
        assertEquals(PopupPhase.LOADING, h.phase)
        assertNull(h.result)
        assertEquals(DictMark.STALE, h.lastMark)
        assertEquals(1, h.stats.staleCount)
        assertEquals(DictStage.Degraded, h.stage)
    }

    @Test
    fun `timeout from loading fails and keeps word`() {
        val h = host()
        h.dispatch(DictionaryEvent.Query("潇湘"))
        h.dispatch(DictionaryEvent.Timeout)
        assertEquals(PopupPhase.FAILED, h.phase)
        assertEquals("潇湘", h.currentQuery)
        assertEquals(DictStage.Failed, h.stage)
    }

    @Test
    fun `retry after failed returns to loading same word`() {
        val h = host()
        h.dispatch(DictionaryEvent.Query("青衫"))
        h.dispatch(DictionaryEvent.Timeout)
        h.dispatch(DictionaryEvent.Retry)
        assertEquals(PopupPhase.LOADING, h.phase)
        assertEquals("青衫", h.currentQuery)
    }

    @Test
    fun `dismiss goes idle but keeps cache`() {
        val h = host()
        h.dispatch(DictionaryEvent.Query("客栈"))
        h.dispatch(DictionaryEvent.Result(result("客栈", listOf("旅舍"))))
        h.dispatch(DictionaryEvent.Dismiss)
        assertEquals(PopupPhase.IDLE, h.phase)
        assertNull(h.currentQuery)
        assertNull(h.result)
        assertEquals(DictStage.Empty, h.stage)
    }

    @Test
    fun `cached repeat query after dismiss directly ready`() {
        val h = host()
        h.dispatch(DictionaryEvent.Query("渔火"))
        h.dispatch(DictionaryEvent.Result(result("渔火", listOf("夜间渔船上的灯火"))))
        h.dispatch(DictionaryEvent.Dismiss)
        h.dispatch(DictionaryEvent.Query("渔火"))
        assertEquals(PopupPhase.READY, h.phase)
        assertEquals(DictMark.CACHED, h.lastMark)
        assertEquals(1, h.stats.cachedCount)
    }

    @Test
    fun `blank query rejected`() {
        val h = host()
        h.dispatch(DictionaryEvent.Query("   "))
        assertEquals(PopupPhase.IDLE, h.phase)
        assertEquals(DictMark.REJECTED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `switch word enters loading with new word`() {
        val h = host()
        h.dispatch(DictionaryEvent.Query("千山"))
        h.dispatch(DictionaryEvent.Query("万径"))
        assertEquals(PopupPhase.LOADING, h.phase)
        assertEquals("万径", h.currentQuery)
        assertEquals(0, h.stats.dedupCount)
    }

    @Test
    fun `not found word is not cached and reloads`() {
        val h = host()
        h.dispatch(DictionaryEvent.Query("黾蝥"))
        h.dispatch(DictionaryEvent.Result(result("黾蝥", emptyList())))
        h.dispatch(DictionaryEvent.Dismiss)
        h.dispatch(DictionaryEvent.Query("黾蝥"))
        assertEquals(PopupPhase.LOADING, h.phase)
        assertEquals(DictMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.cachedCount)
    }

    @Test
    fun `stale result does not overwrite previous ready result`() {
        val h = host()
        h.dispatch(DictionaryEvent.Query("孤帆"))
        h.dispatch(DictionaryEvent.Result(result("孤帆", listOf("孤单的船帆"))))
        h.dispatch(DictionaryEvent.Query("远影"))
        h.dispatch(DictionaryEvent.Result(result("孤帆", listOf("过期释义"))))
        // 切换到新词「远影」时新查询已清空 result（DictionaryPopupHost:97-98）；
        // 过期释义按 stale 丢弃不再覆写（:107-113），故 result 保持 null
        assertEquals(null, h.result)
        assertEquals(PopupPhase.LOADING, h.phase)
    }

    @Test
    fun `retry when not failed is invalid`() {
        val h = host()
        h.dispatch(DictionaryEvent.Query("江流"))
        h.dispatch(DictionaryEvent.Retry)
        assertEquals(DictMark.INVALID, h.lastMark)
        assertEquals(PopupPhase.LOADING, h.phase)
    }

    @Test
    fun `timeout when not loading is invalid`() {
        val h = host()
        h.dispatch(DictionaryEvent.Timeout)
        assertEquals(DictMark.INVALID, h.lastMark)
        assertEquals(PopupPhase.IDLE, h.phase)
    }

    @Test
    fun `event total counts every dispatch`() {
        val h = host()
        h.dispatch(DictionaryEvent.Query("客栈"))
        h.dispatch(DictionaryEvent.Result(result("客栈", listOf("旅舍"))))
        h.dispatch(DictionaryEvent.Dismiss)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `snapshot carries all five stat keys`() {
        val h = host()
        h.dispatch(DictionaryEvent.Query("渔火"))
        val snap = h.stats.snapshot()
        assertEquals(
            setOf("eventTotal", "rejectedCount", "dedupCount", "staleCount", "cachedCount"),
            snap.keys,
        )
    }
}
