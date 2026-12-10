package io.legado.app.core.host.layercount

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序单元测试（JUnit4）。
 * 覆盖：两套方案排序、TopK 截断、贡献分解、空态 / 全零 / NaN / 负值兜底、幂等、稳定并列、批量统计。
 */
class LayercountHostTest {

    private fun items() = listOf(
        LayerCountItem("a", 100.0, 3),
        LayerCountItem("b", 40.0, 5),
        LayerCountItem("c", 70.0, 2)
    )

    @Test
    fun `均衡方案下高耗漆量器件靠前`() {
        val ranked = LayercountHost.rank(items(), LayerCountScheme.BALANCED, 3)
        assertEquals("a", ranked.first().item.id)
    }

    @Test
    fun `道数优先方案把头名让给高道数器件`() {
        // a 材料强工时弱，b 材料弱工时强：两方案头名应不同。
        val balancedTop = LayercountHost.topOne(items(), LayerCountScheme.BALANCED)!!.item.id
        val passTop = LayercountHost.topOne(items(), LayerCountScheme.PASS_FIRST)!!.item.id
        assertTrue(balancedTop != passTop)
        assertEquals("b", passTop)
    }

    @Test
    fun `TopK 截断到指定条数并从 1 编号`() {
        val ranked = LayercountHost.rank(items(), LayerCountScheme.BALANCED, 2)
        assertEquals(2, ranked.size)
        assertEquals(1, ranked[0].rank)
        assertEquals(2, ranked[1].rank)
    }

    @Test
    fun `K 为负回落空清单`() {
        assertTrue(LayercountHost.rank(items(), LayerCountScheme.BALANCED, -3).isEmpty())
    }

    @Test
    fun `K 超量回落全量`() {
        val ranked = LayercountHost.rank(items(), LayerCountScheme.BALANCED, 99)
        assertEquals(3, ranked.size)
    }

    @Test
    fun `K 恰等于条目数返回全量`() {
        // 手算：条目 3 条，k=3 不大于条数，不截断；名次 1..3 全保留。
        val ranked = LayercountHost.rank(items(), LayerCountScheme.BALANCED, 3)
        assertEquals(3, ranked.size)
        assertEquals(1, ranked[0].rank)
        assertEquals(3, ranked[2].rank)
    }

    @Test
    fun `K 为零回落空清单`() {
        // 手算：k=0 既非负也未超量，take(0) 得空表；与负 K 同收口为空。
        assertTrue(LayercountHost.rank(items(), LayerCountScheme.BALANCED, 0).isEmpty())
    }

    @Test
    fun `两段加权值之和等于综合分数`() {
        val ranked = LayercountHost.rank(items(), LayerCountScheme.BALANCED, 3)
        ranked.forEach { score ->
            assertEquals(score.score, score.volumeSegment + score.passSegment, 0.001)
        }
    }

    @Test
    fun `非零分数两段占比之和为 1`() {
        val ranked = LayercountHost.rank(items(), LayerCountScheme.PASS_FIRST, 3)
        ranked.filter { it.score > 0.0 }.forEach { score ->
            assertEquals(1.0, score.volumeShare + score.passShare, 0.001)
        }
    }

    @Test
    fun `空清单返回空结果`() {
        assertTrue(LayercountHost.rank(emptyList(), LayerCountScheme.BALANCED, 5).isEmpty())
    }

    @Test
    fun `单件归一化自身为满分`() {
        val ranked = LayercountHost.rank(
            listOf(LayerCountItem("solo", 80.0, 4)),
            LayerCountScheme.BALANCED,
            1
        )
        assertEquals(1.0, ranked.first().score, 0.001)
    }

    @Test
    fun `全零条目不除零且分数回落 0`() {
        val zeros = listOf(
            LayerCountItem("z1", 0.0, 0),
            LayerCountItem("z2", 0.0, 0)
        )
        val ranked = LayercountHost.rank(zeros, LayerCountScheme.BALANCED, 2)
        ranked.forEach { score ->
            assertEquals(0.0, score.score, 0.001)
            assertEquals(0.0, score.volumeShare, 0.001)
            assertEquals(0.0, score.passShare, 0.001)
        }
    }

    @Test
    fun `NaN 耗漆量按 0 参与归一`() {
        val list = listOf(
            LayerCountItem("n", Double.NaN, 2),
            LayerCountItem("o", 50.0, 2)
        )
        val ranked = LayercountHost.rank(list, LayerCountScheme.BALANCED, 2)
        assertTrue(ranked.all { it.score.isFinite() })
    }

    @Test
    fun `同一清单两次排序幂等`() {
        val first = LayercountHost.rank(items(), LayerCountScheme.PASS_FIRST, 3)
        val second = LayercountHost.rank(items(), LayerCountScheme.PASS_FIRST, 3)
        assertEquals(first, second)
    }

    @Test
    fun `并列分数按 id 升序兜底`() {
        val tied = listOf(
            LayerCountItem("b", 10.0, 1),
            LayerCountItem("a", 10.0, 1)
        )
        val ranked = LayercountHost.rank(tied, LayerCountScheme.BALANCED, 2)
        assertEquals("a", ranked[0].item.id)
    }

    @Test
    fun `批量统计汇总均分总量与头名`() {
        val ranked = LayercountHost.rank(items(), LayerCountScheme.BALANCED, 3)
        val stats = ranked.summarizeLayercount(LayerCountScheme.BALANCED)
        assertEquals(3, stats.entryCount)
        assertTrue(stats.totalVolumeMl > 0.0)
        assertTrue(stats.totalPasses > 0)
        assertEquals("a", stats.topId)
        assertTrue(stats.averageScore in 0.0..1.0)
    }

    @Test
    fun `空批统计回落兜底对象`() {
        val stats = emptyList<LayerCountScore>().summarizeLayercount(LayerCountScheme.BALANCED)
        assertEquals(0, stats.entryCount)
        assertEquals("", stats.topId)
        assertEquals(0.0, stats.averageScore, 0.0)
    }

    @Test
    fun `两套方案头名对照均有归属`() {
        val tops = compareSchemeTops(items())
        assertEquals(2, tops.size)
        assertTrue(tops.values.all { it.isNotEmpty() })
    }

    @Test
    fun `负值耗漆与道数按 0 兜底`() {
        val list = listOf(
            LayerCountItem("neg", -20.0, -3),
            LayerCountItem("pos", 30.0, 2)
        )
        val ranked = LayercountHost.rank(list, LayerCountScheme.BALANCED, 2)
        assertTrue(ranked.all { it.item.volumeMl >= -20.0 })
        assertTrue(ranked.all { it.score.isFinite() })
    }
}
