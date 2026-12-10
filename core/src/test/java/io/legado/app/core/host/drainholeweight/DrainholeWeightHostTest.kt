package io.legado.app.core.host.drainholeweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序测试（drainholeweight）。
 * 覆盖两套方案、TopK、贡献分解、归一边界、非法入参、幂等与空态。
 */
class DrainholeWeightHostTest {

    private fun items(): List<DrainholeWeightItem> = listOf(
        DrainholeWeightItem("a", 30.0, 6.0),
        DrainholeWeightItem("b", 20.0, 10.0),
        DrainholeWeightItem("c", 10.0, 2.0)
    )

    @Test
    fun `均衡方案总分降序排列`() {
        val rows = DrainholeWeightHost.rank(items(), WeightScheme.BALANCED)
        // 均衡各半：a=0.5·1+0.5·0.6=0.8，b=0.5·0.667+0.5·1=0.833，b 居首（DrainholeWeightHost:37-41）
        assertEquals("b", rows[0].id)
        assertTrue(rows[0].score >= rows[1].score)
        assertTrue(rows[1].score >= rows[2].score)
    }

    @Test
    fun `容积优先方案抬高容积大的盆品`() {
        val rows = DrainholeWeightHost.rank(items(), WeightScheme.VOLUME_FIRST)
        assertEquals("a", rows[0].id)
    }

    @Test
    fun `TopK 返回指定条数`() {
        val top = DrainholeWeightHost.topK(items(), WeightScheme.BALANCED, 2)
        assertEquals(2, top.size)
    }

    @Test
    fun `K 小于等于零返回空表`() {
        assertTrue(DrainholeWeightHost.topK(items(), WeightScheme.BALANCED, 0).isEmpty())
        assertTrue(DrainholeWeightHost.topK(items(), WeightScheme.BALANCED, -3).isEmpty())
    }

    @Test
    fun `K 大于批次长度返回全表`() {
        val top = DrainholeWeightHost.topK(items(), WeightScheme.BALANCED, 50)
        assertEquals(3, top.size)
    }

    @Test
    fun `空批次排序为空表不抛异常`() {
        assertTrue(DrainholeWeightHost.rank(emptyList(), WeightScheme.BALANCED).isEmpty())
    }

    @Test
    fun `同分按 id 升序兜底名次稳定`() {
        val tied = listOf(
            DrainholeWeightItem("b", 10.0, 10.0),
            DrainholeWeightItem("a", 10.0, 10.0)
        )
        val rows = DrainholeWeightHost.rank(tied, WeightScheme.BALANCED)
        assertEquals("a", rows[0].id)
    }

    @Test
    fun `有效行两段贡献占比合计为一`() {
        val rows = DrainholeWeightHost.rank(items(), WeightScheme.BALANCED)
        rows.forEach { row ->
            assertTrue(DrainholeWeightStatsKeeper.decompositionBalanced(row))
        }
    }

    @Test
    fun `全零输入评分与占比均为零且禁除零`() {
        val row = DrainholeWeightHost.scoreOf(
            DrainholeWeightItem("z", 0.0, 0.0), 0.0, 0.0, WeightScheme.BALANCED
        )
        assertEquals(0.0, row.score, 1e-12)
        assertEquals(0.0, row.volShare, 1e-12)
        assertEquals(0.0, row.ventShare, 1e-12)
    }

    @Test
    fun `非有限容积按零贡献处理`() {
        val row = DrainholeWeightHost.scoreOf(
            DrainholeWeightItem("x", Double.NaN, 5.0), 10.0, 5.0, WeightScheme.BALANCED
        )
        assertEquals(0.0, row.normVolume, 1e-12)
    }

    @Test
    fun `负透气面积按零贡献处理`() {
        val row = DrainholeWeightHost.scoreOf(
            DrainholeWeightItem("x", 5.0, -4.0), 10.0, 5.0, WeightScheme.BALANCED
        )
        assertEquals(0.0, row.normVent, 1e-12)
    }

    @Test
    fun `归一化值不超过一`() {
        val rows = DrainholeWeightHost.rank(items(), WeightScheme.VOLUME_FIRST)
        rows.forEach { row ->
            assertTrue(row.normVolume <= 1.0 + 1e-12)
            assertTrue(row.normVent <= 1.0 + 1e-12)
        }
    }

