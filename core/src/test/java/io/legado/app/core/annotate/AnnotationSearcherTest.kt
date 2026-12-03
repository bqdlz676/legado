package io.legado.app.core.annotate

import io.legado.app.core.annotate.AnnotationSearchState.AnnotationEntry
import io.legado.app.core.annotate.AnnotationSearchState.SearchState.Hit
import io.legado.app.core.annotate.AnnotationSearchState.MatchField
import io.legado.app.core.annotate.AnnotationSearchState.SearchState.NoHit
import io.legado.app.core.annotate.AnnotationSearchState.SearchState.Rejected
import io.legado.app.core.annotate.AnnotationSearchState.RejectReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [AnnotationSearcher] 批注内检索单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：单 / 多条命中、大小写不敏感、中文子串、无命中、三类拒绝、上限截断与
 * 总数回报、三级排序键、幂等、片段下标、子串即命中不切词边界；每条用例标注「改坏哪条生产规则会让它红」。
 */
class AnnotationSearcherTest {

    /** 夹具快捷构造条目；默认引文空、笔记空、时间戳 0，便于逐条覆盖匹配字段与排序键。 */
    private fun entry(
        id: String,
        quote: String = "",
        note: String = "",
        createdAt: Long = 0L,
    ): AnnotationEntry = AnnotationEntry(
        id = id,
        quoteText = quote,
        noteText = note,
        createdAt = createdAt,
    )

    @Test
    fun `单条引文单命中返回命中态`() {
        // 红点：匹配走错字段、或命中片段被丢，状态类型 / 片段条数断言会红。
        val state = AnnotationSearcher.search(
            entries = listOf(entry("a1", quote = "春江潮水连海平")),
            keyword = "潮水",
        )
        val hit = state as Hit
        assertEquals(1, hit.totalCount)
        assertEquals(0, hit.dropped)
        assertEquals(listOf("a1"), hit.matches.map { it.entry.id })
        assertEquals(1, hit.matches.single().hitCount)
    }

    @Test
    fun `单条多处命中各自成条并计入命中次数`() {
        // 红点：重叠 / 相邻命中被去重合并，或 hitCount 与片段条数不符，条数断言会红。
        val state = AnnotationSearcher.search(
            entries = listOf(entry("a1", quote = "山风之间有山风有风")),
            keyword = "山风",
        )
        val hit = state as Hit
        val matched = hit.matches.single()
        assertEquals(2, matched.hitCount)
        assertEquals(2, matched.snippets.size)
    }

    @Test
    fun `多条各自命中各自带出片段`() {
        // 红点：跨条目串片段、或未命中条目混入结果，条目 id 与片段归属断言会红。
        val state = AnnotationSearcher.search(
            entries = listOf(
                entry("a1", quote = "松风吹解带"),
                entry("a2", quote = "明月照素心"),
                entry("a3", quote = "清泉石上流"),
            ),
            keyword = "明月",
        )
        val hit = state as Hit
        assertEquals(1, hit.totalCount)
        assertEquals("a2", hit.matches.single().entry.id)
        assertEquals(MatchField.Quote, hit.matches.single().snippets.single().field)
    }

    @Test
    fun `大小写不敏感匹配`() {
        // 红点：比对误区分大小写，大写关键词匹配不到小写原文，命中条数断言会红。
        val state = AnnotationSearcher.search(
            entries = listOf(entry("a1", note = "konstantin 注疏")),
            keyword = "KONSTANTIN",
        )
        val hit = state as Hit
        assertEquals(1, hit.totalCount)
        assertEquals("konstantin", hit.matches.single().snippets.single().text)
    }

    @Test
    fun `中文子串命中`() {
        // 红点：中文按词边界过滤导致子串漏配，无命中态断言会红。
        val state = AnnotationSearcher.search(
            entries = listOf(entry("a1", quote = "落文记")),
            keyword = "文记",
        )
        val hit = state as Hit
        assertEquals("文记", hit.matches.single().snippets.single().text)
    }

