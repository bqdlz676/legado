package io.legado.app.core.host.quetiweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 雀替双权重排序测试。
 * 覆盖：正常排序、两套权重切换、TopK 截断、空态、全零、NaN、非法 K、幂等、并列确定性。
 */
class QuetiWeightHostTest {

    private val host = QuetiWeightHost()

    private fun sample(): List<QuetiComponent> = listOf(
        QuetiComponent("甲", 10, 2.0),
        QuetiComponent("乙", 2, 8.0),
        QuetiComponent("丙", 5, 5.0)
    )

    // 正常三件：均衡方案出全量表，名次 1 起算。
    @Test
    fun `正常排序出三条名次`() {
        val r = host.rank(sample(), 3, WeightScheme.BALANCED)
        assertEquals(QuetiWeightStats.ERR_OK, r.errorCode)
        assertEquals(3, r.entries.size)
        assertEquals(1, r.entries.first().rank)
    }

    // 件数优先：甲件数最多，排第一。
    @Test
    fun `件数优先件多者在前`() {
        val r = host.rank(sample(), 3, WeightScheme.COUNT_FIRST)
        assertEquals("甲", r.topName)
    }

    // 跨度优先：乙跨度最大，排第一。
    @Test
    fun `跨度优先跨大者在前`() {
        val r = host.rank(sample(), 3, WeightScheme.SPAN_FIRST)
        assertEquals("乙", r.topName)
    }

    // 均衡方案：名分回显为“均衡”。
    @Test
    fun `均衡方案名分回显`() {
        val r = host.rank(sample(), 3, WeightScheme.BALANCED)
        assertEquals("均衡", r.scheme)
    }

    // TopK 截断：K=2 时只回两条，全量表仍是三条。
    @Test
    fun `TopK 截断不全量`() {
        val r = host.rank(sample(), 2, WeightScheme.BALANCED)
        assertEquals(2, r.topK.size)
        assertEquals(3, r.entries.size)
    }

    // 空列表：回空态错误码，结果对象非空。
    @Test
    fun `空列表回空态对象`() {
        val r = host.rank(emptyList(), 3, WeightScheme.BALANCED)
        assertEquals(QuetiWeightStats.ERR_EMPTY, r.errorCode)
        assertNotNull(r)
        assertTrue(r.entries.isEmpty())
    }

    // 单件：自己排第一，占比全归自己。
    @Test
    fun `单件自立榜首`() {
        val r = host.rank(listOf(QuetiComponent("独", 4, 3.0)), 1, WeightScheme.BALANCED)
        assertEquals("独", r.topName)
        assertEquals(1.0, r.entries.first().countShare, 1e-9)
    }

    // 跨度全零：回跨度错误码，不崩。
    @Test
    fun `跨度全零回错误码`() {
        val list = listOf(QuetiComponent("甲", 3, 0.0), QuetiComponent("乙", 2, 0.0))
        val r = host.rank(list, 2, WeightScheme.BALANCED)
        assertEquals(QuetiWeightStats.ERR_SPAN, r.errorCode)
    }

    // 含 NaN：回非法数值错误码。
    @Test
    fun `含 NaN 回错误码`() {
        val list = listOf(QuetiComponent("甲", 3, Double.NaN))
        val r = host.rank(list, 1, WeightScheme.BALANCED)
        assertEquals(QuetiWeightStats.ERR_NAN, r.errorCode)
    }

    // 件数全零：回件数错误码。
    @Test
    fun `件数全零回错误码`() {
        val list = listOf(QuetiComponent("甲", 0, 4.0), QuetiComponent("乙", 0, 2.0))
        val r = host.rank(list, 2, WeightScheme.BALANCED)
        assertEquals(QuetiWeightStats.ERR_COUNT, r.errorCode)
    }

    // 分量闭合：件数占比合计在容差内等于 1。
    @Test
    fun `件数占比闭合到一`() {
        val r = host.rank(sample(), 3, WeightScheme.BALANCED)
        assertTrue(r.countShareClosed)
    }

    // 幂等：同一输入同一方案连排两次，结论相等。
    @Test
    fun `重复排序结果一致`() {
        val a = host.rank(sample(), 3, WeightScheme.COUNT_FIRST)
        val b = host.rank(sample(), 3, WeightScheme.COUNT_FIRST)
        assertEquals(a, b)
    }

