package io.legado.app.core.compute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SearchHitRanker] 检索命中排序与高亮切分单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：字段权重、命中密度、词位前置、短文优先、同分按 id 稳定、
 * 重叠 / 相邻命中合并、偏移越界拒绝、空查询、超上限截断报数、权重和 0、负密度、
 * 重复命中去重、确定性；每条用例标注「改坏哪条规则会让它红」。
 */
class SearchHitRankerTest {

    /** 造指定长度的等长占位文本：打分对比时把长度变量钉死，只留被测因子起作用。 */
    private fun pad(length: Int): String {
        val unit = "甲乙丙丁戊己庚辛壬癸"
        return unit.repeat((length / unit.length) + 1).take(length)
    }

    /** 取 Ranked 分支的结果行列表；非 Ranked 态直接红，避免空断言。 */
    private fun rankedHits(result: SearchRankResult): List<RankedHit> {
        assertTrue(result is SearchRankResult.Ranked)
        return (result as SearchRankResult.Ranked).hits
    }

    @Test
    fun `单字段多命中文档排在单命中之前`() {
        // 红点：同字段命中次数不进底分，或同字段排序被密度 / 长度变量带偏，本断言红。
        val hits = listOf(
            SearchHit("doc-b", HitField.Body, 0, 2, pad(30)),
            SearchHit("doc-a", HitField.Body, 0, 2, pad(30)),
            SearchHit("doc-a", HitField.Body, 4, 6, pad(30)),
        )
        val result = SearchHitRanker.rank("甲乙", hits)
        val ranked = rankedHits(result)
        assertEquals(listOf("doc-a", "doc-b"), ranked.map { it.docId })
    }

    @Test
    fun `跨字段题名命中权重大于正文命中排在前`() {
        // 红点：字段权重未参与打分，题名命中被正文同数命中压过，本断言红。
        val hits = listOf(
            SearchHit("body-doc", HitField.Body, 0, 2, pad(30)),
            SearchHit("title-doc", HitField.Title, 0, 2, pad(30)),
        )
        val result = SearchHitRanker.rank("甲乙", hits)
        val ranked = rankedHits(result)
        assertEquals("title-doc", ranked.first().docId)
        assertEquals(HitField.Title, ranked.first().primaryField)
    }

    @Test
    fun `命中密度高的文档排在前`() {
        // 红点：密度因子被删 / 系数为 0，等长等位置两文档同分后按 id 排，本断言红。
        val hits = listOf(
            SearchHit("low", HitField.Body, 0, 2, pad(30), density = 0f),
            SearchHit("high", HitField.Body, 0, 2, pad(30), density = 0.2f),
        )
        val result = SearchHitRanker.rank("甲乙", hits)
        val ranked = rankedHits(result)
        assertEquals("high", ranked.first().docId)
        assertTrue(ranked.first().score > ranked.last().score)
    }

    @Test
    fun `词位前置命中文档起始位置靠前加分排前`() {
        // 红点：前置加权被删，同字段同长度两文档只看命中次数，位置差异不再影响排序，本断言红。
        val hits = listOf(
            SearchHit("late", HitField.Body, 20, 22, pad(30)),
            SearchHit("early", HitField.Body, 0, 2, pad(30)),
        )
        val result = SearchHitRanker.rank("甲乙", hits)
        val ranked = rankedHits(result)
        assertEquals("early", ranked.first().docId)
        assertTrue(ranked.first().score > ranked.last().score)
    }

    @Test
    fun `短文优先短字段文档排在长文之前`() {
        // 红点：短文加分被删，长文与短文同位置同密度时不再偏向短文，本断言红。
        val hits = listOf(
            SearchHit("long", HitField.Body, 0, 2, pad(400)),
            SearchHit("short", HitField.Body, 0, 2, pad(20)),
        )
        val result = SearchHitRanker.rank("甲乙", hits)
        val ranked = rankedHits(result)
        assertEquals("short", ranked.first().docId)
    }

    @Test
    fun `同分按文档 id 字典序稳定排序`() {
        // 红点：同分分支改按输入顺序 / 逆序，id 顺序断言红；非稳定排序两次调用结果也会晃。
        val hits = listOf(
            SearchHit("doc-b", HitField.Body, 0, 2, pad(30)),
            SearchHit("doc-a", HitField.Body, 0, 2, pad(30)),
        )
        val result = SearchHitRanker.rank("甲乙", hits)
        val ranked = rankedHits(result)
        assertEquals(listOf("doc-a", "doc-b"), ranked.map { it.docId })
    }

    @Test
    fun `重叠命中区间合并为一段高亮`() {
        // 红点：重叠区间未合并，会切出两段高亮，高亮段数量与文本断言红。
        val text = "甲乙甲乙丙丙"
        val hits = listOf(
            SearchHit("doc-1", HitField.Body, 0, 2, text),
            SearchHit("doc-1", HitField.Body, 1, 3, text),
        )
        val result = SearchHitRanker.rank("甲乙", hits)
        val ranked = rankedHits(result)
        assertEquals(1, ranked.size)
        val bundle = (result as SearchRankResult.Ranked).highlight.single()
        val segments = bundle.highlights.single().segments
        val highlightSegments = segments.filter { it.highlight }
        assertEquals(1, highlightSegments.size)
        assertEquals(text.substring(0, 3), highlightSegments.single().text)
    }

