package io.legado.app.help.artifact

import io.legado.app.help.artifact.ArtifactSimilarity.RecommendedItem
import io.legado.app.help.artifact.ArtifactSimilarity.SimilarityEntry
import io.legado.app.help.artifact.ArtifactSimilarity.SimilarityResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 名物相近推荐纯 JVM 验收（只用 org.junit + JDK）。覆盖四路主路径、合并排序、同分字典序、
 * 自身 / 黑名单排除、弱信号放宽、分路可解释，以及名物空、上限 0、池空、权重负、黑名单越界、
 * 条目残缺、四路皆零、确定性等边界。断言均可失败，无 `@Ignore`、无恒真断言。
 * 分工：只验打分校准与排序；W135 建树、W145 时序、推荐卡 UI 不在本件范围。
 */
class ArtifactSimilarityTest {

    /** 便捷构造候选条目：路径 / 别名 / 共现章序缺省为空，减少样板。 */
    private fun entry(
        id: String,
        name: String,
        aliases: List<String> = emptyList(),
        paths: List<List<String>> = emptyList(),
        chapters: Set<Int> = emptySet(),
    ): ArtifactSimilarity.SimilarityEntry = ArtifactSimilarity.SimilarityEntry(id, name, aliases, paths, chapters)

    @Test
    fun `同属类路径重合度高者taxonomy分满分且排首位`() {
        val target = entry("t", "爵", paths = listOf(listOf("器用", "酒器")), chapters = setOf(1, 2, 3, 4, 5))
        val candidates = listOf(
            entry("c1", "角", paths = listOf(listOf("器用", "酒器")), chapters = setOf(1, 2, 3, 4, 5)),
            entry("c2", "璧", paths = listOf(listOf("礼制", "礼器")), chapters = emptySet()),
        )

        val result = ArtifactSimilarity.recommend(target, candidates)

        assertInstanceOf(ArtifactSimilarity.SimilarityResult.Recommended::class.java, result)
        val recommended = result as ArtifactSimilarity.SimilarityResult.Recommended
        assertEquals("角", recommended.items.first().name)
        assertEquals(1.0, recommended.items.first().scores.taxonomy, 1e-9)
        assertTrue(recommended.items.first().reasons.any { it.startsWith("同属类") })
    }

    @Test
    fun `同章共现次数多者共现分高并拉开排序`() {
        val target = entry("t", "湘云")
        val candidates = listOf(
            entry("c1", "翠缕", chapters = setOf(1, 2, 3, 4, 5)),
            entry("c2", "平儿", chapters = setOf(1)),
        )

        val result = ArtifactSimilarity.recommend(target, candidates)

        assertInstanceOf(ArtifactSimilarity.SimilarityResult.WeakRecommended::class.java, result)
        val weak = result as ArtifactSimilarity.SimilarityResult.WeakRecommended
        assertEquals("翠缕", weak.items.first().name)
        assertEquals(1.0, weak.items.first().scores.coOccurrence, 1e-9)
        assertEquals(0.2, weak.items[1].scores.coOccurrence, 1e-9)
    }

    @Test
    fun `命名相似按共享字命中命名路得分`() {
        val target = entry("t", "青龙剑")
        val candidates = listOf(
            entry("c1", "青锋剑"),
            entry("c2", "玄铁刀"),
        )

        val result = ArtifactSimilarity.recommend(target, candidates)

        assertInstanceOf(ArtifactSimilarity.SimilarityResult.WeakRecommended::class.java, result)
        val weak = result as ArtifactSimilarity.SimilarityResult.WeakRecommended
        // 零信号候选总分 0，按主源口径不进弱推荐清单；清单只保留有正分的青锋剑。
        assertEquals(listOf("青锋剑"), weak.items.map { it.name })
        assertTrue(weak.items.first().scores.naming > 0.0)
        assertTrue(weak.items.first().reasons.any { it.contains("共享字") })
    }

    @Test
    fun `别名重叠命中别名路并回读重叠异称`() {
        val target = entry("t", "爵", aliases = listOf("金爵", "商爵"))
        val candidates = listOf(
            entry("c1", "角", aliases = listOf("金爵")),
            entry("c2", "璧", aliases = listOf("礼璧")),
        )

        val result = ArtifactSimilarity.recommend(target, candidates)

        assertInstanceOf(ArtifactSimilarity.SimilarityResult.WeakRecommended::class.java, result)
        val weak = result as ArtifactSimilarity.SimilarityResult.WeakRecommended
        // 别名无重叠的璧总分 0，按主源口径不进弱推荐清单；清单只保留角。
        assertEquals(listOf("角"), weak.items.map { it.name })
        assertTrue(weak.items.first().scores.alias > 0.0)
        assertTrue(weak.items.first().reasons.any { it.contains("金爵") })
    }

