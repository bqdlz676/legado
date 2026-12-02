package io.legado.app.ui.dict

/**
 * 释义分块展开状态迁移纯函数（[SenseExpandState] 七态 × [SenseExpandEvent] 八类）。
 *
 * 为什么存在：把「切词条 → 默认展开首义项 → 逐块展开 / 折叠 → 全展开 / 全折叠」的迁移规则
 * 从 ViewModel 抽成无状态纯函数：同一 `(state, event)` 两次调用结论逐字段一致；不联网、不读
 * 时钟、不持有可变状态，可在单测里逐分支推演。越界义项号、非展示态上的展开事件一律显式
 * 拒绝（丢弃事件、保留当前态），不抛异常、不静默兜底。
 *
 * 〔迁移口径〕
 * - 切词条：空清单落 [SenseExpandState.Empty]；超硬上限落 [SenseExpandState.Rejected]；
 *   其余按默认策略展开前 [SenseExpandLimits.DEFAULT_EXPANDED_COUNT] 个义项，其余折叠；
 * - 单义项展开 / 折叠：越界拒绝；已展开再展开、已折叠再折叠均幂等无操作；
 * - 全展开：义项数超软截断只铺开前 [SenseExpandLimits.EXPAND_ALL_CAP] 个并标 `capped`；
 * - 全折叠：清空已展开集；例句可见性随所属义项联动，不存独立例句折叠态；
 * - 失败回包落 [SenseExpandState.Failed]，保留当前词面与已携义项块；复位回空闲。
 *
 * 〔分工〕本件只算展开态，不解析富文本、不碰 Compose；块内容装配归既有 `DictRichContent`。
 */
object SenseExpandMachine {

    /**
     * 迁移入口：纯函数，返回迁移后的新状态；不修改入参状态对象。
     *
     * @param state 当前展开态
     * @param event 待处理事件
     * @return 迁移后的状态；越界 / 非展示态事件被拒绝时原样返回当前态
     */
    fun reduce(state: SenseExpandState, event: SenseExpandEvent): SenseExpandState = when (event) {
        is SenseExpandEvent.LoadWord -> onLoadWord(event)
        is SenseExpandEvent.ExpandSense -> onExpandSense(state, event.senseIndex)
        is SenseExpandEvent.CollapseSense -> onCollapseSense(state, event.senseIndex)
        is SenseExpandEvent.ToggleSense -> onToggleSense(state, event.senseIndex)
        is SenseExpandEvent.ExpandAll -> onExpandAll(state)
        is SenseExpandEvent.CollapseAll -> onCollapseAll(state)
        is SenseExpandEvent.Reset -> SenseExpandState.Idle
        is SenseExpandEvent.LoadFailed -> onLoadFailed(state, event)
    }

    /**
     * 加载 / 切换词条：空清单落空义项态；超硬上限落超量拒绝；其余进默认策略（首义项展开）。
     * 重复加载同一词条得到同一默认态，结果幂等。
     */
    private fun onLoadWord(event: SenseExpandEvent.LoadWord): SenseExpandState {
        val blocks = event.blocks
        if (blocks.isEmpty()) {
            return SenseExpandState.Empty(
                headword = event.headword,
                reason = "词条「${event.headword}」无可用义项",
            )
        }
        if (blocks.size > SenseExpandLimits.MAX_SENSE_COUNT) {
            return SenseExpandState.Rejected(
                headword = event.headword,
                totalCount = blocks.size,
                reason = "义项 ${blocks.size} 条，超上限 ${SenseExpandLimits.MAX_SENSE_COUNT}",
            )
        }
        val defaultCount = minOf(SenseExpandLimits.DEFAULT_EXPANDED_COUNT, blocks.size)
        val defaultExpanded = blocks.indices.take(defaultCount).toSet()
        return classify(event.headword, blocks, defaultExpanded, capped = false)
    }

