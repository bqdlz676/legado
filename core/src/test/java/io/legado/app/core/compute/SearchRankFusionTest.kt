package io.legado.app.core.compute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SearchRankFusion] 多源检索排序融合单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：两路 / 三路 RRF 融合、跨路共现累加、路权重生效、同分按
 * 最短路径再按 id 字典序、单路退化、空路跳过归一、单路截断、贡献路与名次可解释、k 值
 * 拉平名次差、路列表空拒绝、负权重拒绝、路内重复 id 拒绝、空白 id 拒绝、k ≤ 0 拒绝、
 * 总序上限截断、确定性；每条用例标注「改坏哪条规则会让它红」。
 */
class SearchRankFusionTest {

    /** 造一条路内命中：默认路径长度 0，只在定序用例里另传 pathLength。 */
    private fun hit(id: String, pathLength: Int = 0) = SourceHit(id, pathLength)

    /** 取 Fused 分支总序；非 Fused 态直接红，避免空断言。 */
    private fun fusedRanking(result: FusionResult): List<FusedEntry> {
        assertTrue(result is FusionResult.Fused)
        return (result as FusionResult.Fused).ranking
    }

    /** 取 PartiallyFused 分支；非该态直接红。 */
    private fun partially(result: FusionResult): FusionResult.PartiallyFused {
        assertTrue(result is FusionResult.PartiallyFused)
        return result as FusionResult.PartiallyFused
    }

    /** 取 SingleSource 分支；非该态直接红。 */
    private fun single(result: FusionResult): FusionResult.SingleSource {
        assertTrue(result is FusionResult.SingleSource)
        return result as FusionResult.SingleSource
    }

    /** 取 InsufficientData 分支；非该态直接红。 */
    private fun insufficient(result: FusionResult): FusionResult.InsufficientData {
        assertTrue(result is FusionResult.InsufficientData)
        return result as FusionResult.InsufficientData
    }

    @Test
    fun `两路融合正文命中排在批注同位次之前`() {
        // 红点：路权重未参与 RRF，两路同分后被输入顺序 / id 字典序带偏，本断言红。
        val sources = listOf(
            SourceRanking(FusionChannel.Body, 1.2f, listOf(hit("doc-a"))),
            SourceRanking(FusionChannel.Annotation, 1.0f, listOf(hit("doc-b"))),
        )
        val ranking = fusedRanking(SearchRankFusion.fuse(sources))
        assertEquals(listOf("doc-a", "doc-b"), ranking.map { it.id })
    }

    @Test
    fun `三路融合按权重名次排出总序`() {
        // 红点：第三路未并入累加，或权重相对差被抹平，总序与各路名次不一致即红。
        val sources = listOf(
            SourceRanking(FusionChannel.Body, 1.2f, listOf(hit("doc-a"))),
            SourceRanking(FusionChannel.Annotation, 1.0f, listOf(hit("doc-b"))),
            SourceRanking(FusionChannel.Artifact, 0.9f, listOf(hit("doc-c"))),
        )
        val ranking = fusedRanking(SearchRankFusion.fuse(sources))
        assertEquals(listOf("doc-a", "doc-b", "doc-c"), ranking.map { it.id })
    }

    @Test
    fun `同一命中多路出现分数累加压过单路次名`() {
        // 红点：跨路命中不累计（只取最高一路），x 与 y 比单路名次，y 为正文次名可能反超，本断言红。
        val sources = listOf(
            SourceRanking(FusionChannel.Body, 1.2f, listOf(hit("x"), hit("y"))),
            SourceRanking(FusionChannel.Annotation, 1.0f, listOf(hit("x"))),
        )
        val ranking = fusedRanking(SearchRankFusion.fuse(sources))
        assertEquals(listOf("x", "y"), ranking.map { it.id })
        val x = ranking.first { it.id == "x" }
        assertEquals(2, x.contributions.size)
        assertTrue(x.score > ranking.first { it.id == "y" }.score)
    }

    @Test
    fun `高权重路专属命中排在低权重路同位次之前`() {
        // 红点：各路权重被拉平成 1，同位次两路同分后按 id 字典序定序，本断言顺序红。
        val sources = listOf(
            SourceRanking(FusionChannel.Bookmark, 0.8f, listOf(hit("low"))),
            SourceRanking(FusionChannel.Body, 1.2f, listOf(hit("high"))),
        )
        val ranking = fusedRanking(SearchRankFusion.fuse(sources))
        assertEquals("high", ranking.first().id)
        assertTrue(ranking.first().score > ranking.last().score)
        assertEquals(FusionChannel.Body, ranking.first().contributions.single().channel)
    }

