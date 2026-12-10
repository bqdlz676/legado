package io.legado.app.core.shelf

/**
 * 书架分组折叠迁移器（纯函数，归功能侧 core）。
 *
 * 〔职责〕把 [ShelfGroupFoldEvent] 逐项迁移到下一个 [ShelfGroupFoldState]：
 * 单组折叠 / 展开、全折叠 / 全展开、分组键增删；折叠记忆按组键稳定保留——
 * 删组只摘除该组记忆，其余组的折叠 / 展开选择不复位；新登记组默认展开。
 *
 * 〔为什么归 core〕迁移规则是零 android / 零 ui 依赖的纯 JVM 规则，与
 * [ShelfReducer] 同类，可在纯 JVM 下单测；视觉侧只发事件、不就地改状态。
 *
 * 〔边界口径〕未知组键 / 空白键显式落 [ShelfGroupFoldState.Rejected]，不静默忽略；
 * 深度越界落 [ShelfGroupFoldState.DepthRejected]；记忆与已知键不一致落
 * [ShelfGroupFoldState.Failed]；全程不返回 null、不默认值兜底。
 *
 * 〔不可变承诺〕输入集合不被改写；所有进入状态的集合都经 `toSet()` 快照复制，
 * 同一输入多次迁移结果逐位一致；无 IO、无 clock、无随机、无可变全局。
 */
object ShelfGroupFolder {

    /**
     * 分组层级深度上限：根组记 0、一层嵌套记 1……超过本深度的登记请求拒收。
     *
     * 〔W21 兜底〕规格 `docs/落文-规格切片/切片-10-书架页.md` 全文为竖排卡片排布与
     * 已读 / 未读进度口径，未给分组层级深度；兜底取 3：当前书架分组只有状态 / 作者 /
     * 标签单层口径（见 [ShelfGroupPolicy]），预留两级嵌套余量，再深即视为异常树，
     * 拒收防止纯规则被深树拖垮。规格补深度口径后，以规格为准并回填本锚行。
     */
    const val MAX_GROUP_DEPTH: Int = 3

    /**
     * 首帧状态：已登记组键默认全部展开。
     *
     * @param knownKeys 起始已知组键；空集合落空集全展开态，不造 null / 空白壳
     * @return 全展开态，组键集合为入参快照副本
     */
    fun initial(knownKeys: Set<String> = emptySet()): ShelfGroupFoldState {
        val known = knownKeys.toSet()
        return if (known.isEmpty()) {
            ShelfGroupFoldState.AllExpanded(emptySet())
        } else {
            ShelfGroupFoldState.AllExpanded(known)
        }
    }

    /**
     * 迁移主入口：当前状态 + 事件 → 下一个状态（纯函数，不改写入参）。
     *
     * 拒绝 / 失败态收到后续事件时，先回取其上一次可信记忆再迁移；失败态无可信记忆时
     * 按空记忆处理，不把失败结论带进新结论。
     */
    fun reduce(state: ShelfGroupFoldState, event: ShelfGroupFoldEvent): ShelfGroupFoldState {
        val memory = memoryOf(state)
        return when (event) {
            is ShelfGroupFoldEvent.GroupAdded -> addGroup(state, memory, event.key, event.depth)
            is ShelfGroupFoldEvent.GroupRemoved -> removeGroup(memory, event.key)
            is ShelfGroupFoldEvent.CollapseGroup -> toggleOne(state, memory, event.key, collapse = true)
            is ShelfGroupFoldEvent.ExpandGroup -> toggleOne(state, memory, event.key, collapse = false)
            ShelfGroupFoldEvent.ExpandAll -> derive(memory.known, emptySet())
            ShelfGroupFoldEvent.CollapseAll -> collapseAll(memory.known)
        }
    }

    /** 全折叠：已知组非空落 AllCollapsed；空集不落全折叠空壳，仍回全展开空态。 */
    private fun collapseAll(known: Set<String>): ShelfGroupFoldState {
        if (known.isEmpty()) return ShelfGroupFoldState.AllExpanded(emptySet())
        return ShelfGroupFoldState.AllCollapsed(known)
    }

    /** 内部记忆记录：已知组键全集 + 当前折叠组键集合；仅 reducer 内部流转，不对外暴露。 */
    private data class FoldMemory(val known: Set<String>, val collapsed: Set<String>)

