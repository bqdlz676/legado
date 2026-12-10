package io.legado.app.core.host.dianweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * dianweight 单测：覆盖双权重打分、TopK 边界、贡献分解、非法入参、幂等、同分兜底与方案切换。
 * 排序契约要求任何输入都出确定榜单，因此同分的名称兜底顺序也纳入断言。
 */
class DianweightHostTest {

    private val host = DianweightHost()

    @Test
    fun `均衡方案得分落在 0 到 1 区间`() {
        val record = host.rank(listOf(PaperFiber("麻纸", 0.8, 0.6)), WeightScheme.BALANCED).first()
        assertTrue(record.score in 0.0..1.0)
    }

    @Test
    fun `吸墨率相同时纤维密度高者排前`() {
        val papers = listOf(
            PaperFiber("松纸", 0.3, 0.5),
            PaperFiber("紧纸", 0.9, 0.5)
        )
        val ranked = host.rank(papers, WeightScheme.BALANCED)
        assertEquals("紧纸", ranked.first().name)
    }

    @Test
    fun `吸墨优先方案下高吸墨率纸样排名上升`() {
        val papers = listOf(
            PaperFiber("骨重", 0.9, 0.2),
            PaperFiber("吃墨", 0.2, 0.9)
        )
        val ranked = host.rank(papers, WeightScheme.ABSORPTION_FIRST)
        assertEquals("吃墨", ranked.first().name)
    }

    @Test
    fun `TopK 取 2 返回两条记录`() {
        val papers = listOf(
            PaperFiber("甲", 0.9, 0.9),
            PaperFiber("乙", 0.7, 0.7),
            PaperFiber("丙", 0.5, 0.5)
        )
        assertEquals(2, host.topK(papers, WeightScheme.BALANCED, 2).size)
    }

    @Test
    fun `TopK 超过合法总数返回全部`() {
        val papers = listOf(PaperFiber("甲", 0.6, 0.6), PaperFiber("乙", 0.4, 0.4))
        assertEquals(2, host.topK(papers, WeightScheme.BALANCED, 9).size)
    }

    @Test
    fun `TopK 为 0 返回空榜`() {
        val papers = listOf(PaperFiber("甲", 0.6, 0.6))
        assertTrue(host.topK(papers, WeightScheme.BALANCED, 0).isEmpty())
    }

    @Test
    fun `两项贡献之和等于总分`() {
        val record = host.rank(listOf(PaperFiber("棉纸", 0.7, 0.4)), WeightScheme.BALANCED).first()
        assertEquals(record.score, record.densityPart + record.absorbPart, 1e-9)
    }

    @Test
    fun `两项贡献份额之和为 1`() {
        val record = host.rank(listOf(PaperFiber("蝉纸", 0.8, 0.3)), WeightScheme.BALANCED).first()
        assertEquals(1.0, record.densityShare + record.absorbShare, 1e-9)
    }

    @Test
    fun `名称为空的纸样不进榜单`() {
        val ranked = host.rank(listOf(PaperFiber("  ", 0.8, 0.8)), WeightScheme.BALANCED)
        assertTrue(ranked.isEmpty())
    }

    @Test
    fun `纤维密度为 NaN 不进榜单`() {
        val ranked = host.rank(listOf(PaperFiber("坏", Double.NaN, 0.5)), WeightScheme.BALANCED)
        assertTrue(ranked.isEmpty())
    }

    @Test
    fun `纤维密度大于 1 不进榜单`() {
        val ranked = host.rank(listOf(PaperFiber("越界", 1.5, 0.5)), WeightScheme.BALANCED)
        assertTrue(ranked.isEmpty())
    }

    @Test
    fun `密度吸墨闭端零与一合法进榜`() {
        // 归一化区间 [0,1] 闭端：密度 1.0、吸墨 0.0 恰在上下界，均不越界，进榜单。
        val ranked = host.rank(listOf(PaperFiber("闭端", 1.0, 0.0)), WeightScheme.BALANCED)
        assertEquals(1, ranked.size)
    }

    @Test
    fun `紧邻密度上界外第一值不进榜单`() {
        // 1.0001 > 1.0，越出 [0,1] 闭区间，判密度越界。
        val ranked = host.rank(listOf(PaperFiber("密越界", 1.0001, 0.5)), WeightScheme.BALANCED)
        assertTrue(ranked.isEmpty())
    }

    @Test
    fun `紧邻吸墨下界外第一值不进榜单`() {
        // -0.0001 < 0.0，越出 [0,1] 闭区间，判吸墨越界。
        val ranked = host.rank(listOf(PaperFiber("墨越界", 0.5, -0.0001)), WeightScheme.BALANCED)
        assertTrue(ranked.isEmpty())
    }

    @Test
    fun `吸墨率小于 0 不进榜单`() {
        val ranked = host.rank(listOf(PaperFiber("负值", 0.5, -0.3)), WeightScheme.BALANCED)
        assertTrue(ranked.isEmpty())
    }

    @Test
    fun `非法纸样不计入合法计数`() {
        val papers = listOf(
            PaperFiber("好纸", 0.7, 0.7),
            PaperFiber("坏纸", 1.2, 0.5)
        )
        val stats = WeightStats.from(host.rank(papers, WeightScheme.BALANCED), papers.size, WeightScheme.BALANCED)
        assertEquals(1, stats.valid)
        assertEquals(1, stats.invalid)
    }

    @Test
    fun `同一批纸样重复排名顺序一致即幂等`() {
        val papers = listOf(PaperFiber("甲", 0.6, 0.6), PaperFiber("乙", 0.8, 0.3))
        val first = host.rank(papers, WeightScheme.BALANCED).map { it.name }
        val second = host.rank(papers, WeightScheme.BALANCED).map { it.name }
        assertEquals(first, second)
    }

    @Test
    fun `同分按名称升序兜底保证顺序确定`() {
        val papers = listOf(
            PaperFiber("乙", 0.8, 0.2),
            PaperFiber("甲", 0.2, 0.8)
        )
        val ranked = host.rank(papers, WeightScheme.BALANCED)
        // 同分兜底按名称 Unicode 升序：乙 U+4E59 < 甲 U+7532，故乙在前（DianweightHost:31）
        assertEquals("乙", ranked.first().name)
    }

    @Test
    fun `同一纸样切换两套权重得分随之变化`() {
        val paper = PaperFiber("偏骨", 0.9, 0.1)
        val balanced = host.rank(listOf(paper), WeightScheme.BALANCED).first().score
        val absorbed = host.rank(listOf(paper), WeightScheme.ABSORPTION_FIRST).first().score
        assertTrue(balanced != absorbed)
    }

    @Test
    fun `空列表汇总得到确定空快照`() {
        val stats = WeightStats.from(emptyList(), 0, WeightScheme.BALANCED)
        assertEquals(0, stats.valid)
        assertEquals(0.0, stats.topScore, 1e-9)
    }

    @Test
    fun `快照记录所用方案标识`() {
        val papers = listOf(PaperFiber("甲", 0.7, 0.7))
        val stats = WeightStats.from(host.rank(papers, WeightScheme.ABSORPTION_FIRST), 1, WeightScheme.ABSORPTION_FIRST)
        assertEquals(WeightScheme.ABSORPTION_FIRST.label, stats.schemeLabel)
    }
}
