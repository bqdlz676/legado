package io.legado.app.ui.annotate

/**
 * WB295 · 批注列表单选 / 多选互斥判定归约器（纯函数，普通 JVM 单测可直接驱动）。
 *
 * 规则口径：
 *  - 单选取替：[AnnotationSelectionEvent.Select] 在单选模式下以新 id 替换既有选择，
 *    既有成员被清出选择集；多选模式下加入成员集，既有成员保留不清；
 *  - 模式切换：[AnnotationSelectionEvent.EnterMode] 经 [AnnotationSelectionMode.fromCode]
 *    解析；进入单选清除既有选择，进入多选保留既有选择；同模式幂等保持；识别码空白 / 未识别落
 *    [AnnotationSelectionRejectReason.INVALID_MODE]，不就近取相邻模式兜底；
 *  - 全选 / 反选：[AnnotationSelectionEvent.SelectAll] / [AnnotationSelectionEvent.Invert]
 *    以条目全集为基准；全集为空落 [AnnotationSelectionRejectReason.EMPTY_UNIVERSE]；
 *    单选模式下批量结果按字典序确定性保留首条，维持单选选择集大小恒 ≤1 的不变量；
 *  - 删除移出：[AnnotationSelectionEvent.RemoveDeleted] 从全集与选择集一并剪除所列标识；
 *    已不在全集内的标识按集合差集确定处理，不判未知；剪除后选择集为空仍落活跃态空集，不拒绝；
 *  - 上限：多选成员集条数超过 [AnnotationSelectionLimits.MAX_SELECTION_SIZE] 整案拒绝、
 *    不截断后段；
 *  - 拒绝：id 不存在 / 空白、重复选中、未选中取消、模式非法、全集空批量、超上限，一律返回
 *    [AnnotationSelectionState.Rejected] 并携带原因码与可读短句，不静默降级；
 *  - 确定性：同输入两次归约结果逐字段一致；无 IO、无 clock、无协程、无随机，入参状态不改写。
 *
 * 〔纯净度承诺〕纯 Kotlin：不接 ViewModel / Adapter 实例、不碰平台类型；本件不 import
 * `android.*` / `androidx.*`，同包类型直接引用。非法迁移不抛业务异常，落拒绝态。
 */
object AnnotationSelectionResolver {

    /** 初始态：单选模式，条目全集与选择集均为空。 */
    fun initial(): AnnotationSelectionState = AnnotationSelectionState.Active(
        mode = AnnotationSelectionMode.SINGLE,
        items = emptyList<String>(),
        selected = emptySet<String>(),
    )

    /**
     * 纯函数归并：(当前态, 事件) → 下一态。
     *
     * 拒绝态幂等吸收后续事件，不再进入迁移分支；活跃态按事件分流，前序校验命中即落对应拒绝分支。
     */
    fun reduce(
        state: AnnotationSelectionState,
        event: AnnotationSelectionEvent,
    ): AnnotationSelectionState {
        if (state is AnnotationSelectionState.Rejected) {
            return state
        }
        val active = state as AnnotationSelectionState.Active
        return when (event) {
            is AnnotationSelectionEvent.LoadItems -> onLoadItems(active, event.ids)
            is AnnotationSelectionEvent.EnterMode -> onEnterMode(active, event.code)
            is AnnotationSelectionEvent.Select -> onSelect(active, event.id)
            is AnnotationSelectionEvent.Deselect -> onDeselect(active, event.id)
            is AnnotationSelectionEvent.Toggle -> onToggle(active, event.id)
            AnnotationSelectionEvent.SelectAll -> onSelectAll(active)
            AnnotationSelectionEvent.Invert -> onInvert(active)
            is AnnotationSelectionEvent.RemoveDeleted -> onRemoveDeleted(active, event.ids)
        }
    }

    /**
     * 顺序归约一串事件：被拒绝的事件落拒绝态，继续喂后续事件；空序列原样返回 [initial]。
     */
    fun reduceAll(
        initial: AnnotationSelectionState,
        events: List<AnnotationSelectionEvent>,
    ): AnnotationSelectionState {
        var current = initial
        for (event in events) {
            current = reduce(current, event)
        }
        return current
    }

