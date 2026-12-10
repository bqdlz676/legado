package io.legado.app.core.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [InkLayerMachine] 图层层级与不透明度状态机单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：上移 / 下移一位交换、置顶置底落两端、边界位未变显式回报、
 * 层 id 不存在拒绝、层数超上限拒绝、不透明度 >1 / <0 夹取并回带原值、非有限不透明度拒绝、
 * 次序越界拒绝、指定次序换位、同输入幂等、单层置顶未变、两层交换、输出次序确定。每条用例
 * 标注「改坏哪条生产规则会让它红」。默认配置上限两层，夹具均在合法层数内构造。
 */
class InkLayerMachineTest {

    /** 浮点数比对容差：不透明度夹取允许的误差带。 */
    private val delta = 1e-6f

    /** 快捷构造条目；次序按下标传入，不透明度默认全不透明。 */
    private fun entry(id: String, order: Int, opacity: Float = 1f): InkLayerEntry =
        InkLayerEntry(id = id, order = order, opacity = opacity)

    /** 快捷按 id 序列构造两层以内栈，次序即列表下标。 */
    private fun stack(vararg ids: String): List<InkLayerEntry> =
        ids.mapIndexed { i, id -> entry(id, i) }

    /** 取已调整快照；非 [InkLayerResult.Reordered] 时断言失败。 */
    private fun requireReordered(result: InkLayerResult): InkLayerResult.Reordered {
        assertTrue("应为 Reordered 已调整态，实际 $result", result is InkLayerResult.Reordered)
        return result as InkLayerResult.Reordered
    }

    /** 取已置顶快照；非 [InkLayerResult.MovedToTop] 时断言失败。 */
    private fun requireTop(result: InkLayerResult): InkLayerResult.MovedToTop {
        assertTrue("应为 MovedToTop 已置顶态，实际 $result", result is InkLayerResult.MovedToTop)
        return result as InkLayerResult.MovedToTop
    }

    /** 取已置底快照；非 [InkLayerResult.MovedToBottom] 时断言失败。 */
    private fun requireBottom(result: InkLayerResult): InkLayerResult.MovedToBottom {
        assertTrue("应为 MovedToBottom 已置底态，实际 $result", result is InkLayerResult.MovedToBottom)
        return result as InkLayerResult.MovedToBottom
    }

    /** 取不透明度已应用快照；非 [InkLayerResult.OpacityApplied] 时断言失败。 */
    private fun requireOpacity(result: InkLayerResult): InkLayerResult.OpacityApplied {
        assertTrue("应为 OpacityApplied 已应用态，实际 $result", result is InkLayerResult.OpacityApplied)
        return result as InkLayerResult.OpacityApplied
    }

    /** 取拒绝态；非 [InkLayerResult.Rejected] 时断言失败。 */
    private fun requireRejected(result: InkLayerResult): InkLayerResult.Rejected {
        assertTrue("应为 Rejected 拒绝态，实际 $result", result is InkLayerResult.Rejected)
        return result as InkLayerResult.Rejected
    }

    /** 取条目列 id 序列，便于按次序断言栈内排布。 */
    private fun ids(entries: List<InkLayerEntry>): List<String> = entries.map { it.id }

    /**
     * 上移一位：尾层向置顶端与相邻层交换，前后次序与换位标记一致。
     * 改坏上移方向（换成下移或不换位）会让目标层次序断言红。
     */
    @Test
    fun moveUpOnePositionSwapsWithPrevious() {
        val result = InkLayerMachine.apply(stack("A", "B"), InkLayerEvent.MoveUp("B"))
        val reordered = requireReordered(result)
        assertEquals("被操作层为 B", "B", reordered.layerId)
        assertEquals("上移前次序 1", 1, reordered.previousOrder)
        assertEquals("上移后次序 0", 0, reordered.newOrder)
        assertTrue("应实际换位", reordered.changed)
        assertEquals("换位后次序为 [B, A]", listOf("B", "A"), ids(reordered.entries))
    }

