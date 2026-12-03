package io.legado.app.core.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [InkBrushSelector] 笔色与线宽档位选择器单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖：选第一档 / 中间档 / 末档、下限夹取回带原值、等于下限选中、超上限拒绝、档未知拒绝、
 * 色键空拒绝、档表空拒绝、线宽非正拒绝、非有限值拒绝、幂等复现、档表输入序稳定、切档回报、
 * 单档表、略低于下限、大样本抽样、确定序两次一致。每条用例标注「改坏哪条生产规则会让它红」；
 * 断言均为可失败断言，禁 `assertTrue(true)` 式空转。宽度断言带 delta，不只断类型。
 */
class InkBrushSelectorTest {

    /** 数值比对容差：Double 线宽算术推导允许的误差带。 */
    private val delta = 1e-6

    /** 默认夹具：规格六色档表，下限 2.4、上限 8.0。 */
    private val defaultTable: List<InkBrushTier> = InkBrushDefaults.DEFAULT_TABLE

    /** 按序号构造单条档位夹具；线宽与色键可调。 */
    private fun tier(
        index: Int,
        width: Double = 4.0,
        colorKey: String = "墨灰",
    ): InkBrushTier = InkBrushTier(index = index, width = width, colorKey = colorKey)

    /** 取已选档态；非 [InkBrushState.Selected] 时断言失败，避免空档继续往下断。 */
    private fun requireSelected(state: InkBrushState): InkBrushState.Selected {
        assertTrue("应为 Selected 已选档态，实得 $state", state is InkBrushState.Selected)
        return state as InkBrushState.Selected
    }

    /** 取下限夹取态；非 [InkBrushState.Clamped] 时断言失败。 */
    private fun requireClamped(state: InkBrushState): InkBrushState.Clamped {
        assertTrue("应为 Clamped 下限夹取态，实得 $state", state is InkBrushState.Clamped)
        return state as InkBrushState.Clamped
    }

    /** 取拒绝态；非 [InkBrushState.Rejected] 时断言失败。 */
    private fun requireRejected(state: InkBrushState): InkBrushState.Rejected {
        assertTrue("应为 Rejected 拒绝态，实得 $state", state is InkBrushState.Rejected)
        return state as InkBrushState.Rejected
    }

    // ---- 选档主路径 ----

    /**
     * 选第一档：序号 0 命中表首条目，色键「朱砂」，线宽取档位默认 2.4。
     * 改坏表首定位（按位置错配或色键串档）会让色键 / 宽值断言红。
     */
    @Test
    fun select_firstTier_matchesHeadEntry() {
        val state = requireSelected(InkBrushSelector.select(0, table = defaultTable))
        assertEquals(0, state.tier.index)
        assertEquals("朱砂", state.tier.colorKey)
        assertEquals(InkBrushDefaults.MIN_WIDTH, state.width, delta)
    }

    /**
     * 选中间档：序号 2 命中第三条「花青」，默认宽 4.64（2.4 + 2×1.12）。
     * 改坏序号定位（按下标错位）会让中间档色键与宽值串档而红。
     */
    @Test
    fun select_middleTier_matchesMiddleEntry() {
        val state = requireSelected(InkBrushSelector.select(2, table = defaultTable))
        assertEquals(2, state.tier.index)
        assertEquals("花青", state.tier.colorKey)
        assertEquals(InkBrushDefaults.MIN_WIDTH + 2 * 1.12, state.width, delta)
    }

    /**
     * 选末档：序号 5 命中表末条目「石青」，线宽等于上限 8.0。
     * 改坏表尾定位会让末档色键 / 宽值断言红。
     */
    @Test
    fun select_lastTier_matchesTailEntry() {
        val state = requireSelected(InkBrushSelector.select(5, table = defaultTable))
        assertEquals(5, state.tier.index)
        assertEquals("石青", state.tier.colorKey)
        assertEquals(InkBrushDefaults.MAX_WIDTH, state.width, delta)
    }

    /**
     * 调用方覆盖线宽：档命中后以覆盖宽为准，档位色键不变。
     * 改坏覆盖优先（误用档位默认宽）会让覆盖宽断言红。
     */
    @Test
    fun select_withOverrideWidth_usesOverride() {
        val state = requireSelected(InkBrushSelector.select(1, requestedWidth = 5.0, table = defaultTable))
        assertEquals(1, state.tier.index)
        assertEquals("墨灰", state.tier.colorKey)
        assertEquals(5.0, state.width, delta)
    }

    // ---- 下限夹取与边界 ----

    /**
     * 线宽低于下限：1.0 显式夹到 2.4，原值 1.0 随夹取态回带，不静默覆盖。
     * 改坏夹取留痕（丢掉原值或直接落 Selected）会让 originalWidth / 分支断言红。
     */
    @Test
    fun select_belowLowerBound_clampsAndKeepsOriginal() {
        val state = requireClamped(InkBrushSelector.select(0, requestedWidth = 1.0, table = defaultTable))
        assertEquals(0, state.tier.index)
        assertEquals(1.0, state.originalWidth, delta)
        assertEquals(InkBrushDefaults.MIN_WIDTH, state.effectiveWidth, delta)
    }