    // ── 事件分流 ──

    /** 载入全集：去重定序；既有选择集中不在新全集内的标识被确定剪除；空白标识拒绝。 */
    private fun onLoadItems(
        active: AnnotationSelectionState.Active,
        ids: List<String>,
    ): AnnotationSelectionState {
        val trimmed = ids.map { it.trim() }
        val blankIndex = trimmed.indexOfFirst { it.isEmpty() }
        if (blankIndex >= 0) {
            return reject(
                active,
                AnnotationSelectionRejectReason.UNKNOWN_ID,
                "载入全集第 $blankIndex 条标识为空白，不夹取默认条目",
            )
        }
        val universe = trimmed.distinct().sorted()
        val kept = active.selected.intersect(universe).sorted().toSet()
        return active.copy(items = universe, selected = kept)
    }

    /** 模式切换：非法识别码拒绝；进入单选清空选择集，进入多选保留选择集；同模式幂等。 */
    private fun onEnterMode(
        active: AnnotationSelectionState.Active,
        code: String,
    ): AnnotationSelectionState {
        val mode = AnnotationSelectionMode.fromCode(code)
            ?: return reject(
                active,
                AnnotationSelectionRejectReason.INVALID_MODE,
                "模式识别码「$code」空白或不在封闭合法集（single / multi），不就近取相邻模式兜底",
            )
        if (mode == active.mode) {
            return active
        }
        val nextSelected = if (mode == AnnotationSelectionMode.SINGLE) {
            emptySet<String>()
        } else {
            active.selected
        }
        return active.copy(mode = mode, selected = nextSelected)
    }

    /** 选中：单选替换既有选择；多选加入成员集；未知 / 空白 / 重复 / 超上限分别拒绝。 */
    private fun onSelect(
        active: AnnotationSelectionState.Active,
        rawId: String,
    ): AnnotationSelectionState {
        val id = rawId.trim()
        if (id.isEmpty() || id !in active.items) {
            return reject(
                active,
                AnnotationSelectionRejectReason.UNKNOWN_ID,
                "选中标识「$rawId」不在当前条目全集内",
            )
        }
        if (id in active.selected) {
            return reject(
                active,
                AnnotationSelectionRejectReason.DUPLICATE_SELECTION,
                "标识「$id」已在选择集中，重复选中整案拒绝，不静默转为取消",
            )
        }
        if (active.mode == AnnotationSelectionMode.SINGLE) {
            return active.copy(selected = setOf(id))
        }
        if (active.selectedCount + 1 > AnnotationSelectionLimits.MAX_SELECTION_SIZE) {
            return reject(
                active,
                AnnotationSelectionRejectReason.OVER_LIMIT,
                "选择集 ${active.selectedCount + 1} 条超过上限 " +
                    "${AnnotationSelectionLimits.MAX_SELECTION_SIZE} 条，整案拒绝、不截断后段",
            )
        }
        return active.copy(selected = (active.selected + id).toSet())
    }

    /** 取消选中：全集外标识拒绝未知；全集内但未选中拒绝缺席；其余成员集剪除。 */
    private fun onDeselect(
        active: AnnotationSelectionState.Active,
        rawId: String,
    ): AnnotationSelectionState {
        val id = rawId.trim()
        if (id.isEmpty() || id !in active.items) {
            return reject(
                active,
                AnnotationSelectionRejectReason.UNKNOWN_ID,
                "取消选中标识「$rawId」不在当前条目全集内",
            )
        }
        if (id !in active.selected) {
            return reject(
                active,
                AnnotationSelectionRejectReason.ABSENT_SELECTION,
                "标识「$id」本就不在选择集内，不做静默无操作兜底",
            )
        }
        return active.copy(selected = active.selected - id)
    }