    /**
     * 下移一位：首层向置底端与相邻层交换。
     * 改坏下移方向会让目标层落点断言红。
     */
    @Test
    fun moveDownOnePositionSwapsWithNext() {
        val result = InkLayerMachine.apply(stack("A", "B"), InkLayerEvent.MoveDown("A"))
        val reordered = requireReordered(result)
        assertEquals("被操作层为 A", "A", reordered.layerId)
        assertEquals("下移前次序 0", 0, reordered.previousOrder)
        assertEquals("下移后次序 1", 1, reordered.newOrder)
        assertTrue("应实际换位", reordered.changed)
        assertEquals("换位后次序为 [B, A]", listOf("B", "A"), ids(reordered.entries))
    }

    /**
     * 置顶：非顶层移到置顶端（次序 0），落 [InkLayerResult.MovedToTop] 分支。
     * 改坏置顶落点（未移到首端）会让首条 id 断言红。
     */
    @Test
    fun moveToTopMovesToFirst() {
        val result = InkLayerMachine.apply(stack("A", "B"), InkLayerEvent.MoveToTop("B"))
        val top = requireTop(result)
        assertEquals("置顶后次序 0", 0, top.newOrder)
        assertTrue("应实际换位", top.changed)
        assertEquals(listOf("B", "A"), ids(top.entries))
    }

    /**
     * 置底：非底层移到置底端（末位），落 [InkLayerResult.MovedToBottom] 分支。
     * 改坏置底落点会让末条 id 断言红。
     */
    @Test
    fun moveToBottomMovesToLast() {
        val result = InkLayerMachine.apply(stack("A", "B"), InkLayerEvent.MoveToBottom("A"))
        val bottom = requireBottom(result)
        assertEquals("置底后次序为末位 1", 1, bottom.newOrder)
        assertTrue("应实际换位", bottom.changed)
        assertEquals(listOf("B", "A"), ids(bottom.entries))
    }

    /**
     * 首层上移未变：已在置顶端，栈原样不动，`changed = false` 显式回报，不静默吞操作。
     * 改坏边界保护（硬换位或静默返回成功态）会让未变标记或原次序断言红。
     */
    @Test
    fun firstLayerMoveUpUnchanged() {
        val result = InkLayerMachine.apply(stack("A", "B"), InkLayerEvent.MoveUp("A"))
        val reordered = requireReordered(result)
        assertTrue("首层上移应未变", !reordered.changed)
        assertEquals("前后次序均为 0", reordered.previousOrder, reordered.newOrder)
        assertEquals(listOf("A", "B"), ids(reordered.entries))
    }

    /**
     * 末层下移未变：已在置底端，栈原样不动，`changed = false` 显式回报。
     * 改坏边界保护会让未变标记断言红。
     */
    @Test
    fun lastLayerMoveDownUnchanged() {
        val result = InkLayerMachine.apply(stack("A", "B"), InkLayerEvent.MoveDown("B"))
        val reordered = requireReordered(result)
        assertTrue("末层下移应未变", !reordered.changed)
        assertEquals("前后次序均为 1", reordered.previousOrder, reordered.newOrder)
        assertEquals(listOf("A", "B"), ids(reordered.entries))
    }

    /**
     * 层 id 不存在：落 [InkLayerRejectionReason.LAYER_NOT_FOUND]，原栈原样保留。
     * 改坏定位闸（静默落到首条或建空层）会让原因码 / 原栈断言红。
     */
    @Test
    fun layerNotFoundRejected() {
        val original = stack("A", "B")
        val result = InkLayerMachine.apply(original, InkLayerEvent.MoveUp("缺席层"))
        val rejected = requireRejected(result)
        assertEquals(InkLayerRejectionReason.LAYER_NOT_FOUND, rejected.reason)
        assertEquals("拒绝态应回带缺失层 id", "缺席层", rejected.layerId)
        assertEquals("拒绝前原栈不动", listOf("A", "B"), ids(rejected.entries))
    }

    /**
     * 层数超上限：三层栈超过默认两层上限，落 [InkLayerRejectionReason.TOO_MANY_LAYERS]。
     * 改坏层数闸（放行三层栈）会让原因码断言红。
     */
    @Test
    fun tooManyLayersRejected() {
        val over = listOf(entry("A", 0), entry("B", 1), entry("C", 2))
        val result = InkLayerMachine.apply(over, InkLayerEvent.MoveUp("A"))
        val rejected = requireRejected(result)
        assertEquals(InkLayerRejectionReason.TOO_MANY_LAYERS, rejected.reason)
        assertEquals("超限层 id 无定位，回带 null", null, rejected.layerId)
        assertEquals("拒绝前原栈不动", listOf("A", "B", "C"), ids(rejected.entries))
    }