    // K 非正：回 K 非法码。
    @Test
    fun `K 非正回错误码`() {
        val r = host.rank(sample(), 0, WeightScheme.BALANCED)
        assertEquals(QuetiWeightStats.ERR_K, r.errorCode)
    }

    // K 大于总量：截到全量，不多不少。
    @Test
    fun `K 超量截到全量`() {
        val r = host.rank(sample(), 99, WeightScheme.BALANCED)
        assertEquals(3, r.topK.size)
    }

    // 并列确定性：得分相同时按名分字典序定先后，不随输入顺序漂移。
    @Test
    fun `并列按名分定先后`() {
        val list = listOf(
            QuetiComponent("乙", 4, 4.0),
            QuetiComponent("甲", 4, 4.0)
        )
        val r = host.rank(list, 2, WeightScheme.BALANCED)
        // 第 3 轮 was=乙 为旧主件排序残留；当前实现 score、count 均并列后按名升序破并列（QuetiWeightHost.kt compareEntries 末支 name.compareTo），保留原期望。
        assertEquals("甲", r.entries.first().name)
    }

    // 方案切换：件数榜首与跨度榜首不是同一人。
    @Test
    fun `两方案榜首不同`() {
        val byCount = host.rank(sample(), 1, WeightScheme.COUNT_FIRST)
        val bySpan = host.rank(sample(), 1, WeightScheme.SPAN_FIRST)
        assertTrue(byCount.topName != bySpan.topName)
    }

    // 三方案对照：返回三份结果，名分齐全。
    @Test
    fun `三方案对照齐备`() {
        val map = host.compareSchemes(sample(), 3)
        assertEquals(3, map.size)
        assertTrue(map.containsKey("件数优先"))
        assertTrue(map.containsKey("跨度优先"))
        assertTrue(map.containsKey("均衡"))
    }

    // 合法构件过滤：非法条目剔除，合法条目保留。
    @Test
    fun `过滤非法构件`() {
        val list = listOf(
            QuetiComponent("甲", 3, 2.0),
            QuetiComponent("", 1, 2.0),
            QuetiComponent("乙", -2, 2.0)
        )
        val valid = host.validComponents(list)
        assertEquals(1, valid.size)
        assertEquals("甲", valid.first().name)
    }

    @Test
    fun `lookup names counts helpers`() {
        val r = host.rank(sample(), 3, WeightScheme.BALANCED)
        assertEquals("甲", host.first(r)?.name)
        assertEquals(host.first(r)?.name, host.topEntry(r)?.name)
        assertNotNull(host.entryByName(r, "丙"))
        assertEquals(3, host.topNames(r).size)
        assertEquals(3, host.allNames(r).size)
        assertEquals(3, host.entryCount(r))
        assertEquals(1, host.zeroSpanCount(listOf(QuetiComponent("贴", 3, 0.0), QuetiComponent("跨", 2, 4.0))))
        assertEquals(3, host.schemeLabels().size)

        assertEquals("名分空白", host.reasonOf(QuetiComponent("", 1, 2.0)))
        assertEquals("件数为负", host.reasonOf(QuetiComponent("乙", -2, 2.0)))
        assertEquals("跨度非数值", host.reasonOf(QuetiComponent("丙", 1, Double.NaN)))
        assertEquals("跨度为负", host.reasonOf(QuetiComponent("丁", 1, -1.0)))
        assertEquals("合制", host.reasonOf(QuetiComponent("戊", 1, 2.0)))
    }

    @Test
    fun `internal shares score closure`() {
        assertEquals(10.0 / 17.0, host.countShare(10, 17), 1e-9)
        assertEquals(2.0 / 15.0, host.spanShare(2.0, 15.0), 1e-9)
        assertEquals(0.0, host.countShare(3, 0), 1e-9)
        assertEquals(0.0, host.spanShare(3.0, 0.0), 1e-9)
        assertEquals(3, host.clampK(5, 3))
        assertEquals(0, host.clampK(0, 3))

        assertTrue(WeightScheme.weightClosed(WeightScheme.BALANCED))
        assertEquals(WeightScheme.SPAN_FIRST, WeightScheme.fromLabel("跨度优先"))
        assertEquals(WeightScheme.BALANCED, WeightScheme.schemeOf("未知方案"))
        assertTrue(host.shareClosed(listOf(0.5, 0.5)))
        assertFalse(host.shareClosed(listOf(0.3, 0.3)))
    }
}