    /** 翻转：已选则取消，未选则选中；多选分支复用重复与上限校验口径。 */
    private fun onToggle(
        active: AnnotationSelectionState.Active,
        rawId: String,
    ): AnnotationSelectionState {
        val id = rawId.trim()
        if (id.isEmpty() || id !in active.items) {
            return reject(
                active,
                AnnotationSelectionRejectReason.UNKNOWN_ID,
                "翻转标识「$rawId」不在当前条目全集内",
            )
        }
        if (id in active.selected) {
            return active.copy(selected = active.selected - id)
        }
        if (active.mode == AnnotationSelectionMode.SINGLE) {
            return active.copy(selected = setOf(id))
        }
        if (active.selectedCount + 1 > AnnotationSelectionLimits.MAX_SELECTION_SIZE) {
            return reject(
                active,
                AnnotationSelectionRejectReason.OVER_LIMIT,
                "选择集 ${active.selectedCount + 1} 条超过上限 " +
                    "${AnnotationSelectionLimits.MAX_SELECTION_SIZE} 条，整案拒绝、不截断后段",
            )
        }
        return active.copy(selected = (active.selected + id).toSet())
    }

    /** 全选：空全集拒绝；多选纳入全集；单选按字典序保留首条以维持 ≤1 不变量。 */
    private fun onSelectAll(active: AnnotationSelectionState.Active): AnnotationSelectionState {
        if (active.items.isEmpty()) {
            return reject(
                active,
                AnnotationSelectionRejectReason.EMPTY_UNIVERSE,
                "条目全集为空，全选无对象可纳入，不按空默认选集兜底",
            )
        }
        if (active.mode == AnnotationSelectionMode.MULTI) {
            if (active.items.size > AnnotationSelectionLimits.MAX_SELECTION_SIZE) {
                return reject(
                    active,
                    AnnotationSelectionRejectReason.OVER_LIMIT,
                    "全集 ${active.items.size} 条超过上限 " +
                        "${AnnotationSelectionLimits.MAX_SELECTION_SIZE} 条，整案拒绝、不截断后段",
                )
            }
            return active.copy(selected = active.items.toSet())
        }
        return active.copy(selected = setOf(active.items.sorted().first()))
    }

    /** 反选：空全集拒绝；多选取全集差集；单选在差集非空时保留字典序首条，否则清空。 */
    private fun onInvert(active: AnnotationSelectionState.Active): AnnotationSelectionState {
        if (active.items.isEmpty()) {
            return reject(
                active,
                AnnotationSelectionRejectReason.EMPTY_UNIVERSE,
                "条目全集为空，反选无对象可翻转，不按空默认选集兜底",
            )
        }
        val complement = active.items.sorted().filter { it !in active.selected }
        if (active.mode == AnnotationSelectionMode.MULTI) {
            if (complement.size > AnnotationSelectionLimits.MAX_SELECTION_SIZE) {
                return reject(
                    active,
                    AnnotationSelectionRejectReason.OVER_LIMIT,
                    "反选结果 ${complement.size} 条超过上限 " +
                        "${AnnotationSelectionLimits.MAX_SELECTION_SIZE} 条，整案拒绝、不截断后段",
                )
            }
            return active.copy(selected = complement.toSet())
        }
        val nextSelected = if (complement.isEmpty()) {
            emptySet<String>()
        } else {
            setOf(complement.first())
        }
        return active.copy(selected = nextSelected)
    }

    /** 删除移出：全集与选择集一并剪除；未在册标识按差集处理；删空仍落活跃态空集。 */
    private fun onRemoveDeleted(
        active: AnnotationSelectionState.Active,
        rawIds: List<String>,
    ): AnnotationSelectionState {
        val removed = rawIds.map { it.trim() }.filterNot { it.isEmpty() }.toSet()
        val keptItems = active.items.filter { it !in removed }
        val keptSelected = active.selected.filter { it !in removed }.toSet()
        return active.copy(items = keptItems, selected = keptSelected)
    }

    /** 统一拒绝态构造：携带原因码与可读短句；不回退默认模式 / 默认选集。 */
    private fun reject(
        active: AnnotationSelectionState.Active,
        reason: AnnotationSelectionRejectReason,
        message: String,
    ): AnnotationSelectionState.Rejected = AnnotationSelectionState.Rejected(
        reason = reason,
        message = message,
    )
}