    /**
     * 不透明度大于 1：有限越界值夹取到上限 1，原值随结论回带，`clamped = true`。
     * 改坏夹取（保留 1.5 或拒绝有限值）会让落栈值 / 夹取标记断言红。
     */
    @Test
    fun opacityAboveOneClamped() {
        val result = InkLayerMachine.apply(stack("A"), InkLayerEvent.SetOpacity("A", 1.5f))
        val applied = requireOpacity(result)
        assertEquals("原值原样回带", 1.5f, applied.rawOpacity, delta)
        assertEquals("夹取到上限 1", 1f, applied.appliedOpacity, delta)
        assertTrue("应发生夹取", applied.clamped)
        assertEquals(1f, applied.entries.first().opacity, delta)
    }

    /**
     * 不透明度小于 0：有限越界值夹取到下限 0，`clamped = true`。
     * 改坏下限夹取会让落栈值断言红。
     */
    @Test
    fun opacityBelowZeroClamped() {
        val result = InkLayerMachine.apply(stack("A"), InkLayerEvent.SetOpacity("A", -0.3f))
        val applied = requireOpacity(result)
        assertEquals("原值原样回带", -0.3f, applied.rawOpacity, delta)
        assertEquals("夹取到下限 0", 0f, applied.appliedOpacity, delta)
        assertTrue("应发生夹取", applied.clamped)
    }

    /**
     * 次序越界：目标位 −1 与等于层数的下标均落 [InkLayerRejectionReason.RANK_OUT_OF_RANGE]。
     * 改坏次序闸（把越界位钳到端点）会让原因码断言红。
     */
    @Test
    fun rankOutOfRangeRejected() {
        val low = InkLayerMachine.apply(stack("A", "B"), InkLayerEvent.MoveToRank("A", -1))
        assertEquals(
            InkLayerRejectionReason.RANK_OUT_OF_RANGE,
            requireRejected(low).reason,
        )
        val high = InkLayerMachine.apply(stack("A", "B"), InkLayerEvent.MoveToRank("A", 2))
        assertEquals(
            InkLayerRejectionReason.RANK_OUT_OF_RANGE,
            requireRejected(high).reason,
        )
    }

    /**
     * 幂等：同一栈同一事件连续两次独立裁决，结论条目列完全一致。
     * 改坏确定性实现（依赖 hash 序或可变成员残留）会让两次结果比对红。
     */
    @Test
    fun sameInputIsIdempotent() {
        val first = requireReordered(InkLayerMachine.apply(stack("A", "B"), InkLayerEvent.MoveUp("B")))
        val second = requireReordered(InkLayerMachine.apply(stack("A", "B"), InkLayerEvent.MoveUp("B")))
        assertEquals("同输入两次裁决应一致", first.entries, second.entries)
    }

    /**
     * 单层置顶未变：唯一层已在置顶端，落 [InkLayerResult.MovedToTop] 且 `changed = false`。
     * 改坏单层边界分支会让分支类型或未变标记断言红。
     */
    @Test
    fun singleLayerMoveToTopUnchanged() {
        val result = InkLayerMachine.apply(stack("A"), InkLayerEvent.MoveToTop("A"))
        val top = requireTop(result)
        assertTrue("单层置顶应未变", !top.changed)
        assertEquals(0, top.previousOrder)
        assertEquals(0, top.newOrder)
    }

    /**
     * 两层交换：首层下移与尾层上移互为逆操作，两层位置互换后 id 序列反转。
     * 改坏换位相对次序会让交换后序列断言红。
     */
    @Test
    fun twoLayersSwap() {
        val result = InkLayerMachine.apply(stack("A", "B"), InkLayerEvent.MoveDown("A"))
        val reordered = requireReordered(result)
        assertEquals(listOf("B", "A"), ids(reordered.entries))
        assertEquals("换位后 A 次序 1", 1, reordered.entries.first { it.id == "A" }.order)
        assertEquals("换位后 B 次序 0", 0, reordered.entries.first { it.id == "B" }.order)
    }