    /**
     * 线宽等于下限 2.4：闭区间内，落 Selected 而非夹取态。
     * 改坏边界比较（把等于下限也夹走）会让分支断言红。
     */
    @Test
    fun select_equalsLowerBound_selectedNotClamped() {
        val state = requireSelected(InkBrushSelector.select(1, requestedWidth = 2.4, table = defaultTable))
        assertEquals(2.4, state.width, delta)
    }

    /**
     * 线宽略低于下限 2.3999：仍夹到 2.4，原值回带；贴近边界不漏夹。
     * 改坏阈值判定（容差放过略低值）会让本应夹取的用例落 Selected 而红。
     */
    @Test
    fun select_justBelowLowerBound_clamps() {
        val state = requireClamped(InkBrushSelector.select(2, requestedWidth = 2.3999, table = defaultTable))
        assertEquals(2.3999, state.originalWidth, delta)
        assertEquals(InkBrushDefaults.MIN_WIDTH, state.effectiveWidth, delta)
    }

    /**
     * 线宽等于上限 8.0：闭区间内选中，不触发超上限拒绝。
     * 改坏上界比较（把等于上限拒掉）会让分支断言红。
     */
    @Test
    fun select_equalsUpperBound_selected() {
        val state = requireSelected(InkBrushSelector.select(3, requestedWidth = 8.0, table = defaultTable))
        assertEquals(8.0, state.width, delta)
    }

    // ---- 拒绝分支 ----

    /**
     * 线宽超上限：9.0 落 WIDTH_ABOVE_MAX 拒绝，不静默夹到 8.0。
     * 改坏上限闸（静默夹到上限）会让分支断言红。
     */
    @Test
    fun select_aboveUpperBound_rejectedAboveMax() {
        val state = requireRejected(InkBrushSelector.select(0, requestedWidth = 9.0, table = defaultTable))
        assertEquals(BrushFailureReason.WIDTH_ABOVE_MAX, state.reason)
        assertEquals(0, state.requestedIndex)
    }

    /**
     * 档未知：序号 99 不在封闭集内，落 UNKNOWN_TIER，不就近替选相邻档。
     * 改坏定位闸（替选最近档）会让分支断言红。
     */
    @Test
    fun select_unknownTier_rejectedUnknown() {
        val state = requireRejected(InkBrushSelector.select(99, table = defaultTable))
        assertEquals(BrushFailureReason.UNKNOWN_TIER, state.reason)
        assertEquals(99, state.requestedIndex)
    }

    /**
     * 色键为空：条目色键为纯空白，落 EMPTY_COLOR_KEY。
     * 改坏色键闸（放过空白色键）会让分支断言红。
     */
    @Test
    fun select_blankColorKey_rejectedEmptyColor() {
        val table = listOf(tier(0, colorKey = "   "))
        val state = requireRejected(InkBrushSelector.select(0, table = table))
        assertEquals(BrushFailureReason.EMPTY_COLOR_KEY, state.reason)
    }

    /**
     * 档表为空：落 EMPTY_TABLE，不默认落第一档。
     * 改坏空表闸（臆造首档）会让分支断言红。
     */
    @Test
    fun select_emptyTable_rejectedEmptyTable() {
        val state = requireRejected(InkBrushSelector.select(0, table = emptyList()))
        assertEquals(BrushFailureReason.EMPTY_TABLE, state.reason)
    }

    /**
     * 线宽非正：0.0 与 −1.0 均落 WIDTH_NON_POSITIVE。
     * 改坏正宽闸（放过零宽 / 负宽）会让分支断言红。
     */
    @Test
    fun select_nonPositiveWidth_rejectedNonPositive() {
        val zero = requireRejected(InkBrushSelector.select(0, requestedWidth = 0.0, table = defaultTable))
        assertEquals(BrushFailureReason.WIDTH_NON_POSITIVE, zero.reason)
        val negative = requireRejected(InkBrushSelector.select(0, requestedWidth = -1.5, table = defaultTable))
        assertEquals(BrushFailureReason.WIDTH_NON_POSITIVE, negative.reason)
    }

    /**
     * 线宽非有限：NaN 落 NON_FINITE_INPUT；宽度链无法在其上保持确定性。
     * 改坏有限闸（让 NaN 进区间比较）会让分支断言红。
     */
    @Test
    fun select_nonFiniteWidth_rejectedNonFinite() {
        val state = requireRejected(
            InkBrushSelector.select(0, requestedWidth = Double.NaN, table = defaultTable),
        )
        assertEquals(BrushFailureReason.NON_FINITE_INPUT, state.reason)
    }

