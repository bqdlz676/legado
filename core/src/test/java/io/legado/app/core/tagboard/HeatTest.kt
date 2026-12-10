package io.legado.app.core.tagboard

import io.legado.app.core.tagboard.heat.HeatDegrader
import io.legado.app.core.tagboard.heat.HeatInput
import io.legado.app.core.tagboard.heat.HeatOutcome
import io.legado.app.core.tagboard.heat.HeatStatsRecorder
import io.legado.app.core.tagboard.heat.HeatTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [HeatDegrader] 热度降级纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：三档分级、阈值可调、倒挂自动抬热档、无数据归冷档、
 * 并列字典序兜底、同标签取最大合并、空白剔除、空态、分档视图、确定性、入参不被修改、画像累计。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class HeatTest {

    /** 取成榜结果的榜面标签序列；非成榜分支由各用例先断言状态。 */
    private fun rankTags(outcome: HeatOutcome): List<String> = when (outcome) {
        is HeatOutcome.Ranked -> outcome.ranks.map { it.tag }
        else -> emptyList()
    }

    /** 按标签找定级结论；找不到返回 `null`，供档位 / 计数断言。 */
    private fun rankOf(outcome: HeatOutcome.Ranked, tag: String) =
        outcome.ranks.firstOrNull { it.tag == tag }

    @Test
    fun `三档阈值分级冷热温各归其位`() {
        // 红点：分档阈值错配，档位落错档，档位断言会红。
        val result = HeatDegrader.rank(
            listOf(
                HeatInput(0, "高热", 35),
                HeatInput(1, "温和", 15),
                HeatInput(2, "冷门", 3),
            ),
        )
        assertTrue(result is HeatOutcome.Ranked)
        val ranked = result as HeatOutcome.Ranked
        assertEquals(HeatTier.HOT, requireNotNull(rankOf(ranked, "高热")) { "不应为空" }.tier)
        assertEquals(HeatTier.WARM, requireNotNull(rankOf(ranked, "温和")) { "不应为空" }.tier)
        assertEquals(HeatTier.COLD, requireNotNull(rankOf(ranked, "冷门")) { "不应为空" }.tier)
    }

    @Test
    fun `自定义阈值可调分档随阈值移动`() {
        // 红点：阈值入参未生效，档位仍按默认阈值落，档位断言会红。
        val result = HeatDegrader.rank(
            listOf(HeatInput(0, "甲", 6), HeatInput(1, "乙", 11)),
            warmThreshold = 5,
            hotThreshold = 10,
        )
        assertTrue(result is HeatOutcome.Ranked)
        val ranked = result as HeatOutcome.Ranked
        assertEquals(HeatTier.WARM, requireNotNull(rankOf(ranked, "甲")) { "不应为空" }.tier)
        assertEquals(HeatTier.HOT, requireNotNull(rankOf(ranked, "乙")) { "不应为空" }.tier)
    }

    @Test
    fun `阈值倒挂自动抬热档不出现温高过热`() {
        // 红点：倒挂未归一，区间重叠导致 15 计数落温档，档位断言会红。
        val result = HeatDegrader.rank(
            listOf(HeatInput(0, "甲", 15), HeatInput(1, "乙", 20)),
            warmThreshold = 20,
            hotThreshold = 10,
        )
        assertTrue(result is HeatOutcome.Ranked)
        val ranked = result as HeatOutcome.Ranked
        assertEquals(HeatTier.COLD, requireNotNull(rankOf(ranked, "甲")) { "不应为空" }.tier)
        assertEquals(HeatTier.HOT, requireNotNull(rankOf(ranked, "乙")) { "不应为空" }.tier)
    }

    @Test
    fun `计数零与负值按无数据归冷档并计零值留痕`() {
        // 红点：零值 / 负值被当成有效计数分档，或零值留痕丢失，档位与计数断言会红。
        val result = HeatDegrader.rank(
            listOf(HeatInput(0, "零值", 0), HeatInput(1, "负值", -5)),
        )
        assertTrue(result is HeatOutcome.Ranked)
        val ranked = result as HeatOutcome.Ranked
        assertEquals(HeatTier.COLD, requireNotNull(rankOf(ranked, "零值")) { "不应为空" }.tier)
        assertEquals(HeatTier.COLD, requireNotNull(rankOf(ranked, "负值")) { "不应为空" }.tier)
        assertEquals(2, ranked.trace.zeroCount)
    }

    @Test
    fun `同计数并列按标签字典序升序`() {
        // 红点：并列兜底未按字典序，或次序被入参序替代，标签序列断言会红。
        val result = HeatDegrader.rank(
            listOf(HeatInput(1, "乙", 8), HeatInput(0, "甲", 8)),
        )
        assertTrue(result is HeatOutcome.Ranked)
        assertEquals(listOf("甲", "乙"), rankTags(result))
        val ranked = result as HeatOutcome.Ranked
        assertEquals(2, ranked.trace.tieCount)
    }

    @Test
    fun `同标签重复出现取最大值合并`() {
        // 红点：重复标签占多条目，或合并取了最小值，计数 / 合并留痕断言会红。
        val result = HeatDegrader.rank(
            listOf(HeatInput(0, "甲", 5), HeatInput(1, "甲", 9)),
        )
        assertTrue(result is HeatOutcome.Ranked)
        val ranked = result as HeatOutcome.Ranked
        assertEquals(1, ranked.ranks.size)
        assertEquals(9, requireNotNull(rankOf(ranked, "甲")) { "不应为空" }.count)
        assertEquals(1, ranked.trace.mergedDuplicateCount)
    }

    @Test
    fun `空白标签剔除并计数留痕`() {
        // 红点：空白标签被兜底成有效标签，或计数丢失，留痕与榜面断言会红。
        val result = HeatDegrader.rank(
            listOf(HeatInput(0, null, 5), HeatInput(1, "  ", 9), HeatInput(2, "甲", 3)),
        )
        assertTrue(result is HeatOutcome.Ranked)
        val ranked = result as HeatOutcome.Ranked
        assertEquals(2, ranked.trace.droppedBlanks.size)
        assertEquals(listOf("甲"), rankTags(result))
    }

    @Test
    fun `空输入落空态`() {
        // 红点：空集被兜底成空榜成榜态，状态断言会红。
        val result = HeatDegrader.rank(emptyList())
        assertTrue(result is HeatOutcome.Empty)
    }

    @Test
    fun `全空白落空态带回留痕`() {
        // 红点：全空白仍出成榜态，或留痕清单丢失，状态与留痕断言会红。
        val result = HeatDegrader.rank(listOf(HeatInput(0, null, 5), HeatInput(1, " ", 9)))
        assertTrue(result is HeatOutcome.Empty)
        assertEquals(2, (result as HeatOutcome.Empty).droppedBlanks.size)
    }

    @Test
    fun `分档视图与榜面档位一致`() {
        // 红点：tiers 分组漏档或串档，分档视图断言会红。
        val result = HeatDegrader.rank(
            listOf(HeatInput(0, "热", 35), HeatInput(1, "温", 15), HeatInput(2, "冷", 3)),
        )
        assertTrue(result is HeatOutcome.Ranked)
        val ranked = result as HeatOutcome.Ranked
        assertEquals(listOf("热"), requireNotNull(ranked.tiers[HeatTier.HOT]) { "不应为空" }.map { it.tag })
        assertEquals(listOf("温"), requireNotNull(ranked.tiers[HeatTier.WARM]) { "不应为空" }.map { it.tag })
        assertEquals(listOf("冷"), requireNotNull(ranked.tiers[HeatTier.COLD]) { "不应为空" }.map { it.tag })
    }

    @Test
    fun `两次定级结果逐字段一致`() {
        // 红点：定级混入随机态 / 无序遍历，两次结果漂移，相等断言会红。
        val inputs = listOf(HeatInput(0, "乙", 8), HeatInput(1, "甲", 12), HeatInput(2, "丙", 0))
        val first = HeatDegrader.rank(inputs)
        val second = HeatDegrader.rank(inputs)
        assertEquals(rankTags(first), rankTags(second))
        assertEquals(first::class, second::class)
    }

    @Test
    fun `定级不就地修改传入序列`() {
        // 红点：合并过程回写了入参列表，原始顺序 / 元素被改，入参断言会红。
        val mutable = mutableListOf(HeatInput(0, "甲", 5), HeatInput(1, "乙", 9))
        val snapshot = mutable.toList()
        HeatDegrader.rank(mutable)
        assertEquals(snapshot, mutable)
    }

    @Test
    fun `画像累计器分轮入账`() {
        // 红点：recorder 未按结论类型 / 档位分量入账，轮次 / 计数断言会红。
        val recorder = HeatStatsRecorder()
        recorder.record(HeatDegrader.rank(listOf(HeatInput(0, "甲", 35))))
        recorder.record(HeatDegrader.rank(emptyList()))
        val snap = recorder.snapshot()
        assertEquals(2, snap.rounds)
        assertEquals(1, snap.rankedCount)
        assertEquals(1, snap.emptyCount)
        assertEquals(1, snap.hotCount)
    }
}