    /**
     * 夹取回报原值：超上限输入的原始值不被覆盖进结论，`rawOpacity` 与 `appliedOpacity` 分开。
     * 改坏原值回带（结论只存夹取值）会让原值断言红。
     */
    @Test
    fun opacityClampReportsRawValue() {
        val result = InkLayerMachine.apply(stack("A", "B"), InkLayerEvent.SetOpacity("B", 2.0f))
        val applied = requireOpacity(result)
        assertEquals("原始传入 2.0 原样回带", 2.0f, applied.rawOpacity, delta)
        assertEquals("落栈夹取为 1", 1f, applied.appliedOpacity, delta)
        assertEquals("未被操作的 A 保持全不透明", 1f, applied.entries.first { it.id == "A" }.opacity, delta)
    }

    /**
     * 确定序：两次独立构造同构栈并落指定次序，条目 id 序列与次序下标逐位一致，不依赖 hash 序。
     * 改坏输出保序（按哈希或集合遍历输出）会让序列比对红。
     */
    @Test
    fun outputOrderIsDeterministic() {
        val event = InkLayerEvent.MoveToRank("B", 0)
        val left = requireReordered(InkLayerMachine.apply(stack("A", "B"), event))
        val right = requireReordered(InkLayerMachine.apply(stack("A", "B"), event))
        assertEquals(ids(left.entries), ids(right.entries))
        left.entries.forEachIndexed { i, entry ->
            assertEquals("次序下标应与列表位一致", i, entry.order)
        }
    }

    /**
     * 非有限不透明度：NaN 无法做确定性夹取，落 [InkLayerRejectionReason.OPACITY_OUT_OF_RANGE]。
     * 改坏有限值闸（把 NaN 夹取成 0 或 1）会让原因码断言红。
     */
    @Test
    fun nonFiniteOpacityRejected() {
        val result = InkLayerMachine.apply(stack("A"), InkLayerEvent.SetOpacity("A", Float.NaN))
        val rejected = requireRejected(result)
        assertEquals(InkLayerRejectionReason.OPACITY_OUT_OF_RANGE, rejected.reason)
        assertEquals("拒绝前原栈不动", listOf("A"), ids(rejected.entries))
    }

    /**
     * 指定次序换位：首层落到次位，落 [InkLayerResult.Reordered] 且次序更新。
     * 改坏指定次序落点会让目标位 id 断言红。
     */
    @Test
    fun moveToRankValidReorders() {
        val result = InkLayerMachine.apply(stack("A", "B"), InkLayerEvent.MoveToRank("A", 1))
        val reordered = requireReordered(result)
        assertTrue("应实际换位", reordered.changed)
        assertEquals("A 落到次序 1", 1, reordered.newOrder)
        assertEquals(listOf("B", "A"), ids(reordered.entries))
    }

    /**
     * 指定次序同位未变：目标位即当前位，栈原样不动，`changed = false`。
     * 改坏同位短路分支会让未变标记断言红。
     */
    @Test
    fun moveToRankSameRankUnchanged() {
        val result = InkLayerMachine.apply(stack("A", "B"), InkLayerEvent.MoveToRank("A", 0))
        val reordered = requireReordered(result)
        assertTrue("同位应未变", !reordered.changed)
        assertEquals(listOf("A", "B"), ids(reordered.entries))
    }

    /**
     * 区间内不透明度原样保留：0.5 不触发夹取，`clamped = false`，落栈值等于原值。
     * 改坏区间判定（把合法值也标记夹取）会让夹取标记断言红。
     */
    @Test
    fun opacityInRangeUntouched() {
        val result = InkLayerMachine.apply(stack("A"), InkLayerEvent.SetOpacity("A", 0.5f))
        val applied = requireOpacity(result)
        assertTrue("区间内不应夹取", !applied.clamped)
        assertEquals(0.5f, applied.appliedOpacity, delta)
        assertEquals(0.5f, applied.entries.first().opacity, delta)
    }

    /**
     * 单层下移未变：唯一层已在置底端，原样未变并显式回报。
     * 补全单层向另一端的边界分支，防止单层只测置顶一侧。
     */
    @Test
    fun singleLayerMoveDownUnchanged() {
        val result = InkLayerMachine.apply(stack("A"), InkLayerEvent.MoveDown("A"))
        val reordered = requireReordered(result)
        assertTrue("单层下移应未变", !reordered.changed)
        assertEquals(0, reordered.previousOrder)
        assertEquals(0, reordered.newOrder)
    }
}
