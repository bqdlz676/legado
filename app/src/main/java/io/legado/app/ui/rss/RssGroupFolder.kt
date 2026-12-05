package io.legado.app.ui.rss

/**
 * RSS 订阅分组折叠 / 展开迁移纯函数（[RssGroupFoldEvent] 六类事件 → 下一个 [RssGroupFoldState]）。
 *
 * 为什么存在：把「单击切换单组 / 显式折叠 / 显式展开 / 一键全展开 / 一键全折叠 / 分组登记」的
 * 迁移规则从 ViewModel 抽成无状态纯函数：同一 `(state, event)` 两次调用结论逐字段一致；不联网、
 * 不读时钟、不持有可变状态，可在纯 JVM 单测里逐分支推演。状态不可变，每次迁移产出新状态，不改入参。
 *
 * 〔迁移口径〕
 * - 单击切换：折叠者展开、展开者折叠；重复切换两次回到原态，幂等；
 * - 显式折叠：已折叠再折叠按重复折叠请求拒收；显式展开：已展开再展开幂等无操作；
 * - 一键全展开 / 全折叠：已知组集合不变，只改折叠记忆；
 * - 分组登记：新组按默认展开标记落位，既有组折叠记忆按组键稳定保留，不随新增复位；
 * - 默认展开集与显式状态合并：首帧时，持久化折叠集优先于默认展开标记；
 * - 空分组集合法：已知组为空落全折叠空集合，不造 null / 空白壳；
 * - 字典序稳定：对外输出的组键集一律按字典序排序，结果不依赖输入 Set 的 hash 序。
 *
 * 〔边界口径〕未知组键 / 空白键 / 重复折叠显式落 [RssGroupFoldState.Rejected]，不静默忽略；
 * 拒绝态保留拒绝前快照，后续事件从该快照继续迁移。全程不返回 null、不默认值兜底。
 *
 * 〔不可变承诺〕输入集合不被改写；所有进入状态的集合都经 `toSet()` 快照复制；无 IO、无 clock、
 * 无随机、无可变全局。
 */
object RssGroupFolder {

    /**
     * 首帧状态：按分组默认展开标记与持久化折叠集合并落位。
     *
     * 合并口径：组键在 [persistedCollapsed] 中一律折叠（显式状态优先）；否则按
     * [RssFoldGroup.defaultExpanded] 决定首帧折 / 展；空分组集落全折叠空集合。
     *
     * @param groups 起始分组快照表；空白组键显式拒收
     * @param persistedCollapsed 上层持久化下来的折叠组键集（快照副本，不被改写）
     * @return 首帧状态；入参含空白键时落 [RssGroupFoldState.Rejected]
     */
    fun initial(
        groups: List<RssFoldGroup>,
        persistedCollapsed: Set<String> = emptySet(),
    ): RssGroupFoldState {
        groups.firstOrNull { it.key.isBlank() }?.let { blank ->
            return RssGroupFoldState.Rejected(
                reason = RssFoldRejectReason.BLANK_GROUP_KEY,
                groupKey = blank.key,
                detail = "首帧分组键为空白，拒绝登记分组",
                previous = null,
            )
        }
        val known = groups.map { it.key }.toSet()
        val persisted = persistedCollapsed.toSet().intersect(known)
        val collapsed = groups.filter { group ->
            group.key in persisted || !group.defaultExpanded
        }.map { it.key }.toSet()
        return derive(known, collapsed)
    }

    /**
     * 迁移主入口：当前状态 + 事件 → 下一个状态（纯函数，不改写入参）。
     *
     * 拒绝态收到后续事件时，先回取其上一次可信记忆再迁移；无可信记忆时按空记忆处理，
     * 不把拒绝结论带进新结论。
     */
    fun reduce(state: RssGroupFoldState, event: RssGroupFoldEvent): RssGroupFoldState = when (event) {
        is RssGroupFoldEvent.ToggleGroup -> toggle(state, event.key)
        is RssGroupFoldEvent.CollapseGroup -> collapse(state, event.key)
        is RssGroupFoldEvent.ExpandGroup -> expand(state, event.key)
        RssGroupFoldEvent.ExpandAll -> {
            val memory = memoryOf(state)
            derive(memory.known, emptySet())
        }
        RssGroupFoldEvent.CollapseAll -> {
            val memory = memoryOf(state)
            derive(memory.known, memory.known)
        }
        is RssGroupFoldEvent.GroupAdded -> addGroup(state, event)
    }

