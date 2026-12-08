package io.legado.app.core.host.patinawearweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

// 双权重排序测试：覆盖正常排序、TopK 截断、贡献分解、两套方案切换、
// 空批次/NaN/零 K 非法入参、并列稳定与幂等。

class WeightHostTest {

    private val host = WeightHost()

    private fun sampleItems() = listOf(
        WeightItem("A", 100.0, 1.0),
        WeightItem("B", 200.0, 2.0),
        WeightItem("C", 300.0, 3.0)
    )

    @Test
    fun `正常批次排序通过`() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 3)
        assertEquals(WeightCode.OK, result.code)
        assertNotNull(result.all)
    }

    @Test
    fun `全量排序条数等于入参条数`() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 3)
        assertEquals(3, result.all.size)
    }

    @Test
    fun `TopK 条数不超过请求 K`() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 2)
        assertEquals(2, result.topK.size)
    }

    @Test
    fun `均衡方案大面积大深度件居首`() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 1)
        assertEquals("C", result.topK.first().id)
    }

    @Test
    fun `面积优先方案偏向大面积件`() {
        val items = listOf(
            WeightItem("X", 300.0, 1.0),
            WeightItem("Y", 100.0, 3.0)
        )
        val result = host.rank(items, WeightScheme.AREA_FIRST, 2)
        assertEquals("X", result.all.first().id)
    }

    @Test
    fun `两条贡献占比之和为一`() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 3)
        val entry = result.all.first()
        assertEquals(1.0, entry.contribution.areaShare + entry.contribution.depthShare, 1e-9)
    }

    @Test
    fun `得分由面积刻深两项合成`() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 3)
        val entry = result.all.first()
        assertEquals(
            entry.contribution.areaScore + entry.contribution.depthScore,
            entry.score,
            1e-9
        )
    }

    @Test
    fun `空批次归空批次错误码且列表非空`() {
        val result = host.rank(emptyList(), WeightScheme.BALANCED, 3)
        assertEquals(WeightCode.ERR_EMPTY_BATCH, result.code)
        assertNotNull(result.topK)
        assertNotNull(result.all)
        assertTrue(result.all.isEmpty())
    }

    @Test
    fun `含 NaN 条目归非有限错误码`() {
        val items = listOf(WeightItem("Z", Double.NaN, 1.0))
        val result = host.rank(items, WeightScheme.BALANCED, 1)
        assertEquals(WeightCode.ERR_ITEM_NON_FINITE, result.code)
    }

    @Test
    fun `K 为零归非法 K 错误码`() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 0)
        assertEquals(WeightCode.ERR_K_NON_POSITIVE, result.code)
    }

    @Test
    fun `K 超过批次大小收敛到批次大小`() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 99)
        assertEquals(3, result.topK.size)
    }

    @Test
    fun `并列时按编号升序稳定排列`() {
        val items = listOf(
            WeightItem("B", 100.0, 1.0),
            WeightItem("A", 100.0, 1.0)
        )
        val result = host.rank(items, WeightScheme.BALANCED, 2)
        assertEquals("A", result.all[0].id)
        assertEquals("B", result.all[1].id)
    }

    @Test
    fun `同一批次重复排序名次一致幂等`() {
        val first = host.rank(sampleItems(), WeightScheme.BALANCED, 3)
        val second = host.rank(sampleItems(), WeightScheme.BALANCED, 3)
        assertEquals(first.all.map { it.id }, second.all.map { it.id })
    }

    @Test
    fun `全同值批次归一不除零得分一致`() {
        val items = listOf(
            WeightItem("A", 100.0, 2.0),
            WeightItem("B", 100.0, 2.0)
        )
        val result = host.rank(items, WeightScheme.BALANCED, 2)
        assertEquals(result.all[0].score, result.all[1].score, 1e-9)
    }

    @Test
    fun `双方案对照返回两套结果`() {
        val map = host.compareSchemes(sampleItems(), 2)
        assertEquals(2, map.size)
        assertNotNull(map[WeightScheme.BALANCED])
        assertNotNull(map[WeightScheme.AREA_FIRST])
    }

    @Test
    fun `坏批次取首名回落零条目不抛异常`() {
        val entry = host.topOne(emptyList(), WeightScheme.BALANCED)
        assertEquals("", entry.id)
        assertEquals(0, entry.rank)
    }

    @Test
    fun `两套方案权重和均为一`() {
        assertEquals(1.0, WeightScheme.BALANCED.areaWeight + WeightScheme.BALANCED.depthWeight, 1e-9)
        assertEquals(1.0, WeightScheme.AREA_FIRST.areaWeight + WeightScheme.AREA_FIRST.depthWeight, 1e-9)
    }

    @Test
    fun `summary and top ids`() {
        val summary = host.summarize(sampleItems(), WeightScheme.BALANCED, 3)
        assertEquals(3, summary.total)
        assertEquals(3, summary.accepted)
        assertEquals(0, summary.rejected)
        assertEquals("C", summary.topId)
        assertEquals(200.0, summary.averageArea, 1e-9)
        assertEquals(2.0, summary.averageDepth, 1e-9)

        assertEquals(listOf("C", "B", "A"), host.rankedIds(sampleItems(), WeightScheme.BALANCED))
        assertEquals(listOf("C", "B"), host.topIds(sampleItems(), WeightScheme.BALANCED, 2))
        assertEquals(listOf("均衡", "面积优先"), host.schemeNames())
    }

    @Test
    fun `queries worst above dominant ties`() {
        val worst = host.worstItem(sampleItems(), WeightScheme.BALANCED)
        assertEquals("A", worst.id)
        assertEquals(3, host.countAbove(sampleItems(), WeightScheme.BALANCED, -1.0))
        assertEquals("持平", host.dominantOf("C", sampleItems(), WeightScheme.BALANCED))
        assertEquals(0, host.tieCount(sampleItems(), WeightScheme.BALANCED))

        assertEquals(WeightScheme.AREA_FIRST, host.schemeByLabel("面积优先"))
        assertEquals(WeightScheme.BALANCED, host.schemeByLabel("未知方案"))
        assertTrue(host.describe(host.rank(sampleItems(), WeightScheme.BALANCED, 1)).contains("C"))
    }
}
