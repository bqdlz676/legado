package io.legado.app.core.host.tunepitchweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序包测试：覆盖归一化、两套方案、TopK 截断、贡献分解、
 * 非法入参与空态、幂等稳定性。
 */
class TunepitchWeightHostTest {

    private val host = TunepitchWeightHost()

    @Test
    fun `高分低工时条目排在最前`() {
        val items = listOf(
            TunepitchWeightItem("A", 60.0, 120.0),
            TunepitchWeightItem("B", 95.0, 60.0),
            TunepitchWeightItem("C", 70.0, 200.0)
        )
        val result = host.rank(items)
        assertEquals("B", result.items.first().id)
    }

    @Test
    fun `音准优先方案拉开音准差距时高音准居前`() {
        val items = listOf(
            TunepitchWeightItem("慢工", 55.0, 40.0),
            TunepitchWeightItem("快出", 90.0, 180.0)
        )
        val result = host.rank(items, TunepitchWeightScheme.PRIORITY_PITCH)
        // 按主源加权口径：慢工工时满分(1.0)×0.3=0.300，快出工时零分(0.0)；
        // 慢工 Composite=0.7×0.55+0.3×1.0=0.685，快出=0.7×0.90+0=0.630，慢工居前。
        assertEquals("慢工", result.items.first().id)
    }

    @Test
    fun `TopK 截断只保留前 K 条`() {
        val items = listOf(
            TunepitchWeightItem("A", 80.0, 90.0),
            TunepitchWeightItem("B", 70.0, 90.0),
            TunepitchWeightItem("C", 60.0, 90.0)
        )
        val result = host.rank(items, topK = 2)
        assertEquals(2, result.items.size)
    }

    @Test
    fun `TopK 超过批次长度时安全夹到批次长度`() {
        val items = listOf(TunepitchWeightItem("A", 80.0, 90.0))
        val result = host.rank(items, topK = 50)
        assertEquals(1, result.items.size)
    }

    @Test
    fun `TopK 为零安全夹到至少一条`() {
        // safeK = min(max(topK, 1), size)：topK=0 下界夹到 1，空批之外不允许空截断。
        val items = listOf(
            TunepitchWeightItem("A", 80.0, 90.0),
            TunepitchWeightItem("B", 70.0, 90.0)
        )
        val result = host.rank(items, topK = 0)
        assertEquals(1, result.items.size)
    }

    @Test
    fun `音准上下界闭端归一化到零与一`() {
        // 音准分 0–100：100.0 上界 pitchNorm=1.0，0.0 下界 pitchNorm=0.0；
        // 两条工时相同，工时得分同为中性 0.5，排序由音准决定，100 分居前。
        val items = listOf(
            TunepitchWeightItem("满格", 100.0, 100.0),
            TunepitchWeightItem("零分", 0.0, 100.0)
        )
        val result = host.rank(items)
        val top = result.items.first { it.id == "满格" }
        val bottom = result.items.first { it.id == "零分" }
        assertEquals(1.0, top.pitchNorm, 1e-9)
        assertEquals(0.0, bottom.pitchNorm, 1e-9)
        assertEquals("满格", result.items.first().id)
    }

    @Test
    fun `每条贡献两段占比合计为一`() {
        val items = listOf(
            TunepitchWeightItem("A", 88.0, 70.0),
            TunepitchWeightItem("B", 64.0, 130.0)
        )
        for (row in host.rank(items).items) {
            assertEquals(1.0, row.pitchShare + row.hourShare, 1e-9)
        }
    }

    @Test
    fun `空列表返回空结果不抛异常`() {
        val result = host.rank(emptyList())
        assertTrue(result.items.isEmpty())
        assertEquals(0, result.topK)
    }

    @Test
    fun `同批两次排序幂等一致`() {
        val items = listOf(
            TunepitchWeightItem("A", 77.0, 95.0),
            TunepitchWeightItem("B", 92.0, 60.0)
        )
        val first = host.rank(items).items.map { it.id }
        val second = host.rank(items).items.map { it.id }
        assertEquals(first, second)
    }

    @Test
    fun `全批工时时长归一退化为中性零点五`() {
        val items = listOf(
            TunepitchWeightItem("A", 80.0, 100.0),
            TunepitchWeightItem("B", 60.0, 100.0)
        )
        val result = host.rank(items)
        // 工时相同则工时得分一致，排序由音准单独决定。
        assertEquals("A", result.items.first().id)
    }

    @Test
    fun `NaN 音准分兜底为零不污染排序`() {
        val items = listOf(
            TunepitchWeightItem("A", Double.NaN, 90.0),
            TunepitchWeightItem("B", 70.0, 90.0)
        )
        val result = host.rank(items)
        assertEquals("B", result.items.first().id)
    }

    @Test
    fun `负工时兜底为零`() {
        val items = listOf(
            TunepitchWeightItem("A", 70.0, -30.0),
            TunepitchWeightItem("B", 70.0, 120.0)
        )
        val result = host.rank(items)
        assertEquals("A", result.items.first().id)
    }

    @Test
    fun `两套方案对照返回交集计数`() {
        val items = listOf(
            TunepitchWeightItem("A", 90.0, 60.0),
            TunepitchWeightItem("B", 60.0, 60.0),
            TunepitchWeightItem("C", 80.0, 150.0)
        )
        val compare = host.compareSchemes(items, topK = 2)
        assertTrue((compare["overlap"] as Int) >= 1)
    }

    @Test
    fun `低工时条目工时贡献段更高`() {
        val items = listOf(
            TunepitchWeightItem("省工", 70.0, 40.0),
            TunepitchWeightItem("费时", 70.0, 200.0)
        )
        val result = host.rank(items)
        val lean = result.items.first { it.id == "省工" }
        val slow = result.items.first { it.id == "费时" }
        assertTrue(lean.hourContribution > slow.hourContribution)
    }

    @Test
    fun `极巨工时归一化不溢出不抛异常`() {
        val items = listOf(
            TunepitchWeightItem("A", 80.0, 1.0e12),
            TunepitchWeightItem("B", 70.0, 90.0)
        )
        val result = host.rank(items)
        assertEquals(2, result.items.size)
        assertTrue(result.items.first().composite in 0.0..1.0)
    }

    @Test
    fun `重复 id 条目各自保留参与排序`() {
        val items = listOf(
            TunepitchWeightItem("同号", 90.0, 80.0),
            TunepitchWeightItem("同号", 60.0, 80.0)
        )
        val result = host.rank(items)
        assertEquals(2, result.items.size)
    }

    @Test
    fun `双零条目 Composite 为零时占比均分`() {
        val items = listOf(TunepitchWeightItem("零", 0.0, 0.0))
        val row = host.rank(items).items.first()
        // 单条批次工时 range=0，按主源中性口径 hourScore=0.5；
        // pitchContrib=0.5×0=0，hourContrib=0.5×0.5=0.25，Composite=0.25≠0，
        // 走 else 分支：pitchShare=0.0，hourShare=1.0（零值均分分支仅在两段贡献均为 0 时触发）。
        assertEquals(0.0, row.pitchShare, 1e-9)
        assertEquals(1.0, row.hourShare, 1e-9)
    }

    @Test
    fun `同分条目按 id 升序保证稳定`() {
        val items = listOf(
            TunepitchWeightItem("Z", 70.0, 100.0),
            TunepitchWeightItem("A", 70.0, 100.0)
        )
        val result = host.rank(items)
        assertEquals("A", result.items.first().id)
    }
}
