package io.legado.app.ui.config.preview

import io.legado.app.core.host.searchrecall.RecallField
import io.legado.app.core.host.searchrecall.RecallHit
import io.legado.app.core.host.searchrecall.RecallMark
import io.legado.app.core.host.searchrecall.RecallStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 召回排序预览桥单测：经 [RecallPreviewBridge] 对 core `searchrecall` Host 做断言。
 * 断言对象为榜单顺序 / 档位得分 / 来源数 / 四态 / 标记 / 统计计数；数值按 core 真实输出
 * 手算得出，改坏行为即变红，不做子串放宽。
 */
class RecallPreviewBridgeTest {

    private fun bridge() = RecallPreviewBridge()

    private fun hit(id: String, field: RecallField, source: String = "src") =
        RecallHit(bookId = id, field = field, source = source)

    @Test
    fun `fresh bridge starts empty with zero stats`() {
        val view = bridge().snapshot()
        assertEquals(RecallStage.Empty, view.stage)
        assertTrue(view.ids.isEmpty())
        assertTrue(view.scores.isEmpty())
        assertNull(view.reason)
        assertEquals(0, view.stats.hits)
        assertEquals(0, view.stats.ranked)
        assertEquals(0, view.stats.invalid)
        assertEquals(0, view.stats.sources)
    }

    @Test
    fun `title outranks author outranks body`() {
        val bridge = bridge()
        val view = bridge.submit(
            listOf(
                hit("b", RecallField.Author),
                hit("a", RecallField.Body),
                hit("c", RecallField.Title),
            ),
        )
        assertEquals(listOf("c", "b", "a"), view.ids)
        assertEquals(3, view.scores["c"])
        assertEquals(2, view.scores["b"])
        assertEquals(1, view.scores["a"])
        assertEquals(RecallMark.Ok, view.mark)
        assertEquals(RecallStage.Ready, view.stage)
    }

    @Test
    fun `same book keeps best field score`() {
        val view = bridge().submit(
            listOf(
                hit("x", RecallField.Body),
                hit("x", RecallField.Title),
            ),
        )
        assertEquals(listOf("x"), view.ids)
        assertEquals(3, view.scores["x"])
    }

    @Test
    fun `tie score broken by source count then id asc`() {
        val view = bridge().submit(
            listOf(
                hit("a", RecallField.Body, "s1"),
                hit("a", RecallField.Body, "s2"),
                hit("b", RecallField.Body, "s1"),
            ),
        )
        assertEquals(listOf("a", "b"), view.ids)
        assertEquals(2, view.sources["a"])
        assertEquals(1, view.sources["b"])
    }

    @Test
    fun `blank book id is filtered and degrades`() {
        val bridge = bridge()
        val view = bridge.submit(
            listOf(
                hit("  ", RecallField.Title),
                hit("a", RecallField.Body),
            ),
        )
        assertEquals(RecallMark.Degraded, view.mark)
        assertEquals(RecallStage.Degraded, view.stage)
        assertEquals(listOf("a"), view.ids)
        assertEquals(1, view.stats.invalid)
        assertEquals(1, view.stats.ranked)
    }

    @Test
    fun `all invalid hits fail with reason`() {
        val bridge = bridge()
        val view = bridge.submit(
            listOf(
                hit("", RecallField.Body),
                hit(" ", RecallField.Author, ""),
            ),
        )
        assertEquals(RecallMark.Invalid, view.mark)
        assertEquals(RecallStage.Failed, view.stage)
        assertTrue(view.ids.isEmpty())
        assertTrue(view.reason != null)
    }

    @Test
    fun `empty submission lands empty stage`() {
        val bridge = bridge()
        val view = bridge.submit(emptyList())
        assertEquals(RecallMark.EmptySource, view.mark)
        assertEquals(RecallStage.Empty, view.stage)
        assertTrue(view.ids.isEmpty())
    }

    @Test
    fun `reset clears ranking while stats persist`() {
        val bridge = bridge()
        bridge.submit(listOf(hit("a", RecallField.Title)))
        val view = bridge.reset()
        assertEquals(RecallStage.Empty, view.stage)
        assertTrue(view.ids.isEmpty())
        assertNull(view.reason)
        assertTrue(bridge.snapshot().stats.hits >= 1)
    }

    @Test
    fun `parser drops malformed and blank lines without hitting host`() {
        val raw = "x,title,源A\ny,author,源B\n,title,源C\nz,body\n"
        val hits = RecallPreviewBridge.parseHits(raw)
        assertEquals(2, hits.size)
        assertEquals("x", hits[0].bookId)
        assertEquals(RecallField.Title, hits[0].field)
        assertEquals("源A", hits[0].source)
        assertEquals("y", hits[1].bookId)
        assertEquals(RecallField.Author, hits[1].field)
    }
}
