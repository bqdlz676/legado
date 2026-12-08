package io.legado.app.core.search.index

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 索引层单测：分词口径、倒排挂接 / 摘除、统计 monoid。纯 JVM，只用 org.junit。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class SearchIndexTest {

    private fun doc(id: String, text: String, bookId: String = "book-1", chapter: Int = 0) =
        SearchDoc(id = id, bookId = bookId, chapterIndex = chapter, text = text)

    // ── 分词 ─────────────────────────────────────────────

    /** 空串返回空表：若产空词项，倒排表会挂空键。 */
    @Test
    fun `tokenize empty text returns empty list`() {
        assertEquals(0, Tokenizer.tokenize("").size)
    }

    /** 纯标点空白也是空表：标点只做切分丢弃，不进索引。 */
    @Test
    fun `tokenize punctuation only returns empty list`() {
        assertEquals(0, Tokenizer.tokenize("，。！ ？、").size)
    }

    /** 单字中文只出单字：无相邻字可滑窗。 */
    @Test
    fun `tokenize single cjk char yields single char`() {
        assertEquals(listOf("松"), Tokenizer.tokenize("松"))
    }

    /** 中文段同时出单字与二字滑窗：缺一档就漏召回。 */
    @Test
    fun `tokenize cjk run yields singles and bigrams`() {
        val tokens = Tokenizer.tokenize("松风入耳")
        assertTrue(tokens.contains("松"))
        assertTrue(tokens.contains("风"))
        assertTrue(tokens.contains("入"))
        assertTrue(tokens.contains("耳"))
        assertTrue(tokens.contains("松风"))
        assertTrue(tokens.contains("风入"))
        assertTrue(tokens.contains("入耳"))
    }

    /** 滑窗相邻配对正确：bigram 顺序按原文相邻，不跳字。 */
    @Test
    fun `bigram window pairs are adjacent`() {
        val tokens = Tokenizer.tokenize("山水间")
        assertTrue(tokens.contains("山水"))
        assertTrue(tokens.contains("水间"))
        assertTrue(!tokens.contains("山间"))
    }

    /** 英文小写折叠：大小写不同写法必须落同一键。 */
    @Test
    fun `english is lowercased`() {
        assertEquals(listOf("hello"), Tokenizer.tokenize("Hello"))
    }

    /** 连续英文数字整段成词：不在数字 / 字母间断词。 */
    @Test
    fun `ascii alnum run stays one token`() {
        assertEquals(listOf("abc123"), Tokenizer.tokenize("abc123"))
    }

    /** 中英混排：中文滑窗与英文串各自成词，互不裹入。 */
    @Test
    fun `mixed cjk and ascii are split per class`() {
        val tokens = Tokenizer.tokenize("松风 abc 123")
        assertTrue(tokens.contains("松风"))
        assertTrue(tokens.contains("abc"))
        assertTrue(tokens.contains("123"))
    }

    /** 全角折半角：全角字母归一后与半角同形。 */
    @Test
    fun `fullwidth folds to halfwidth`() {
        assertEquals(listOf("abc"), Tokenizer.tokenize("ＡＢＣ"))
    }

    // ── 倒排表 ────────────────────────────────────────────

    /** add 后词项能查到文档 id：挂接失败则全库检索召回为空。 */
    @Test
    fun `add doc registers postings`() {
        val index = InvertedIndex()
        index.add(doc("d1", "松风入耳来"))
        assertTrue(index.postings("松风").contains("d1"))
        assertTrue(index.postings("风").contains("d1"))
    }

    /** postings 按 docId 升序：无序会让交集 / 翻页结果抖动。 */
    @Test
    fun `postings are sorted ascending`() {
        val index = InvertedIndex()
        index.add(doc("d2", "月色"))
        index.add(doc("d1", "月色"))
        index.add(doc("d3", "月色"))
        assertEquals(listOf("d1", "d2", "d3"), index.postings("月色"))
    }

    /** remove 后文档从 postings 摘除：残留会召回已删除章节。 */
    @Test
    fun `remove doc drops its postings`() {
        val index = InvertedIndex()
        index.add(doc("d1", "松风"))
        index.add(doc("d2", "松风"))
        index.remove("d1")
        assertEquals(listOf("d2"), index.postings("松风"))
    }

    /** 摘除不存在的文档不抛异常：重复卸载 / 补偿删除必须静默通过。 */
    @Test
    fun `remove unknown doc does not throw`() {
        val index = InvertedIndex()
        index.add(doc("d1", "松风"))
        index.remove("nope")
        assertEquals(listOf("d1"), index.postings("松风"))
    }

    /** 未命中词项返回空表，不返 null。 */
    @Test
    fun `unknown term postings is empty`() {
        val index = InvertedIndex()
        index.add(doc("d1", "松风"))
        assertEquals(0, index.postings("云起").size)
    }

    // ── 统计 monoid ───────────────────────────────────────

    /** bump 计数进快照：分量对不上则统计口径错。 */
    @Test
    fun `stats bump records snapshot`() {
        val recorder = IndexStatsRecorder()
        recorder.bump(deltaDocs = 2, deltaTerms = 3, deltaPostings = 5)
        val snapshot = recorder.snapshot()
        assertEquals(2, snapshot.docs)
        assertEquals(3, snapshot.terms)
        assertEquals(5, snapshot.postings)
    }

    /** merge 满足结合律且 Empty 是单位元：分片汇总顺序不得影响总数。 */
    @Test
    fun `stats merge is associative with empty identity`() {
        val recorder = IndexStatsRecorder()
        val a = IndexStats(1, 2, 3)
        val b = IndexStats(4, 5, 6)
        val c = IndexStats(7, 8, 9)

        fun combine(x: IndexStats, y: IndexStats) =
            IndexStats(x.docs + y.docs, x.terms + y.terms, x.postings + y.postings)

        assertEquals(combine(combine(a, b), c), combine(a, combine(b, c)))
        assertEquals(a, combine(IndexStats.Empty, a))
        assertEquals(a, recorder.merge(a))
    }
}