    /** 内部记忆记录：已知组键全集 + 当前折叠组键集合；仅 reducer 内部流转，不对外暴露。 */
    private data class FoldMemory(val known: Set<String>, val collapsed: Set<String>)

    /** 从任意状态回取可信记忆；拒绝态回退其 previous，无可信记忆落空记忆。 */
    private fun memoryOf(state: RssGroupFoldState): FoldMemory = when (state) {
        is RssGroupFoldState.AllExpanded -> FoldMemory(state.knownKeys, emptySet())
        is RssGroupFoldState.AllCollapsed -> FoldMemory(state.knownKeys, state.knownKeys)
        is RssGroupFoldState.Collapsed -> FoldMemory(state.knownKeys, state.collapsedKeys)
        is RssGroupFoldState.Expanded -> FoldMemory(state.knownKeys, state.knownKeys - state.expandedKeys)
        is RssGroupFoldState.Rejected -> memoryOf(state.previous ?: RssGroupFoldState.AllCollapsed(emptySet()))
    }

    /**
     * 单击切换单组：折叠者展开、展开者折叠；未知键、空白键显式拒收。
     * 重复切换幂等：连切两次回到原态，记忆逐位不变。
     */
    private fun toggle(state: RssGroupFoldState, key: String): RssGroupFoldState {
        val reject = validateKey(state, key)
        if (reject != null) return reject
        val memory = memoryOf(state)
        val nextCollapsed = if (key in memory.collapsed) {
            memory.collapsed - key
        } else {
            memory.collapsed + key
        }
        return derive(memory.known, nextCollapsed)
    }

    /**
     * 显式折叠：合法目标加入折叠集；已折叠再折叠按 [RssFoldRejectReason.REPEATED_COLLAPSE]
     * 拒收，状态回滚到拒绝前快照；重复拒收本身幂等，previous 不变。
     */
    private fun collapse(state: RssGroupFoldState, key: String): RssGroupFoldState {
        val reject = validateKey(state, key)
        if (reject != null) return reject
        val memory = memoryOf(state)
        if (key in memory.collapsed) {
            // 重复拒收幂等：previous 恒为拒绝前的可信快照；若当前态本身已是拒绝态，
            // 回退其携带的快照，不把拒绝态自身链式挂进 previous。
            val snapshot = (state as? RssGroupFoldState.Rejected)?.previous ?: state
            return RssGroupFoldState.Rejected(
                reason = RssFoldRejectReason.REPEATED_COLLAPSE,
                groupKey = key,
                detail = "组键「$key」已处于折叠态，拒绝重复折叠请求",
                previous = snapshot,
            )
        }
        return derive(memory.known, memory.collapsed + key)
    }

    /** 显式展开：合法目标移出折叠集；已展开再展开幂等无操作，状态逐位不变。 */
    private fun expand(state: RssGroupFoldState, key: String): RssGroupFoldState {
        val reject = validateKey(state, key)
        if (reject != null) return reject
        val memory = memoryOf(state)
        return derive(memory.known, memory.collapsed - key)
    }

    /**
     * 登记新分组：空白键拒收；重复登记幂等不改动记忆；新组默认展开则不入折叠集，
     * 默认折叠则入折叠集；既有组的折叠选择一律保留。
     */
    private fun addGroup(state: RssGroupFoldState, event: RssGroupFoldEvent.GroupAdded): RssGroupFoldState {
        if (event.key.isBlank()) {
            return RssGroupFoldState.Rejected(
                reason = RssFoldRejectReason.BLANK_GROUP_KEY,
                groupKey = event.key,
                detail = "分组键为空白，拒绝登记分组",
                previous = state,
            )
        }
        val memory = memoryOf(state)
        if (event.key in memory.known) {
            return derive(memory.known, memory.collapsed)
        }
        val nextKnown = memory.known + event.key
        val nextCollapsed = if (event.defaultExpanded) {
            memory.collapsed
        } else {
            memory.collapsed + event.key
        }
        return derive(nextKnown, nextCollapsed)
    }

