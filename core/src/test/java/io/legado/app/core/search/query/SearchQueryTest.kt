package io.legado.app.core.search.query

import io.legado.app.core.search.index.InvertedIndex
import io.legado.app.core.search.index.SearchDoc
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 查询层单测：语法解析、求值布尔组合、打分排名、片段高亮。纯 JVM，只用 org.junit。
 */
class SearchQueryTest {

    private fun doc(id: String, text: String, bookId: String = "book-1", chapter: Int = 0) =
        SearchDoc(id = id, bookId = bookId, chapterIndex = chapter, text = text)

    /** 构造夹具：倒排表 + 文档表同步挂接。 */
    private fun fixture(vararg docs: SearchDoc): Pair<InvertedIndex, Map<String, SearchDoc>> {
        val index = InvertedIndex()
        val map = mutableMapOf<String, SearchDoc>()
        for (d in docs) {
            index.add(d)
            map[d.id] = d
        }
        return index to map
    }

    // ── 语法解析 ─────────────────────────────────────────

    /** 裸词项解析为 Term。 */
    @Test
    fun `parse bare word becomes term`() {
        val q = QueryParser.parse("松风")
        assertTrue(q is Query.Term && q.value == "松风")
    }

    /** 空格相邻词项按 AND 组合。 */
    @Test
    fun `parse space combines and`() {
        val q = QueryParser.parse("松风 月色")
        assertEquals(true, q is Query.And)
        q as Query.And
        assertTrue(q.left is Query.Term && q.right is Query.Term)
    }

    /** `|` 两侧按 OR 组合。 */
    @Test
    fun `parse pipe combines or`() {
        val q = QueryParser.parse("松风 | 云起")
        assertEquals(true, q is Query.Or)
        q as Query.Or
        assertTrue(q.left is Query.Term && q.right is Query.Term)
    }

    /** `-` 前缀包成 NOT。 */
    @Test
    fun `parse dash prefix becomes not`() {
        val q = QueryParser.parse("-云起")
        assertEquals(true, q is Query.Not)
        q as Query.Not
        assertTrue(q.inner is Query.Term && q.inner.value == "云起")
    }

    /** 双引号包裹解析为 Phrase。 */
    @Test
    fun `parse quoted becomes phrase`() {
        val q = QueryParser.parse("\"松风入耳\"")
        assertTrue(q is Query.Phrase && q.value == "松风入耳")
    }

    /** 引号未闭合不抛异常，整串退化为 Term。 */
    @Test
    fun `unbalanced quote degrades to term`() {
        val q = QueryParser.parse("\"松风入耳")
        assertEquals(true, q is Query.Term)
    }

    // ── 求值 ─────────────────────────────────────────────

    /** Term 走倒排召回。 */
    @Test
    fun `eval term returns postings`() {
        val (index, docs) = fixture(
            doc("d1", "松风入耳来"),
            doc("d2", "云起天边"),
        )
        val evaluator = QueryEvaluator(index, docs)
        assertEquals(listOf("d1"), evaluator.eval(Query.Term("松风")))
    }

    /** And 取两侧交集。 */
    @Test
    fun `eval and intersects`() {
        val (index, docs) = fixture(
            doc("d1", "松风 月色"),
            doc("d2", "松风拂柳"),
            doc("d3", "月色入怀"),
        )
        val evaluator = QueryEvaluator(index, docs)
        val q = Query.And(Query.Term("松风"), Query.Term("月色"))
        assertEquals(listOf("d1"), evaluator.eval(q))
    }

    /** Or 取两侧并集。 */
    @Test
    fun `eval or unions`() {
        val (index, docs) = fixture(
            doc("d1", "松风"),
            doc("d2", "云起"),
            doc("d3", "山色"),
        )
        val evaluator = QueryEvaluator(index, docs)
        val q = Query.Or(Query.Term("松风"), Query.Term("云起"))
        assertEquals(listOf("d1", "d2"), evaluator.eval(q))
    }

    /** Not 在已入库范围内取补集。 */
    @Test
    fun `eval not complements within docs`() {
        val (index, docs) = fixture(
            doc("d1", "松风"),
            doc("d2", "云起"),
            doc("d3", "山色"),
        )
        val evaluator = QueryEvaluator(index, docs)
        val q = Query.Not(Query.Term("云起"))
        assertEquals(listOf("d1", "d3"), evaluator.eval(q))
    }

    /** Phrase 要求连续子串命中。 */
    @Test
    fun `eval phrase matches contiguous substring`() {
        val (index, docs) = fixture(
            doc("d1", "松风入耳来"),
            doc("d2", "松风过耳"),
        )
        val evaluator = QueryEvaluator(index, docs)
        assertEquals(listOf("d1"), evaluator.eval(Query.Phrase("松风入耳")))
    }

    /** 求值结果按 docId 升序，两次调用一致：排序不确定会让翻页抖动。 */
    @Test
    fun `eval result is deterministically sorted`() {
        val (index, docs) = fixture(
            doc("d3", "月色"),
            doc("d1", "月色"),
            doc("d2", "月色"),
        )
        val evaluator = QueryEvaluator(index, docs)
        val first = evaluator.eval(Query.Term("月色"))
        val second = evaluator.eval(Query.Term("月色"))
        assertEquals(listOf("d1", "d2", "d3"), first)
        assertEquals(first, second)
    }

    // ── 打分排名 ──────────────────────────────────────────

    /** 词频高的文档分数更高。 */
    @Test
    fun `score rises with term frequency`() {
        val low = doc("d1", "松风")
        val high = doc("d2", "松风松风松风")
        assertTrue(Scorer.score(high, listOf("松风")) > Scorer.score(low, listOf("松风")))
    }

    /** 短语连续命中拿到单独加成。 */
    @Test
    fun `phrase hit gets separate bonus`() {
        val doc = doc("d1", "松风入耳来")
        val score = Scorer.score(doc, listOf("松风入耳"))
        assertTrue(score > 0f)
    }

    /** 排名按分数降序。 */
    @Test
    fun `rank orders by score descending`() {
        val weak = doc("d1", "月色")
        val strong = doc("d2", "松风松风松风")
        val ranked = Scorer.rank(
            listOf(weak to 1f, strong to 3f),
        )
        assertEquals(listOf(strong, weak), ranked)
    }

    /** 同分按 docId 升序：确定的兜底次序。 */
    @Test
    fun `rank tie breaks by docId ascending`() {
        val d2 = doc("d2", "月色")
        val d1 = doc("d1", "月色")
        val ranked = Scorer.rank(listOf(d2 to 2f, d1 to 2f))
        assertEquals(listOf(d1, d2), ranked)
    }

    // ── 片段高亮 ──────────────────────────────────────────

    /** 片段两端钳进正文边界，高亮区间不越出片段。 */
    @Test
    fun `snippet and highlights stay in bounds`() {
        val d = doc("d1", "松风入耳来")
        val hit = toHit(d, listOf("松风"), radius = 100)
        assertEquals("松风入耳来", hit.snippet)
        assertTrue(hit.highlights.isNotEmpty())
        for (range in hit.highlights) {
            assertTrue(range.first >= 0)
            assertTrue(range.last < hit.snippet.length)
        }
    }

    /** 相交高亮区间合并，不重叠。 */
    @Test
    fun `highlights do not overlap`() {
        val d = doc("d1", "松风入耳来")
        val hit = toHit(d, listOf("松风", "松"), radius = 30)
        for (i in hit.highlights.indices) {
            for (j in i + 1 until hit.highlights.size) {
                assertTrue(hit.highlights[i].last < hit.highlights[j].first)
            }
        }
    }
}