    @Test
    fun `无命中返回无命中态并回传关键词`() {
        // 红点：未命中被误判命中、或关键词未回传，状态类型 / 回传词断言会红。
        val state = AnnotationSearcher.search(
            entries = listOf(entry("a1", quote = "松风", note = "素心")),
            keyword = "清泉",
        )
        val noHit = state as NoHit
        assertEquals("清泉", noHit.keyword)
    }

    @Test
    fun `空白关键词拒绝为空白原因`() {
        // 红点：空白被当合法查询进扫描，或落错原因码，状态类型 / 原因断言会红。
        val state = AnnotationSearcher.search(
            entries = listOf(entry("a1", quote = "松风")),
            keyword = "   ",
        )
        val rejected = state as Rejected
        assertEquals(RejectReason.BlankKeyword, rejected.reason)
        assertTrue(rejected.detail.isNotBlank())
        assertEquals(null, rejected.offendingId)
    }

    @Test
    fun `关键词短于最短长度拒绝`() {
        // 红点：单字查询被放行匹配，或落错原因码，状态类型 / 原因断言会红。
        val state = AnnotationSearcher.search(
            entries = listOf(entry("a1", quote = "松风")),
            keyword = "松",
        )
        val rejected = state as Rejected
        assertEquals(RejectReason.KeywordTooShort, rejected.reason)
        assertTrue(rejected.detail.contains("最短长度"))
    }

    @Test
    fun `条目文本超上限拒绝并带回条目标识`() {
        // 红点：超限条目被静默截断后参与匹配，或标识丢失，状态类型 / 原因 / 标识断言会红。
        val tooLong = entry("bad1", note = "字".repeat(2001))
        val state = AnnotationSearcher.search(
            entries = listOf(entry("a1", quote = "松风"), tooLong),
            keyword = "松风",
        )
        val rejected = state as Rejected
        assertEquals(RejectReason.TextTooLong, rejected.reason)
        assertEquals("bad1", rejected.offendingId)
    }

    @Test
    fun `结果上限截断并回报总数与丢弃条数`() {
        // 红点：截断静默丢结果、总数只报保留条数，totalCount / dropped 断言会红。
        val entries = listOf(
            entry("a1", quote = "松风"),
            entry("a2", quote = "松风"),
            entry("a3", quote = "松风"),
        )
        val state = AnnotationSearcher.search(entries = entries, keyword = "松风", maxResults = 2)
        val hit = state as Hit
        assertEquals(3, hit.totalCount)
        assertEquals(2, hit.matches.size)
        assertEquals(1, hit.dropped)
    }

    @Test
    fun `命中次数优先于创建时间排序`() {
        // 红点：时间戳压过命中次数作为首键，排序首位断言会红。
        val entries = listOf(
            entry("older", quote = "山山山山", createdAt = 100L),
            entry("newer", quote = "山山", createdAt = 200L),
        )
        val state = AnnotationSearcher.search(entries = entries, keyword = "山山")
        val hit = state as Hit
        assertEquals("older", hit.matches.first().entry.id)
        assertEquals("newer", hit.matches.last().entry.id)
    }

    @Test
    fun `命中次数相同按创建时间倒序`() {
        // 红点：同次数按时间正序或稳定入参序，次序断言会红。
        val entries = listOf(
            entry("first", quote = "松风", createdAt = 100L),
            entry("second", quote = "松风", createdAt = 300L),
            entry("third", quote = "松风", createdAt = 200L),
        )
        val state = AnnotationSearcher.search(entries = entries, keyword = "松风")
        val hit = state as Hit
        assertEquals(listOf("second", "third", "first"), hit.matches.map { it.entry.id })
    }

    @Test
    fun `时间相同按 id 字典序兜底`() {
        // 红点：同时间退到 hash 序或入参序，字典序断言会红。
        val entries = listOf(
            entry("b2", quote = "松风", createdAt = 100L),
            entry("a1", quote = "松风", createdAt = 100L),
            entry("c3", quote = "松风", createdAt = 100L),
        )
        val state = AnnotationSearcher.search(entries = entries, keyword = "松风")
        val hit = state as Hit
        assertEquals(listOf("a1", "b2", "c3"), hit.matches.map { it.entry.id })
    }