    // 分段边界：scoreBand 判定式为 `score >= 0.7` 归 TOP、`score >= 0.4` 归 MIDDLE（Host:105-109），包容性。
    // 手算 BALANCED 两段各半：maxV=maxA=1.0，容积 1.0/面积 0.4 → normV=1.0、normA=0.4，
    // 总分 = 0.5×1.0 + 0.5×0.4 = 0.7，恰好压 TOP 下界，归 TOP。
    @Test
    fun `总分恰好零点七归高分段`() {
        val row = DrainholeWeightHost.scoreOf(
            DrainholeWeightItem("t", 1.0, 0.4), 1.0, 1.0, WeightScheme.BALANCED
        )
        assertEquals(0.7, row.score, 1e-12)
        assertEquals(ScoreBand.TOP, DrainholeWeightHost.scoreBand(row))
    }

    // 手算：容积 0.6/面积 0.2 → normV=0.6、normA=0.2，
    // 总分 = 0.5×0.6 + 0.5×0.2 = 0.4，恰好压 MIDDLE 下界，归 MIDDLE。
    @Test
    fun `总分恰好零点四归中分段`() {
        val row = DrainholeWeightHost.scoreOf(
            DrainholeWeightItem("m", 0.6, 0.2), 1.0, 1.0, WeightScheme.BALANCED
        )
        assertEquals(0.4, row.score, 1e-12)
        assertEquals(ScoreBand.MIDDLE, DrainholeWeightHost.scoreBand(row))
    }

    // 手算：容积 1.0/面积 0.38 → 0.5×1.0 + 0.5×0.38 = 0.69，紧邻 0.7 下界之下；
    // 不命中 TOP，`>=0.4` 归 MIDDLE。
    @Test
    fun `总分紧邻零点七下归中分段`() {
        val row = DrainholeWeightHost.scoreOf(
            DrainholeWeightItem("u", 1.0, 0.38), 1.0, 1.0, WeightScheme.BALANCED
        )
        assertEquals(0.69, row.score, 1e-12)
        assertEquals(ScoreBand.MIDDLE, DrainholeWeightHost.scoreBand(row))
    }

    // 手算：容积 0.2/面积 0.58 → 0.5×0.2 + 0.5×0.58 = 0.39，紧邻 0.4 下界之下；
    // 两条档线都不命中，归 LOW。
    @Test
    fun `总分紧邻零点四下归低分段`() {
        val row = DrainholeWeightHost.scoreOf(
            DrainholeWeightItem("l", 0.2, 0.58), 1.0, 1.0, WeightScheme.BALANCED
        )
        assertEquals(0.39, row.score, 1e-12)
        assertEquals(ScoreBand.LOW, DrainholeWeightHost.scoreBand(row))
    }

    // 手算：归一判定 `batchMax > 0` 时 value/batchMax；容积恰等于批内最大值 10/10，归一为 1.0。
    @Test
    fun `归一等于批内最大值时归一为一`() {
        val row = DrainholeWeightHost.scoreOf(
            DrainholeWeightItem("m", 10.0, 5.0), 10.0, 5.0, WeightScheme.BALANCED
        )
        assertEquals(1.0, row.normVolume, 1e-12)
    }

    @Test
    fun `汇总头名与最高分一致`() {
        val rows = DrainholeWeightHost.rank(items(), WeightScheme.BALANCED)
        val stats = DrainholeWeightStatsKeeper.summarize(rows)
        assertEquals(rows[0].id, stats.top1Id)
        assertEquals(rows[0].score, stats.maxScore, 1e-12)
        assertEquals(3, stats.total)
    }

    @Test
    fun `空批次汇总头名为空串各项归零`() {
        val stats = DrainholeWeightStatsKeeper.summarize(emptyList())
        assertEquals(0, stats.total)
        assertEquals("", stats.top1Id)
        assertEquals(0.0, stats.maxScore, 1e-12)
    }

    @Test
    fun `两套方案对照结果均在`() {
        val cmp = DrainholeWeightStatsKeeper.compareSchemes(items())
        assertEquals(2, cmp.size)
        assertTrue(cmp.containsKey(WeightScheme.BALANCED))
        assertTrue(cmp.containsKey(WeightScheme.VOLUME_FIRST))
    }

    @Test
    fun `同批两次排序名次一致即幂等`() {
        val first = DrainholeWeightHost.rank(items(), WeightScheme.VOLUME_FIRST)
        val second = DrainholeWeightHost.rank(items(), WeightScheme.VOLUME_FIRST)
        assertEquals(first.map { it.id }, second.map { it.id })
    }

    @Test
    fun `权重方案系数固定为均衡对半`() {
        assertEquals(0.5, WeightScheme.BALANCED.volumeWeight, 1e-12)
        assertEquals(0.5, WeightScheme.BALANCED.ventWeight, 1e-12)
    }

    @Test
    fun `容积优先方案系数为七三`() {
        assertEquals(0.7, WeightScheme.VOLUME_FIRST.volumeWeight, 1e-12)
        assertEquals(0.3, WeightScheme.VOLUME_FIRST.ventWeight, 1e-12)
    }
}
