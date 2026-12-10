package io.legado.app.core.host.cleanweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 双权重排序宿主单测：覆盖排序、TopK、贡献分解、方案切换、边界与非法入参。 */
class CleanWeightHostTest {

    private val host = CleanWeightHost

    private fun sampleItems() = listOf(
        CleanItem("A", cleanliness = 0.9, stripCost = 2.0),
        CleanItem("B", cleanliness = 0.6, stripCost = 1.0),
        CleanItem("C", cleanliness = 0.8, stripCost = 3.0)
    )

    @Test
    fun `均衡方案首位为低成本样本`() {
        val ranking = host.evaluate(sampleItems(), WeightSchemeCatalog.BALANCE, 3)
        assertEquals(WEIGHT_OK, ranking.code)
        assertEquals("B", ranking.rows.first().id)
    }

    @Test
    fun `TopK 条数符合截取`() {
        val ranking = host.evaluate(sampleItems(), WeightSchemeCatalog.BALANCE, 2)
        assertEquals(2, ranking.topK.size)
    }

    @Test
    fun `逐条两段占比之和归一`() {
        val ranking = host.evaluate(sampleItems(), WeightSchemeCatalog.BALANCE, 3)
        for (row in ranking.rows) {
            assertEquals(1.0, row.cleanShare + row.costShare, 1e-9)
        }
    }

    @Test
    fun `均衡方案名落结果`() {
        val ranking = host.evaluate(sampleItems(), "均衡", 3)
        assertEquals("均衡", ranking.schemeName)
    }

    @Test
    fun `省篾优先方案可切换不抛异常`() {
        val ranking = host.evaluate(sampleItems(), "省篾优先", 3)
        assertEquals("省篾优先", ranking.schemeName)
        assertEquals(3, ranking.rows.size)
    }

    @Test
    fun `耗篾全体相同不归零除`() {
        val items = listOf(CleanItem("X", 0.7, 2.0), CleanItem("Y", 0.5, 2.0))
        val ranking = host.evaluate(items, WeightSchemeCatalog.BALANCE, 2)
        assertEquals(WEIGHT_OK, ranking.code)
        assertTrue(ranking.rows.all { it.costShare in 0.0..1.0 })
    }

    @Test
    fun `空清单返回 301 空表`() {
        val ranking = host.evaluate(emptyList(), WeightSchemeCatalog.BALANCE, 3)
        assertEquals(WEIGHT_ERR_EMPTY, ranking.code)
        assertTrue(ranking.rows.isEmpty())
        assertTrue(ranking.topK.isEmpty())
    }

    @Test
    fun `单样本名次为 1`() {
        val ranking = host.evaluate(listOf(CleanItem("S", 0.8, 1.5)), WeightSchemeCatalog.BALANCE, 1)
        assertEquals(1, ranking.rows.first().rank)
    }

    @Test
    fun `NaN 清杂率打 302 不抛异常`() {
        val items = listOf(CleanItem("N", Double.NaN, 1.0))
        val ranking = host.evaluate(items, WeightSchemeCatalog.BALANCE, 1)
        assertEquals(WEIGHT_ERR_BAD_VALUE, ranking.code)
        assertEquals(1, ranking.rows.size)
    }

    @Test
    fun `负耗篾打 302 不抛异常`() {
        val items = listOf(CleanItem("N", 0.7, -2.0))
        val ranking = host.evaluate(items, WeightSchemeCatalog.BALANCE, 1)
        assertEquals(WEIGHT_ERR_BAD_VALUE, ranking.code)
    }

    @Test
    fun `重复评分幂等一致`() {
        val a = host.evaluate(sampleItems(), WeightSchemeCatalog.BALANCE, 3)
        val b = host.evaluate(sampleItems(), WeightSchemeCatalog.BALANCE, 3)
        assertEquals(a.rows.map { it.id }, b.rows.map { it.id })
    }

    @Test
    fun `平手按 id 字典序排`() {
        val items = listOf(CleanItem("b", 0.7, 2.0), CleanItem("a", 0.7, 2.0))
        val ranking = host.evaluate(items, WeightSchemeCatalog.BALANCE, 2)
        assertEquals("a", ranking.rows.first().id)
    }

    @Test
    fun `汇总分值跨度非负`() {
        val ranking = host.evaluate(sampleItems(), WeightSchemeCatalog.BALANCE, 3)
        val stats = CleanWeightStats.summarize(ranking)
        assertTrue(stats.scoreSpread >= 0.0)
    }

    @Test
    fun `两段实得分均非负`() {
        val ranking = host.evaluate(sampleItems(), WeightSchemeCatalog.BALANCE, 3)
        assertTrue(ranking.rows.all { it.cleanPart >= 0.0 && it.costPart >= 0.0 })
    }

    @Test
    fun `TopK 平均得分可算`() {
        val ranking = host.evaluate(sampleItems(), WeightSchemeCatalog.BALANCE, 2)
        assertTrue(CleanWeightStats.topKMeanScore(ranking) > 0.0)
    }