    @Test
    fun `四路合并后总分最高者居首且分路分数齐备`() {
        val target = entry("t", "爵", aliases = listOf("金爵"),
            paths = listOf(listOf("器用", "酒器")), chapters = setOf(1, 2, 3, 4, 5))
        val candidates = listOf(
            entry("c1", "角", aliases = listOf("金爵"),
                paths = listOf(listOf("器用", "酒器")), chapters = setOf(1, 2, 3, 4, 5)),
            entry("c2", "璧", aliases = listOf("礼璧"), paths = listOf(listOf("礼制")), chapters = setOf(1)),
        )

        val result = ArtifactSimilarity.recommend(target, candidates)

        assertInstanceOf(ArtifactSimilarity.SimilarityResult.Recommended::class.java, result)
        val recommended = result as ArtifactSimilarity.SimilarityResult.Recommended
        // 璧未达强推荐阈值，不进 Recommended 清单；强清单只保留角。
        assertEquals(listOf("角"), recommended.items.map { it.name })
        val first = recommended.items.first().scores
        assertTrue(first.taxonomy > 0.0 && first.coOccurrence > 0.0 && first.alias > 0.0)
    }

    @Test
    fun `总分同分按名称字典序升序定序保证确定性`() {
        val target = entry("t", "主人", paths = listOf(listOf("器用")), chapters = setOf(1))
        val candidates = listOf(
            entry("c2", "子椒", paths = listOf(listOf("器用")), chapters = setOf(1)),
            entry("c1", "子兰", paths = listOf(listOf("器用")), chapters = setOf(1)),
        )

        val result = ArtifactSimilarity.recommend(target, candidates)

        val items = itemsOf(result)
        assertTrue(items.isNotEmpty())
        assertEquals(listOf("子兰", "子椒"), items.map { it.name })
        assertEquals(items[0].scores.total, items[1].scores.total, 1e-9)
    }

    @Test
    fun `目标自身从候选中排除不进推荐清单`() {
        val target = entry("t", "宝玉")
        val candidates = listOf(
            target,
            entry("dup", "宝玉"),
            entry("c2", "黛玉", chapters = setOf(1, 2, 3, 4, 5)),
        )

        val result = ArtifactSimilarity.recommend(target, candidates)

        val items = itemsOf(result)
        assertTrue(items.isNotEmpty())
        assertFalse(items.any { it.entryId == "t" })
        assertFalse(items.any { it.name == "宝玉" })
        assertEquals("黛玉", items.first().name)
    }

    @Test
    fun `黑名单条目被过滤不出现在推荐清单`() {
        val target = entry("t", "宝玉")
        val candidates = listOf(
            entry("c1", "黛玉", chapters = setOf(1, 2, 3, 4, 5)),
            entry("c2", "宝钗", chapters = setOf(1, 2, 3, 4, 5)),
        )

        val result = ArtifactSimilarity.recommend(target, candidates, blacklist = setOf("c2"))

        val items = itemsOf(result)
        assertEquals(listOf("黛玉"), items.map { it.name })
        assertFalse(items.any { it.entryId == "c2" })
    }

    @Test
    fun `弱信号未达强阈值时放宽进WeakRecommended不返空`() {
        val target = entry("t", "蘅芜")
        val candidates = listOf(entry("c1", "蘅香"))

        val result = ArtifactSimilarity.recommend(target, candidates)

        assertInstanceOf(ArtifactSimilarity.SimilarityResult.WeakRecommended::class.java, result)
        val weak = result as ArtifactSimilarity.SimilarityResult.WeakRecommended
        assertEquals(1, weak.items.size)
        assertTrue(weak.reason.isNotEmpty())
        assertTrue(weak.items.first().scores.total < ArtifactSimilarity.STRONG_THRESHOLD)
    }

    @Test
    fun `每条推荐携带分路分数与可解释理由`() {
        val target = entry(
            "t", "爵",
            aliases = listOf("金爵"), paths = listOf(listOf("器用", "酒器")),
            chapters = setOf(1, 2, 3, 4, 5))
        val candidates = listOf(
            entry("c1", "角", aliases = listOf("金爵"),
                paths = listOf(listOf("器用", "酒器")), chapters = setOf(1, 2, 3, 4, 5)),
        )

        val result = ArtifactSimilarity.recommend(target, candidates)

        assertInstanceOf(ArtifactSimilarity.SimilarityResult.Recommended::class.java, result)
        val item = (result as ArtifactSimilarity.SimilarityResult.Recommended).items.first()
        assertTrue(item.scores.taxonomy >= 0.0 && item.scores.taxonomy <= 1.0)
        assertTrue(item.scores.coOccurrence >= 0.0 && item.scores.coOccurrence <= 1.0)
        assertTrue(item.scores.naming >= 0.0 && item.scores.naming <= 1.0)
        assertTrue(item.scores.alias >= 0.0 && item.scores.alias <= 1.0)
        assertTrue(item.reasons.isNotEmpty())
        assertTrue(item.reasons.all { it.isNotBlank() })
    }

    @Test
    fun `查询名物为空显式拒绝落InsufficientData`() {
        val target = entry("t", "   ")
        val candidates = listOf(entry("c1", "黛玉"))

        val result = ArtifactSimilarity.recommend(target, candidates)

        assertInstanceOf(ArtifactSimilarity.SimilarityResult.InsufficientData::class.java, result)
        assertTrue((result as ArtifactSimilarity.SimilarityResult.InsufficientData).reason.contains("名物为空"))
    }