    /** 组键入口校验：空白键、未知键显式拒收并携带组键；合法返回 null。 */
    private fun validateKey(state: RssGroupFoldState, key: String): RssGroupFoldState.Rejected? {
        if (key.isBlank()) {
            return RssGroupFoldState.Rejected(
                reason = RssFoldRejectReason.BLANK_GROUP_KEY,
                groupKey = key,
                detail = "组键为空白，拒绝折叠 / 展开操作",
                previous = state,
            )
        }
        val memory = memoryOf(state)
        if (key !in memory.known) {
            return RssGroupFoldState.Rejected(
                reason = RssFoldRejectReason.UNKNOWN_GROUP_KEY,
                groupKey = key,
                detail = "组键「$key」不在当前已知组集合内，拒绝折叠 / 展开操作",
                previous = state,
            )
        }
        return null
    }

    /**
     * 由已知集与折叠集派生对外状态：空集落全折叠空壳；全折落 [RssGroupFoldState.AllCollapsed]；
     * 无折叠落 [RssGroupFoldState.AllExpanded]；部分落 [RssGroupFoldState.Collapsed]。
     * 进入派生的折叠集必为已知集子集（各迁移路径维护该不变量），不做静默裁剪。
     */
    private fun derive(known: Set<String>, collapsed: Set<String>): RssGroupFoldState {
        return when {
            known.isEmpty() -> RssGroupFoldState.AllCollapsed(emptySet())
            collapsed.isEmpty() -> RssGroupFoldState.AllExpanded(known)
            collapsed.size == known.size -> RssGroupFoldState.AllCollapsed(known)
            else -> RssGroupFoldState.Collapsed(known, collapsed)
        }
    }

    /** 折叠组键集稳定输出：按组键字典序升序列出，结果不依赖输入 Set 的 hash 序。 */
    fun sortedCollapsedKeys(state: RssGroupFoldState): List<String> =
        collapsedKeysOf(state).sorted()

    /** 已知组键全集稳定输出：按组键字典序升序列出，结果不依赖输入 Set 的 hash 序。 */
    fun sortedKnownKeys(state: RssGroupFoldState): List<String> =
        memoryOf(state).known.sorted()

    /** 组是否处于展开态；未知键返回 false，不抛异常、不静默建档。 */
    fun isExpanded(state: RssGroupFoldState, key: String): Boolean {
        val memory = memoryOf(state)
        return key in memory.known && key !in memory.collapsed
    }

    /**
     * 投影到已展开键视图：与当前态等价，仅携带口径换成已展开组键集；拒绝态回退其 previous 投影。
     *
     * @return 已展开键视图；首帧前无可信记忆时已知集 / 展开集均为空
     */
    fun expandedView(state: RssGroupFoldState): RssGroupFoldState.Expanded = when (state) {
        is RssGroupFoldState.AllExpanded -> RssGroupFoldState.Expanded(state.knownKeys, state.knownKeys)
        is RssGroupFoldState.AllCollapsed -> RssGroupFoldState.Expanded(state.knownKeys, emptySet())
        is RssGroupFoldState.Expanded -> state
        is RssGroupFoldState.Collapsed ->
            RssGroupFoldState.Expanded(state.knownKeys, state.knownKeys - state.collapsedKeys)
        is RssGroupFoldState.Rejected -> expandedView(state.previous ?: RssGroupFoldState.AllCollapsed(emptySet()))
    }

    /**
     * 投影到已折叠键视图：与当前态等价，仅携带口径换成已折叠组键集；拒绝态回退其 previous 投影。
     *
     * @return 已折叠键视图；首帧前无可信记忆时已知集 / 折叠集均为空
     */
    fun collapsedView(state: RssGroupFoldState): RssGroupFoldState.Collapsed = when (state) {
        is RssGroupFoldState.AllExpanded -> RssGroupFoldState.Collapsed(state.knownKeys, emptySet())
        is RssGroupFoldState.AllCollapsed -> RssGroupFoldState.Collapsed(state.knownKeys, state.knownKeys)
        is RssGroupFoldState.Collapsed -> state
        is RssGroupFoldState.Expanded ->
            RssGroupFoldState.Collapsed(state.knownKeys, state.knownKeys - state.expandedKeys)
        is RssGroupFoldState.Rejected ->
            collapsedView(state.previous ?: RssGroupFoldState.AllCollapsed(emptySet()))
    }

    /** 取当前折叠键集（快照）；拒绝态回退其 previous 的折叠集。 */
    private fun collapsedKeysOf(state: RssGroupFoldState): Set<String> = memoryOf(state).collapsed
}