    /** 从任意状态回取可信记忆；拒绝态回退其 previous，失败态无可信记忆落空。 */
    private fun memoryOf(state: ShelfGroupFoldState): FoldMemory = when (state) {
        is ShelfGroupFoldState.AllExpanded -> FoldMemory(state.groupKeys, emptySet())
        is ShelfGroupFoldState.PartiallyCollapsed -> FoldMemory(state.groupKeys, state.collapsedKeys)
        is ShelfGroupFoldState.AllCollapsed -> FoldMemory(state.groupKeys, state.groupKeys)
        is ShelfGroupFoldState.DepthRejected -> memoryOf(state.previous ?: ShelfGroupFoldState.AllExpanded(emptySet()))
        is ShelfGroupFoldState.Rejected -> memoryOf(state.previous ?: ShelfGroupFoldState.AllExpanded(emptySet()))
        is ShelfGroupFoldState.Failed -> FoldMemory(emptySet(), emptySet())
    }

    /**
     * 登记新组：空白键拒收；深度越界落超深拒绝；重复登记幂等不改动记忆；
     * 新组默认展开，不继承任何既有组的折叠选择。
     */
    private fun addGroup(
        state: ShelfGroupFoldState,
        memory: FoldMemory,
        key: String,
        depth: Int,
    ): ShelfGroupFoldState {
        if (key.isBlank()) {
            return ShelfGroupFoldState.Rejected(
                reason = FoldRejectReason.BLANK_GROUP_KEY,
                detail = "组键为空白，拒绝登记分组",
                previous = state,
            )
        }
        if (depth < 0 || depth > MAX_GROUP_DEPTH) {
            return ShelfGroupFoldState.DepthRejected(
                depth = depth,
                maxDepth = MAX_GROUP_DEPTH,
                reason = FoldRejectReason.DEPTH_EXCEEDED,
                previous = state,
            )
        }
        if (key in memory.known) return derive(memory.known, memory.collapsed)
        return derive(memory.known + key, memory.collapsed)
    }

    /** 摘除组：未知 / 空白键幂等原样返回；删组同时摘除其折叠记忆，其余组记忆保留。 */
    private fun removeGroup(memory: FoldMemory, key: String): ShelfGroupFoldState {
        if (key.isBlank() || key !in memory.known) return derive(memory.known, memory.collapsed)
        return derive(memory.known - key, memory.collapsed - key)
    }

    /**
     * 单组折叠 / 展开：未知键、空白键显式拒收；合法目标在折叠集合内加入 / 移除后重新派生态。
     * 重复折叠同一组、重复展开同一组均幂等，状态逐位不变。
     */
    private fun toggleOne(
        state: ShelfGroupFoldState,
        memory: FoldMemory,
        key: String,
        collapse: Boolean,
    ): ShelfGroupFoldState {
        if (key.isBlank()) {
            return ShelfGroupFoldState.Rejected(
                reason = FoldRejectReason.BLANK_GROUP_KEY,
                detail = "组键为空白，拒绝折叠操作",
                previous = state,
            )
        }
        if (key !in memory.known) {
            return ShelfGroupFoldState.Rejected(
                reason = FoldRejectReason.UNKNOWN_GROUP_KEY,
                detail = "组键「$key」不在当前已知组集合内，拒绝折叠操作",
                previous = state,
            )
        }
        val nextCollapsed = if (collapse) memory.collapsed + key else memory.collapsed - key
        return derive(memory.known, nextCollapsed)
    }

    /**
     * 由已知集与折叠集派生对外状态：空集落全展开空壳；全折落 [AllCollapsed]；
     * 部分落 [PartiallyCollapsed]；折叠记忆含未知键属不变量失守，落 [Failed] 而非静默裁剪。
     */
    private fun derive(known: Set<String>, collapsed: Set<String>): ShelfGroupFoldState {
        val stray = collapsed - known
        if (stray.isNotEmpty()) {
            return ShelfGroupFoldState.Failed(
                reason = FoldFailureReason.STATE_CORRUPT,
                message = "折叠记忆含未知组键：${stray.joinToString(", ")}",
            )
        }
        return when {
            known.isEmpty() -> ShelfGroupFoldState.AllExpanded(emptySet())
            collapsed.isEmpty() -> ShelfGroupFoldState.AllExpanded(known)
            else -> ShelfGroupFoldState.PartiallyCollapsed(known, collapsed)
        }
    }
}