    @Test
    fun `重复调用同一输入结果一致幂等`() {
        // 红点：排序依赖 hash 序或内部可变状态，两次调用结果不一致，逐条断言会红。
        val entries = listOf(
            entry("b2", quote = "山山山山", createdAt = 100L),
            entry("a1", quote = "山山", createdAt = 100L),
            entry("c3", note = "山山山山", createdAt = 200L),
        )
        val first = AnnotationSearcher.search(entries = entries, keyword = "山山")
        val second = AnnotationSearcher.search(entries = entries, keyword = "山山")
        assertEquals(first.toString(), second.toString())
        val hit = second as Hit
        assertEquals(listOf("c3", "b2", "a1"), hit.matches.map { it.entry.id })
    }

    @Test
    fun `片段下标为原文半开区间且切片正确`() {
        // 红点：下标跨字段折算或片段取错区间，start / end / text 断言会红。
        val state = AnnotationSearcher.search(
            entries = listOf(entry("a1", quote = "春江潮水连海平")),
            keyword = "潮水",
        )
        val snippet = (state as Hit).matches.single().snippets.single()
        assertEquals(2, snippet.start)
        assertEquals(4, snippet.end)
        assertEquals("潮水", snippet.text)
        assertEquals(MatchField.Quote, snippet.field)
    }

    @Test
    fun `子串即命中不做词边界切分`() {
        // 红点：引入词边界规则，复合词内部子串被漏配，命中条数断言会红。
        val state = AnnotationSearcher.search(
            entries = listOf(entry("a1", quote = "学生时代人物志")),
            keyword = "生时",
        )
        val hit = state as Hit
        val snippet = hit.matches.single().snippets.single()
        assertEquals(1, snippet.start)
        assertEquals("生时", snippet.text)
    }

    @Test
    fun `笔记文本命中片段标识为 Note`() {
        // 红点：笔记命中误记为引文字段，或笔记文本未参与扫描，字段标识断言会红。
        val state = AnnotationSearcher.search(
            entries = listOf(entry("a1", quote = "", note = "此处用典出自《庄子》")),
            keyword = "庄子",
        )
        val snippet = (state as Hit).matches.single().snippets.single()
        assertEquals(MatchField.Note, snippet.field)
        assertEquals("庄子", snippet.text)
    }

    @Test
    fun `空条目表返回无命中态`() {
        // 红点：空表落命中态或拒绝态，状态类型断言会红。
        val state = AnnotationSearcher.search(entries = emptyList(), keyword = "松风")
        assertTrue(state is NoHit)
        assertEquals("松风", (state as NoHit).keyword)
    }

    @Test
    fun `相邻重叠位置各自成条`() {
        // 红点：重叠命中只记首个，片段条数断言会红。
        val state = AnnotationSearcher.search(
            entries = listOf(entry("a1", quote = "aaaa")),
            keyword = "aa",
        )
        val snippets = (state as Hit).matches.single().snippets
        assertEquals(3, snippets.size)
        assertEquals(listOf(0, 1, 2), snippets.map { it.start })
    }

    @Test
    fun `截断后保留条目仍按排序口径有序`() {
        // 红点：截断分支绕过排序键，保留条目次序断言会红。
        val entries = listOf(
            entry("z1", quote = "山山", createdAt = 50L),
            entry("m2", quote = "山山山山", createdAt = 50L),
            entry("a3", quote = "山山山山", createdAt = 90L),
        )
        val state = AnnotationSearcher.search(entries = entries, keyword = "山山", maxResults = 2)
        val hit = state as Hit
        assertEquals(3, hit.totalCount)
        assertEquals(listOf("a3", "m2"), hit.matches.map { it.entry.id })
        assertEquals(1, hit.dropped)
        assertNotNull(hit.matches)
    }
}