    @Test
    fun `相邻命中首尾相接不拆词并入同一区间`() {
        // 红点：相邻区间被拆成两段高亮，跨命中的词从中间切开，段数量断言红。
        val text = "甲乙丙丁戊己"
        val hits = listOf(
            SearchHit("doc-1", HitField.Body, 0, 2, text),
            SearchHit("doc-1", HitField.Body, 2, 4, text),
        )
        val result = SearchHitRanker.rank("甲乙", hits)
        val bundle = (result as SearchRankResult.Ranked).highlight.single()
        val segments = bundle.highlights.single().segments
        val highlightSegments = segments.filter { it.highlight }
        assertEquals(1, highlightSegments.size)
        assertEquals(text.substring(0, 4), highlightSegments.single().text)
    }

    @Test
    fun `偏移越界返回 InsufficientData 并拒绝该命中`() {
        // 红点：越界下标被静默截断 / 兜底进打分，本断言拿到 Ranked 而非 InsufficientData 即红。
        val hits = listOf(
            SearchHit("doc-1", HitField.Body, 0, 99, pad(10)),
        )
        val result = SearchHitRanker.rank("甲乙", hits)
        assertTrue(result is SearchRankResult.InsufficientData)
        val insufficient = result as SearchRankResult.InsufficientData
        assertTrue(insufficient.reason.contains("doc-1"))
        assertTrue(insufficient.reason.contains("偏移越界") || insufficient.reason.contains("超出原文长度"))
    }

    @Test
    fun `空查询返回 Empty 不进入打分`() {
        // 红点：空白查询被当成有效词打分出 Ranked，本断言红。
        val hits = listOf(SearchHit("doc-1", HitField.Body, 0, 2, pad(10)))
        val result = SearchHitRanker.rank("   ", hits)
        assertTrue(result is SearchRankResult.Empty)
        assertEquals("   ", (result as SearchRankResult.Empty).query)
    }

    @Test
    fun `无命中返回 Empty`() {
        // 红点：空命中列表被压成 Ranked 空表，上层空态分支收不到 Empty，本断言红。
        val result = SearchHitRanker.rank("甲乙", emptyList())
        assertTrue(result is SearchRankResult.Empty)
        assertEquals("甲乙", (result as SearchRankResult.Empty).query)
    }

    @Test
    fun `超上限截断为 PartiallyRanked 并报出丢弃条数`() {
        // 红点：超上限静默截断不报 dropped，或保留条数不等于上限，本断言红。
        val hits = (1..5).map {
            SearchHit("doc-$it", HitField.Body, 0, 2, pad(30))
        }
        val result = SearchHitRanker.rank("甲乙", hits, maxResults = 2)
        assertTrue(result is SearchRankResult.PartiallyRanked)
        val partial = result as SearchRankResult.PartiallyRanked
        assertEquals(2, partial.hits.size)
        assertEquals(3, partial.dropped)
        assertTrue(partial.reason.contains("3"))
        assertEquals(2, partial.highlight.size)
    }

    @Test
    fun `权重和为 0 返回 InsufficientData`() {
        // 红点：全 0 权重被静默按默认权重打分，本断言拿到 Ranked 即红。
        val hits = listOf(SearchHit("doc-1", HitField.Body, 0, 2, pad(10)))
        val zeroWeights = WeightProfile(title = 0f, body = 0f, annotation = 0f, chapterTitle = 0f)
        val result = SearchHitRanker.rank("甲乙", hits, weights = zeroWeights)
        assertTrue(result is SearchRankResult.InsufficientData)
        assertTrue((result as SearchRankResult.InsufficientData).reason.contains("权重"))
    }

    @Test
    fun `重复调用两次结果一致确定性`() {
        // 红点：排序依赖输入顺序 / 哈希遍历序，两次调用顺序或分数不一致，本断言红。
        val hits = listOf(
            SearchHit("doc-c", HitField.Body, 0, 2, pad(30), density = 0.1f),
            SearchHit("doc-a", HitField.Title, 0, 2, pad(30)),
            SearchHit("doc-b", HitField.Body, 4, 6, pad(30)),
        )
        val first = SearchHitRanker.rank("甲乙", hits)
        val second = SearchHitRanker.rank("甲乙", hits)
        val firstRanked = rankedHits(first)
        val secondRanked = rankedHits(second)
        assertEquals(firstRanked.map { it.docId }, secondRanked.map { it.docId })
        assertEquals(firstRanked.map { it.score }, secondRanked.map { it.score })
    }

    @Test
    fun `重复命中同区间去重不堆叠计数与高亮`() {
        // 红点：重复命中未去重，高亮区间被叠出两段或分数翻倍，段数量 / 排序断言红。
        val text = pad(30)
        val hits = listOf(
            SearchHit("doc-1", HitField.Body, 0, 2, text),
            SearchHit("doc-1", HitField.Body, 0, 2, text),
        )
        val result = SearchHitRanker.rank("甲乙", hits)
        val ranked = rankedHits(result)
        assertEquals(1, ranked.size)
        val bundle = (result as SearchRankResult.Ranked).highlight.single()
        val highlightSegments = bundle.highlights.single().segments.filter { it.highlight }
        assertEquals(1, highlightSegments.size)
    }

    @Test
    fun `负密度返回 InsufficientData`() {
        // 红点：负密度被静默按 0 兜底进打分，本断言拿到 Ranked 即红。
        val hits = listOf(
            SearchHit("doc-1", HitField.Body, 0, 2, pad(10), density = -0.1f),
        )
        val result = SearchHitRanker.rank("甲乙", hits)
        assertTrue(result is SearchRankResult.InsufficientData)
        assertTrue((result as SearchRankResult.InsufficientData).reason.contains("密度"))
    }
}