    @Test
    fun `issuesOf 标注非有限与负耗篾合法样本不入表`() {
        val items = listOf(
            CleanItem("N", Double.NaN, 1.0),
            CleanItem("M", 0.7, -2.0),
            CleanItem("OK", 0.8, 1.0)
        )
        val issues = host.issuesOf(items)
        assertEquals(2, issues.size)
        assertEquals(listOf("N", "M"), issues.map { it.id })
        assertTrue(host.issuesOf(sampleItems()).isEmpty())
    }

    @Test
    fun `detailOf 拆出归一原值与两段实得分`() {
        val detail = host.detailOf(sampleItems(), WeightSchemeCatalog.BALANCE).first { it.id == "A" }
        assertEquals(0.9, detail.cleanNorm, 1e-9)
        assertEquals(0.5, detail.costNorm, 1e-9)
        assertEquals(0.45, detail.cleanPart, 1e-9)
        assertEquals(0.25, detail.costPart, 1e-9)
    }

    @Test
    fun `driftBetween 两套方案前列名单与差集`() {
        val drift = host.driftBetween(sampleItems(), 2)
        assertEquals(listOf("B", "A"), drift.firstTop)
        assertEquals(listOf("B", "A"), drift.secondTop)
        assertTrue(drift.onlyInFirst.isEmpty())
        assertTrue(drift.onlyInSecond.isEmpty())
    }

    @Test
    fun `weightSum 两套方案权重和均为一`() {
        assertEquals(1.0, host.weightSum(WeightSchemeCatalog.BALANCE), 1e-9)
        assertEquals(1.0, host.weightSum(WeightSchemeCatalog.STRIP_FIRST), 1e-9)
    }

    @Test
    fun `rankOf 查到名次查不到回负一`() {
        val ranking = host.evaluate(sampleItems(), WeightSchemeCatalog.BALANCE, 3)
        assertEquals(1, host.rankOf(ranking, "B"))
        assertEquals(-1, host.rankOf(ranking, "Z"))
    }

    @Test
    fun `scoreOf 查到分值查不到回零`() {
        val ranking = host.evaluate(sampleItems(), WeightSchemeCatalog.BALANCE, 3)
        assertEquals(0.80, host.scoreOf(ranking, "B"), 1e-9)
        assertEquals(0.0, host.scoreOf(ranking, "Z"), 1e-9)
    }

    @Test
    fun `isBalancedScheme 均衡为真省篾优先为假`() {
        assertTrue(host.isBalancedScheme(WeightSchemeCatalog.BALANCE))
        assertTrue(!host.isBalancedScheme(WeightSchemeCatalog.STRIP_FIRST))
    }

    @Test
    fun `itemCount 样本数空表为零`() {
        assertEquals(3, host.itemCount(sampleItems()))
        assertEquals(0, host.itemCount(emptyList()))
    }

    @Test
    fun `badItemCount 与问题表同口径`() {
        assertEquals(1, host.badItemCount(listOf(CleanItem("N", Double.NaN, 1.0))))
        assertEquals(0, host.badItemCount(sampleItems()))
    }

    @Test
    fun `schemeCount 与 schemeNames 固定两套`() {
        assertEquals(2, host.schemeCount())
        assertEquals(listOf("均衡", "省篾优先"), host.schemeNames())
    }

    @Test
    fun `topKIds 与前列顺序一致`() {
        val ranking = host.evaluate(sampleItems(), WeightSchemeCatalog.BALANCE, 2)
        assertEquals(listOf("B", "A"), CleanWeightStats.topKIds(ranking))
    }

    @Test
    fun `topKScoreShare 零到一之间空清单回零`() {
        val ranking = host.evaluate(sampleItems(), WeightSchemeCatalog.BALANCE, 2)
        val share = CleanWeightStats.topKScoreShare(ranking)
        assertTrue(share > 0.0 && share <= 1.0)
        val empty = host.evaluate(emptyList(), WeightSchemeCatalog.BALANCE, 3)
        assertEquals(0.0, CleanWeightStats.topKScoreShare(empty), 1e-9)
    }

    @Test
    fun `countOfBand 优二差一`() {
        val ranking = host.evaluate(sampleItems(), WeightSchemeCatalog.BALANCE, 3)
        assertEquals(2, CleanWeightStats.countOfBand(ranking, ScoreBand.EXCELLENT))
        assertEquals(1, CleanWeightStats.countOfBand(ranking, ScoreBand.POOR))
    }

    @Test
    fun `excellentRate 优档占比 poorCount 差档条数`() {
        val ranking = host.evaluate(sampleItems(), WeightSchemeCatalog.BALANCE, 3)
        assertEquals(2.0 / 3.0, CleanWeightStats.excellentRate(ranking), 1e-9)
        assertEquals(1, CleanWeightStats.poorCount(ranking))
    }
}
