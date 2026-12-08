package io.legado.app.core.host.searchrecall

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** searchrecall 多源召回排序纯 JVM 单测；纯函数入参，断言均为具体值。 */
class SearchrecallHostTest {

    private fun hit(id: String, field: RecallField, source: String = "src") =
        RecallHit(bookId = id, field = field, source = source)

    private fun seededHost(hits: List<RecallHit>): SearchrecallHost {
        val host = SearchrecallHost()
        host.accept(RecallEvent.DataReady(hits))
        return host
    }

    @Test
    fun `title outranks author outranks body`() {
        val host = seededHost(
            listOf(
                hit("b", RecallField.Author),
                hit("a", RecallField.Body),
                hit("c", RecallField.Title),
            ),
        )
        val result = host.accept(RecallEvent.Compile)
        assertEquals(RecallMark.Ok, result.mark)
        assertEquals(RecallStage.Ready, host.stage())
        assertEquals(listOf("c", "b", "a"), result.ranking.ids)
        assertEquals(3, result.ranking.scores["c"])
        assertEquals(2, result.ranking.scores["b"])
        assertEquals(1, result.ranking.scores["a"])
    }

    @Test
    fun `same book keeps best field score`() {
        val ranking = seededHost(
            listOf(hit("x", RecallField.Body), hit("x", RecallField.Title)),
        ).accept(RecallEvent.Compile).ranking
        assertEquals(listOf("x"), ranking.ids)
        assertEquals(3, ranking.scores["x"])
    }

    @Test
    fun `tie score broken by source count desc`() {
        val host = seededHost(
            listOf(
                hit("a", RecallField.Body, "s1"),
                hit("a", RecallField.Body, "s2"),
                hit("b", RecallField.Body, "s1"),
            ),
        )
        val ranking = host.accept(RecallEvent.Compile).ranking
        assertEquals(listOf("a", "b"), ranking.ids)
        assertEquals(2, ranking.sources["a"])
        assertEquals(1, ranking.sources["b"])
    }

    @Test
    fun `same score and sources broken by id asc`() {
        val ranking = seededHost(
            listOf(hit("b", RecallField.Author), hit("a", RecallField.Author)),
        ).accept(RecallEvent.Compile).ranking
        assertEquals(listOf("a", "b"), ranking.ids)
    }

    @Test
    fun `distinct sources are counted once`() {
        val ranking = seededHost(
            listOf(
                hit("x", RecallField.Title, "s1"),
                hit("x", RecallField.Body, "s1"),
                hit("x", RecallField.Body, "s2"),
            ),
        ).accept(RecallEvent.Compile).ranking
        assertEquals(2, ranking.sources["x"])
    }

    @Test
    fun `snapshot ranking is immutable after new data`() {
        val host = seededHost(listOf(hit("a", RecallField.Body)))
        host.accept(RecallEvent.Compile)
        val snap = host.ranking()
        host.accept(RecallEvent.DataReady(listOf(hit("z", RecallField.Title))))
        host.accept(RecallEvent.Compile)
        assertEquals(listOf("a"), snap.ids)
        assertEquals(listOf("z"), host.ranking().ids)
    }

    @Test
    fun `empty source ranks to empty stage`() {
        val host = seededHost(emptyList())
        val result = host.accept(RecallEvent.Compile)
        assertEquals(RecallMark.EmptySource, result.mark)
        assertEquals(RecallStage.Empty, host.stage())
        assertTrue(result.ranking.ids.isEmpty())
    }

    @Test
    fun `blank book id is filtered and degrades`() {
        val host = seededHost(
            listOf(hit("  ", RecallField.Title), hit("a", RecallField.Body)),
        )
        val result = host.accept(RecallEvent.Compile)
        assertEquals(RecallMark.Degraded, result.mark)
        assertEquals(RecallStage.Degraded, host.stage())
        assertEquals(listOf("a"), result.ranking.ids)
    }

    @Test
    fun `blank source is filtered and degrades`() {
        val host = seededHost(
            listOf(hit("a", RecallField.Title, " "), hit("b", RecallField.Body, "s1")),
        )
        val result = host.accept(RecallEvent.Compile)
        assertEquals(RecallMark.Degraded, result.mark)
        assertEquals(listOf("b"), result.ranking.ids)
    }

    @Test
    fun `all invalid hits fail`() {
        val host = seededHost(
            listOf(hit("", RecallField.Body), hit(" ", RecallField.Author, "")),
        )
        val result = host.accept(RecallEvent.Compile)
        assertEquals(RecallMark.Invalid, result.mark)
        assertEquals(RecallStage.Failed, host.stage())
        assertTrue(result.ranking.ids.isEmpty())
    }

    @Test
    fun `reset clears ranking`() {
        val host = seededHost(listOf(hit("a", RecallField.Title)))
        host.accept(RecallEvent.Compile)
        host.accept(RecallEvent.Reset)
        assertTrue(host.ranking().ids.isEmpty())
        assertEquals(RecallStage.Empty, host.stage())
    }

    @Test
    fun `stats bucket counts`() {
        val host = seededHost(
            listOf(
                hit("a", RecallField.Title, "s1"),
                hit("b", RecallField.Body, "s2"),
                hit(" ", RecallField.Body, "s3"),
            ),
        )
        host.accept(RecallEvent.Compile)
        val s = host.stats().snapshot()
        assertEquals(2, s["hits"])
        assertEquals(2, s["ranked"])
        assertEquals(1, s["invalid"])
        assertEquals(2, s["sources"])
    }

    @Test
    fun `unsorted input stays ordered`() {
        val ranking = seededHost(
            listOf(
                hit("c", RecallField.Body),
                hit("a", RecallField.Title),
                hit("b", RecallField.Author),
            ),
        ).accept(RecallEvent.Compile).ranking
        assertEquals(listOf("a", "b", "c"), ranking.ids)
    }

    @Test
    fun `author weight sits between title and body`() {
        assertEquals(3, RecallField.Title.weight)
        assertEquals(2, RecallField.Author.weight)
        assertEquals(1, RecallField.Body.weight)
    }

    // 主路径：rank 纯函数直调，标题档命中得分 3 居首。
    @Test
    fun `rank pure function orders title first`() {
        val ranking = SearchrecallHost().rank(
            listOf(hit("b", RecallField.Body), hit("a", RecallField.Title)),
        )
        assertEquals(listOf("a", "b"), ranking.ids)
        assertEquals(3, ranking.scores["a"])
    }

    // 边界：空命中归并回空榜单，得分与来源映射均为空。
    @Test
    fun `rank empty hits returns empty ranking`() {
        val ranking = SearchrecallHost().rank(emptyList())
        assertTrue(ranking.ids.isEmpty())
        assertTrue(ranking.scores.isEmpty())
        assertTrue(ranking.sources.isEmpty())
    }
}