    /** 展开指定义项：非展示态 / 义项号越界拒绝；已展开则幂等无操作。 */
    private fun onExpandSense(state: SenseExpandState, senseIndex: Int): SenseExpandState {
        if (!isDisplayable(state) || senseIndex !in state.blocks.indices) return state
        if (senseIndex in state.expanded) return state
        return classify(state.headword, state.blocks, state.expanded + senseIndex, capped = false)
    }

    /** 折叠指定义项：非展示态 / 义项号越界拒绝；已折叠则幂等无操作。 */
    private fun onCollapseSense(state: SenseExpandState, senseIndex: Int): SenseExpandState {
        if (!isDisplayable(state) || senseIndex !in state.blocks.indices) return state
        if (senseIndex !in state.expanded) return state
        return classify(state.headword, state.blocks, state.expanded - senseIndex, capped = false)
    }

    /** 切换指定义项：非展示态 / 义项号越界拒绝；在集内则移出，不在集内则入集。 */
    private fun onToggleSense(state: SenseExpandState, senseIndex: Int): SenseExpandState {
        if (!isDisplayable(state) || senseIndex !in state.blocks.indices) return state
        val next = if (senseIndex in state.expanded) {
            state.expanded - senseIndex
        } else {
            state.expanded + senseIndex
        }
        return classify(state.headword, state.blocks, next, capped = false)
    }

    /**
     * 全展开：非展示态拒绝；义项数不超软截断则全部铺开，超软截断只铺开前
     * [SenseExpandLimits.EXPAND_ALL_CAP] 个并标截断，不静默丢义项。
     */
    private fun onExpandAll(state: SenseExpandState): SenseExpandState {
        if (!isDisplayable(state)) return state
        val blocks = state.blocks
        if (blocks.size <= SenseExpandLimits.EXPAND_ALL_CAP) {
            return SenseExpandState.FullyExpanded(state.headword, blocks)
        }
        val cappedExpanded = blocks.indices.take(SenseExpandLimits.EXPAND_ALL_CAP).toSet()
        return SenseExpandState.PartiallyExpanded(
            headword = state.headword,
            blocks = blocks,
            expanded = cappedExpanded,
            capped = true,
        )
    }

    /** 全折叠：非展示态拒绝；清空已展开集，义项块清单保留。 */
    private fun onCollapseAll(state: SenseExpandState): SenseExpandState {
        if (!isDisplayable(state)) return state
        return SenseExpandState.AllCollapsed(state.headword, state.blocks)
    }

    /** 失败回包：落失败态，保留当前词面与已携义项块；失败态不参与展开迁移。 */
    private fun onLoadFailed(
        state: SenseExpandState,
        event: SenseExpandEvent.LoadFailed,
    ): SenseExpandState = SenseExpandState.Failed(
        headword = state.headword,
        blocks = state.blocks,
        failureCode = event.failureCode,
        reason = event.reason,
    )

    /**
     * 按已展开集归类目标态：空集 → 全部折叠；覆盖全集 → 全部展开；其余 → 部分展开。
     * `capped` 仅由全展开软截断置真，手动逐块迁移复位为假。
     */
    private fun classify(
        headword: String,
        blocks: List<SenseBlock>,
        expanded: Set<Int>,
        capped: Boolean,
    ): SenseExpandState = when {
        expanded.isEmpty() -> SenseExpandState.AllCollapsed(headword, blocks)
        expanded.size == blocks.size -> SenseExpandState.FullyExpanded(headword, blocks)
        else -> SenseExpandState.PartiallyExpanded(headword, blocks, expanded, capped)
    }

    /**
     * 是否为可参与展开 / 折叠迁移的展示态：空闲、空义项、超量拒绝、失败均不可展开，
     * 其上的展开类事件被显式拒绝并保留原态。
     */
    private fun isDisplayable(state: SenseExpandState): Boolean = when (state) {
        is SenseExpandState.AllCollapsed,
        is SenseExpandState.PartiallyExpanded,
        is SenseExpandState.FullyExpanded -> true
        else -> false
    }
}