    @Test
    fun `推荐上限为0显式拒绝落InsufficientData`() {
        val target = entry("t", "宝玉")
        val candidates = listOf(entry("c1", "黛玉"))

        val result = ArtifactSimilarity.recommend(target, candidates, limit = 0)

        assertInstanceOf(ArtifactSimilarity.SimilarityResult.InsufficientData::class.java, result)
        assertTrue((result as ArtifactSimilarity.SimilarityResult.InsufficientData).reason.contains("推荐上限越界"))
    }

    @Test
    fun `候选池为空显式拒绝落InsufficientData`() {
        val target = entry("t", "宝玉")

        val result = ArtifactSimilarity.recommend(target, emptyList())

        assertInstanceOf(ArtifactSimilarity.SimilarityResult.InsufficientData::class.java, result)
        assertTrue((result as ArtifactSimilarity.SimilarityResult.InsufficientData).reason.contains("候选池为空"))
    }

    @Test
    fun `任一路权重为负显式拒绝落InsufficientData`() {
        val target = entry("t", "宝玉")
        val candidates = listOf(entry("c1", "黛玉"))
        val badWeights = ArtifactSimilarity.SimilarityWeights(
            taxonomy = -0.1, coOccurrence = 0.3, naming = 0.2, alias = 0.15,
        )

        val result = ArtifactSimilarity.recommend(target, candidates, weights = badWeights)

        assertInstanceOf(ArtifactSimilarity.SimilarityResult.InsufficientData::class.java, result)
        assertTrue((result as ArtifactSimilarity.SimilarityResult.InsufficientData).reason.contains("权重为负"))
    }

    @Test
    fun `黑名单含空白标识按越界显式拒绝`() {
        val target = entry("t", "宝玉")
        val candidates = listOf(entry("c1", "黛玉"))

        val result = ArtifactSimilarity.recommend(target, candidates, blacklist = setOf("  "))

        assertInstanceOf(ArtifactSimilarity.SimilarityResult.InsufficientData::class.java, result)
        assertTrue((result as ArtifactSimilarity.SimilarityResult.InsufficientData).reason.contains("黑名单越界"))
    }

    @Test
    fun `候选条目id或正名空白显式拒绝`() {
        val target = entry("t", "宝玉")
        val candidates = listOf(entry("c1", "  "))

        val result = ArtifactSimilarity.recommend(target, candidates)

        assertInstanceOf(ArtifactSimilarity.SimilarityResult.InsufficientData::class.java, result)
        assertTrue((result as ArtifactSimilarity.SimilarityResult.InsufficientData).reason.contains("条目残缺"))
    }

    @Test
    fun `四路信号皆零落NoCandidate不冒充弱推荐`() {
        val target = entry("t", "琥珀")
        val candidates = listOf(entry("c1", "琉璃"))

        val result = ArtifactSimilarity.recommend(target, candidates)

        assertInstanceOf(ArtifactSimilarity.SimilarityResult.NoCandidate::class.java, result)
        val none = result as ArtifactSimilarity.SimilarityResult.NoCandidate
        assertEquals("琥珀", none.name)
        assertTrue(none.reason.isNotEmpty())
    }

    @Test
    fun `同输入两次调用结果逐字一致确定性排序`() {
        val target = entry("t", "爵", aliases = listOf("金爵"),
            paths = listOf(listOf("器用", "酒器")), chapters = setOf(1, 3, 5))
        val candidates = listOf(
            entry("c2", "璧", paths = listOf(listOf("礼制")), chapters = setOf(2)),
            entry("c1", "角", aliases = listOf("金爵"), paths = listOf(listOf("器用", "酒器")), chapters = setOf(1, 3, 5)),
            entry("c3", "璋", aliases = listOf("牙璋"), paths = listOf(listOf("礼制", "礼器")), chapters = setOf(4)),
        )

        val first = ArtifactSimilarity.recommend(target, candidates)
        val second = ArtifactSimilarity.recommend(target, candidates)

        val firstItems = itemsOf(first)
        val secondItems = itemsOf(second)
        assertEquals(firstItems.map { it.name }, secondItems.map { it.name })
        assertEquals(
            firstItems.map { it.scores.total },
            secondItems.map { it.scores.total },
        )
    }

    /** 从四态结论中取推荐条目清单；非推荐态返回空清单供确定性比对。 */
    private fun itemsOf(result: ArtifactSimilarity.SimilarityResult): List<ArtifactSimilarity.RecommendedItem> =
        when (result) {
            is ArtifactSimilarity.SimilarityResult.Recommended -> result.items
            is ArtifactSimilarity.SimilarityResult.WeakRecommended -> result.items
            is ArtifactSimilarity.SimilarityResult.NoCandidate -> emptyList()
            is ArtifactSimilarity.SimilarityResult.InsufficientData -> emptyList()
        }
}