    // ---- 稳定性 / 确定性 ----

    /**
     * 幂等：同一档序号 + 同一线宽连裁两次，结论逐条相等（含分支、档位、宽值、原因码）。
     * 改出持有可变成员或依赖调用次序的实现，两次结论会不等而红。
     */
    @Test
    fun select_repeatedSameInput_idempotent() {
        val first = InkBrushSelector.select(2, requestedWidth = 5.5, table = defaultTable)
        val second = InkBrushSelector.select(2, requestedWidth = 5.5, table = defaultTable)
        assertEquals(first, second)
    }

    /**
     * 档表顺序稳定：档表按乱序位置摆放，选择器按序号定位且返回条目与入参条目同一对象，
     * 不依赖 hash 序、不按列表下标错位匹配。
     * 改坏定位（按下标而非序号）会让乱序夹具上的条目断言红。
     */
    @Test
    fun select_shuffledTable_resolvesByIndexPreservingEntry() {
        val head = tier(5, width = 7.0, colorKey = "石青")
        val middle = tier(0, width = 2.4, colorKey = "朱砂")
        val picked = tier(3, width = 5.76, colorKey = "藤黄")
        val table = listOf(head, middle, picked)

        val state = requireSelected(InkBrushSelector.select(3, table = table))
        assertEquals(picked, state.tier)
        val headState = requireSelected(InkBrushSelector.select(5, table = table))
        assertEquals(head, headState.tier)
    }

    /**
     * 切档回报：先选 0 档，再切到 2 档，两档结论不同；切回 0 档结论与首次一致。
     * 改坏切档口径（切档沿用旧档状态）会让前后比对断言红。
     */
    @Test
    fun switchTier_reportsNewTierAndReplayBack() {
        val first = requireSelected(InkBrushSelector.select(InkBrushEvent.Select(0), defaultTable))
        val switched = requireSelected(
            InkBrushSelector.select(InkBrushEvent.SwitchTier(2), defaultTable),
        )
        assertTrue("切档后档位应不同：${first.tier.index} → ${switched.tier.index}",
            first.tier.index != switched.tier.index)
        val back = requireSelected(InkBrushSelector.select(InkBrushEvent.SwitchTier(0), defaultTable))
        assertEquals(first, back)
    }

    /**
     * 单档表：唯一档可选中，其余序号一律档未知；封闭集不补条目。
     * 改坏单档边界（臆造相邻档）会让未知序号断言红。
     */
    @Test
    fun select_singleTierTable_onlyKnownIndexResolves() {
        val table = listOf(tier(7, width = 4.0, colorKey = "花青"))
        val hit = requireSelected(InkBrushSelector.select(7, table = table))
        assertEquals(7, hit.tier.index)
        val miss = requireRejected(InkBrushSelector.select(0, table = table))
        assertEquals(BrushFailureReason.UNKNOWN_TIER, miss.reason)
    }

    /**
     * 大样本抽样：区间内 21 个等距线宽逐条裁决，两轮结论相等且全部落 Selected；
     * 低于下限样本落 Clamped、超上限样本落 Rejected，分类计数可复核。
     * 改出非确定或随样本次序漂移的实现，两轮相等断言会红。
     */
    @Test
    fun select_largeSample_bothPassesDeterministic() {
        val samples = (0..20).map { InkBrushDefaults.MIN_WIDTH + it *
            (InkBrushDefaults.MAX_WIDTH - InkBrushDefaults.MIN_WIDTH) / 20.0 }
        val passOne = samples.map { InkBrushSelector.select(4, requestedWidth = it, table = defaultTable) }
        val passTwo = samples.map { InkBrushSelector.select(4, requestedWidth = it, table = defaultTable) }
        assertEquals(passOne, passTwo)
        assertTrue("区间内样本应全部选中：${passOne.count { it is InkBrushState.Selected }}",
            passOne.all { it is InkBrushState.Selected })

        val below = InkBrushSelector.select(1, requestedWidth = 1.2, table = defaultTable)
        val above = InkBrushSelector.select(1, requestedWidth = 12.0, table = defaultTable)
        assertTrue("低于下限应夹取：$below", below is InkBrushState.Clamped)
        assertTrue("超上限应拒绝：$above", above is InkBrushState.Rejected)
    }

    /**
     * 确定序：六个档序号各裁一次，再反向裁一轮，两轮逐条相等；结果与遍历方向无关。
     * 改出依赖集合迭代序的实现会让两轮比对红。
     */
    @Test
    fun select_reverseOrder_sameDeterministicOutcome() {
        val forward = (0..5).map { InkBrushSelector.select(it, table = defaultTable) }
        val backward = (5 downTo 0).map { InkBrushSelector.select(it, table = defaultTable) }.reversed()
        assertEquals(forward, backward)
    }
}