    @Test
    fun `同分先按最短路径长度升序定序`() {
        // 红点：同分分支漏掉路径长度维度，直接按 id 字典序，path 长的 id-a 会被排前，本断言红。
        val sources = listOf(
            SourceRanking(FusionChannel.Body, 1.0f, listOf(hit("id-a", pathLength = 2))),
            SourceRanking(FusionChannel.Annotation, 1.0f, listOf(hit("id-b", pathLength = 1))),
        )
        val ranking = fusedRanking(SearchRankFusion.fuse(sources))
        assertEquals(listOf("id-b", "id-a"), ranking.map { it.id })
    }

    @Test
    fun `同分同路径长度再按 id 字典序定序`() {
        // 红点：同分同路径分支改按输入顺序定序，先传入的 id-d 会留在前，本断言红。
        val sources = listOf(
            SourceRanking(FusionChannel.Body, 1.0f, listOf(hit("id-d", pathLength = 1))),
            SourceRanking(FusionChannel.Annotation, 1.0f, listOf(hit("id-c", pathLength = 1))),
        )
        val ranking = fusedRanking(SearchRankFusion.fuse(sources))
        assertEquals(listOf("id-c", "id-d"), ranking.map { it.id })
    }

    @Test
    fun `仅一条有效路退化为 SingleSource 保留原路序`() {
        // 红点：单路被压成 Fused 空表 / PartiallyFused，或原路序被打乱，本断言红。
        val sources = listOf(
            SourceRanking(FusionChannel.Body, 1.2f, listOf(hit("a"), hit("b"), hit("c"))),
            SourceRanking(FusionChannel.Annotation, 1.0f, emptyList()),
        )
        val single = single(SearchRankFusion.fuse(sources))
        assertEquals(listOf("a", "b", "c"), single.ranking.map { it.id })
        assertTrue(single.reason.contains("Body"))
    }

    @Test
    fun `空路跳过按剩余路归一不塌缩`() {
        // 红点：空路计入归一分母导致有效路分数被压向 0，或空路被当成有效路参与定序，本断言红。
        val sources = listOf(
            SourceRanking(FusionChannel.Body, 1.2f, listOf(hit("a"))),
            SourceRanking(FusionChannel.Annotation, 1.0f, listOf(hit("b"))),
            SourceRanking(FusionChannel.Artifact, 0.9f, emptyList()),
        )
        val partial = partially(SearchRankFusion.fuse(sources))
        assertEquals(listOf("a", "b"), partial.ranking.map { it.id })
        assertEquals(1, partial.skipped.size)
        assertEquals(FusionChannel.Artifact, partial.skipped.single().channel)
        assertTrue(partial.ranking.all { it.score > 0.0 })
    }

    @Test
    fun `单路超上限截断并报出丢弃条数`() {
        // 红点：超上限静默截断不报 dropped，或保留条数不等于上限，本断言红。
        val bodyHits = (1..60).map { hit("body-$it") }
        val sources = listOf(
            SourceRanking(FusionChannel.Body, 1.2f, bodyHits),
            SourceRanking(FusionChannel.Annotation, 1.0f, listOf(hit("note-1"))),
        )
        val partial = partially(SearchRankFusion.fuse(sources, maxPerSource = 50))
        val bodySkip = partial.skipped.first { it.channel == FusionChannel.Body }
        assertEquals(50, bodySkip.kept)
        assertEquals(10, bodySkip.dropped)
        assertTrue(bodySkip.reason.contains("10"))
    }

    @Test
    fun `每条结果记录贡献路与各路名次可解释`() {
        // 红点：贡献明细被删 / 名次记成 0 起 / 路别对不上，列表层无法回源说明「谁推上来的」，本断言红。
        val sources = listOf(
            SourceRanking(FusionChannel.Body, 1.2f, listOf(hit("x"), hit("y"))),
            SourceRanking(FusionChannel.Annotation, 1.0f, listOf(hit("x"))),
        )
        val ranking = fusedRanking(SearchRankFusion.fuse(sources))
        val x = ranking.first { it.id == "x" }
        val bodyContrib = x.contributions.first { it.channel == FusionChannel.Body }
        val noteContrib = x.contributions.first { it.channel == FusionChannel.Annotation }
        assertEquals(1, bodyContrib.rank)
        assertEquals(1, noteContrib.rank)
        assertTrue(bodyContrib.score > 0.0)
        assertTrue(noteContrib.score > 0.0)
        assertEquals(0, x.bestPathLength)
    }

    @Test
    fun `k 越大首名次名差距被抹平`() {
        // 红点：k 未进分母（名次项退化为固定权重），两组差值相等，本断言红。
        fun rankGap(k: Int): Double {
            val sources = listOf(
                SourceRanking(FusionChannel.Body, 1.0f, listOf(hit("p"), hit("q"))),
            )
            val ranking = single(SearchRankFusion.fuse(sources, k = k)).ranking
            return ranking[0].score - ranking[1].score
        }
        assertTrue(rankGap(1) > rankGap(60))
    }

    @Test
    fun `路列表为空返回 InsufficientData`() {
        // 红点：空路表被压成 SingleSource 空表 / Fused 空表，上层空态分支收不到数据不足信号，本断言红。
        val result = SearchRankFusion.fuse(emptyList())
        val bad = insufficient(result)
        assertTrue(bad.reason.contains("路列表为空"))
    }

    @Test
    fun `负权重返回 InsufficientData`() {
        // 红点：负权重被静默按 0 兜底进打分，本断言拿到 Fused / PartiallyFused 即红。
        val sources = listOf(
            SourceRanking(FusionChannel.Body, -0.5f, listOf(hit("a"))),
        )
        val bad = insufficient(SearchRankFusion.fuse(sources))
        assertTrue(bad.reason.contains("权重为负"))
    }

    @Test
    fun `路内重复 id 返回 InsufficientData`() {
        // 红点：重复 id 被静默去重保留首条，本断言拿到有效态即红。
        val sources = listOf(
            SourceRanking(FusionChannel.Body, 1.0f, listOf(hit("a"), hit("a"))),
        )
        val bad = insufficient(SearchRankFusion.fuse(sources))
        assertTrue(bad.reason.contains("重复"))
        assertTrue(bad.reason.contains("a"))
    }

    @Test
    fun `空白命中 id 返回 InsufficientData`() {
        // 红点：空白 id 被静默跳过，剩余命中出有效总序，本断言红。
        val sources = listOf(
            SourceRanking(FusionChannel.Body, 1.0f, listOf(hit("   "))),
        )
        val bad = insufficient(SearchRankFusion.fuse(sources))
        assertTrue(bad.reason.contains("空白"))
    }

    @Test
    fun `k 小于等于 0 返回 InsufficientData`() {
        // 红点：k ≤ 0 被静默按默认 k 兜底，本断言拿到有效态即红。
        val sources = listOf(
            SourceRanking(FusionChannel.Body, 1.0f, listOf(hit("a"))),
        )
        val bad = insufficient(SearchRankFusion.fuse(sources, k = 0))
        assertTrue(bad.reason.contains("k=0"))
        val badNeg = insufficient(SearchRankFusion.fuse(sources, k = -5))
        assertTrue(badNeg.reason.contains("k=-5"))
    }

    @Test
    fun `融合总序超上限截断并报丢弃条数`() {
        // 红点：总序截断静默丢弃不报 dropped，或保留条数不等于上限，本断言红。
        val sources = listOf(
            SourceRanking(FusionChannel.Body, 1.2f, (1..15).map { hit("b-$it") }),
            SourceRanking(FusionChannel.Annotation, 1.0f, (1..15).map { hit("a-$it") }),
        )
        val partial = partially(SearchRankFusion.fuse(sources, maxResults = 10))
        assertEquals(10, partial.ranking.size)
        assertEquals(20, partial.dropped)
        assertTrue(partial.reason.contains("20"))
    }

    @Test
    fun `两次调用结果顺序与分数完全一致确定性`() {
        // 红点：排序依赖哈希遍历序 / 输入顺序，两次调用名次或分数不一致，本断言红。
        val sources = listOf(
            SourceRanking(FusionChannel.Body, 1.2f, listOf(hit("c", 2), hit("a", 1))),
            SourceRanking(FusionChannel.Annotation, 1.0f, listOf(hit("b", 1))),
            SourceRanking(FusionChannel.Artifact, 0.9f, listOf(hit("c", 3))),
        )
        val first = fusedRanking(SearchRankFusion.fuse(sources))
        val second = fusedRanking(SearchRankFusion.fuse(sources))
        assertEquals(first.map { it.id }, second.map { it.id })
        assertEquals(first.map { it.score }, second.map { it.score })
        assertEquals(first.map { it.bestPathLength }, second.map { it.bestPathLength })
    }
}
