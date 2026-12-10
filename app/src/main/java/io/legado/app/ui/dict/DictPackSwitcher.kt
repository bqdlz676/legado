package io.legado.app.ui.dict

/**
 * 词典包启用与优先级切换的纯函数迁移器（[DictPackState] 四态 × [DictPackEvent] 五类）。
 *
 * 为什么存在：把「整轮配置 → 逐个启停 → 全停用降级 → 并列冲突留痕」的迁移规则从 ViewModel 抽成
 * 无状态纯函数：同一 `(状态, 花名册, 事件)` 两次调用结论逐字段一致；不联网、不读时钟、不持有可变
 * 状态，可在单测里逐分支推演。校验未过显式拒绝（带原因），全停用进降级态保留原最高优先级一个，
 * 不抛异常、不静默出空。
 *
 * 〔迁移口径〕
 * - 整轮配置：先校验 id 唯一 / 名称非空 / 启用数不超上限；启用集为空进降级态，自动保留最高优先级一个；
 * - 启停单个包：以全量花名册 roster 为参照重算；已启用再启用、已停用再停用幂等无操作；花名册中
 *   不存在的 id 视为无操作，原样保留当前态；
 * - 排序稳定：优先级升序（小者优先），同优先级按 id 字典序兜底，并列回报 [DictPackPriorityConflict]；
 * - 不依赖 hash 序：比较全部走显式 `compareBy`，输出序只由 priority 与 id 决定。
 *
 * 〔分工〕本件只算启用态与排序，不解析词库、不碰查询结果；跨词典候选合并归 core 侧 `DictCandidateMerger`。
 */
object DictPackSwitcher {

    /**
     * 整轮配置入口：纯函数，按 [packs] 重算启用态。
     *
     * @param packs 全量词典包条目（含已停用）
     * @return 重算后的 [DictPackState]；校验未过返回 [DictPackState.Rejected]
     */
    fun configure(packs: List<DictPackEntry>): DictPackState =
        resolve(roster = packs, priorEnabled = emptyList())

    /**
     * 翻转指定包启停态：已启用则停用，已停用则启用。
     *
     * @param state 当前状态
     * @param roster 全量花名册（含已停用包）
     * @param id 待翻转包 id
     * @return 迁移后的状态；id 不存在时原样返回当前态
     */
    fun toggle(state: DictPackState, roster: List<DictPackEntry>, id: String): DictPackState {
        val target = roster.firstOrNull { it.id == id } ?: return state
        return if (target.enabled) disable(state, roster, id) else enable(state, roster, id)
    }

    /**
     * 启用指定包：已启用幂等无操作；启用数达上限拒绝；花名册校验未过按校验原因拒绝。
     *
     * @param state 当前状态
     * @param roster 全量花名册（含已停用包）
     * @param id 待启用包 id
     * @return 迁移后的状态；超上限或校验未过返回 [DictPackState.Rejected]
     */
    fun enable(state: DictPackState, roster: List<DictPackEntry>, id: String): DictPackState {
        validate(roster)?.let { return it }
        val target = roster.firstOrNull { it.id == id } ?: return state
        val priorEnabled = enabledOf(state)
        // 幂等参照当前状态启用集，不抄花名册静态启停位（停用后花名册位可能滞后）。
        if (priorEnabled.any { it.id == id }) return state
        if (priorEnabled.size >= DictPackLimits.MAX_ENABLED_PACKS) {
            return rejected(
                reason = DictPackRejectReason.OVER_CAP,
                message = "启用数 ${priorEnabled.size} 已达上限 ${DictPackLimits.MAX_ENABLED_PACKS}，id=$id 不再启用",
                roster = roster,
            )
        }
        val currentEnabledIds = priorEnabled.map { it.id }.toSet()
        val next = roster.map { entry ->
            when (entry.id) {
                id -> entry.copy(enabled = true)
                else -> entry.copy(enabled = entry.id in currentEnabledIds)
            }
        }
        return resolve(roster = next, priorEnabled = priorEnabled)
    }

    /**
     * 停用指定包：已停用幂等无操作；停用后启用集为空进降级态，保留原最高优先级包。
     *
     * @param state 当前状态
     * @param roster 全量花名册（含已停用包）
     * @param id 待停用包 id
     * @return 迁移后的状态；校验未过返回 [DictPackState.Rejected]
     */
    fun disable(state: DictPackState, roster: List<DictPackEntry>, id: String): DictPackState {
        validate(roster)?.let { return it }
        val target = roster.firstOrNull { it.id == id } ?: return state
        if (enabledOf(state).none { it.id == id }) return state
        val currentEnabledIds = enabledOf(state).map { it.id }.toSet()
        val next = roster.map { entry ->
            when (entry.id) {
                id -> entry.copy(enabled = false)
                else -> entry.copy(enabled = entry.id in currentEnabledIds)
            }
        }
        return resolve(roster = next, priorEnabled = enabledOf(state))
    }

    /**
     * 事件迁移入口：纯函数；复位回空闲，其余按事件走启停 / 配置。
     *
     * @param state 当前状态
     * @param event 待处理事件
     * @param roster 全量花名册（Configure 事件以事件自带清单为准）
     * @return 迁移后的状态
     */
    fun reduce(state: DictPackState, event: DictPackEvent, roster: List<DictPackEntry>): DictPackState =
        when (event) {
            is DictPackEvent.Configure -> configure(event.packs)
            is DictPackEvent.Toggle -> toggle(state, roster, event.id)
            is DictPackEvent.Enable -> enable(state, roster, event.id)
            is DictPackEvent.Disable -> disable(state, roster, event.id)
            is DictPackEvent.Reset -> DictPackState.Idle
        }

    // ---- 私有不变量 ----

    /**
     * 校验花名册：空清单 / 空白 id / id 重复 / 名称为空；通过返回 null，未过返回 [DictPackState.Rejected]。
     */
    private fun validate(roster: List<DictPackEntry>): DictPackState.Rejected? {
        if (roster.isEmpty()) {
            return rejected(DictPackRejectReason.EMPTY_INPUT, "条目清单为空", roster)
        }
        val blankId = roster.firstOrNull { it.id.isBlank() }
        if (blankId != null) {
            return rejected(DictPackRejectReason.DUPLICATE_ID, "存在为空的 id", roster)
        }
        val duplicateId = roster.groupBy { it.id }.entries
            .firstOrNull { (_, list) -> list.size > 1 }
            ?.key
        if (duplicateId != null) {
            val count = roster.count { it.id == duplicateId }
            return rejected(DictPackRejectReason.DUPLICATE_ID, "id=$duplicateId 重复 $count 次", roster)
        }
        val blankName = roster.firstOrNull { it.name.isBlank() }
        if (blankName != null) {
            return rejected(DictPackRejectReason.EMPTY_NAME, "id=${blankName.id} 名称为空", roster)
        }
        return null
    }

    /**
     * 按校验后的花名册重算状态；[priorEnabled] 为降级保留最高优先级的参照集，空则取本轮花名册。
     */
    private fun resolve(roster: List<DictPackEntry>, priorEnabled: List<DictPackEntry>): DictPackState {
        validate(roster)?.let { return it }
        val enabled = roster.filter { it.enabled }
        if (enabled.size > DictPackLimits.MAX_ENABLED_PACKS) {
            return rejected(
                DictPackRejectReason.OVER_CAP,
                "启用数 ${enabled.size} 超上限 ${DictPackLimits.MAX_ENABLED_PACKS}",
                roster,
            )
        }
        if (enabled.isEmpty()) {
            val pool = priorEnabled.ifEmpty { roster }
            val retained = pickHighest(pool).copy(enabled = true)
            return DictPackState.Fallback(
                retained = retained,
                priorHighestPriority = retained.priority,
            )
        }
        val ordered = sortEnabled(enabled)
        return DictPackState.Switched(
            enabled = ordered,
            order = ordered.map { it.id },
            conflicts = conflictsOf(ordered),
        )
    }

    /** 稳定排序：priority 升序，同值按 id 字典序；不依赖集合 hash 序。 */
    private fun sortEnabled(enabled: List<DictPackEntry>): List<DictPackEntry> =
        enabled.sortedWith(compareBy({ it.priority }, { it.id }))

    /** 取最高优先级包：priority 最小，并列取 id 字典序最先者。 */
    private fun pickHighest(pool: List<DictPackEntry>): DictPackEntry =
        pool.minWith(compareBy({ it.priority }, { it.id }))

    /** 计算同优先级并列冲突：每组 ≥2 个包留一条报告，ids 字典序，报告按 priority 升序。 */
    private fun conflictsOf(enabled: List<DictPackEntry>): List<DictPackPriorityConflict> =
        enabled.groupBy { it.priority }
            .filter { (_, list) -> list.size >= 2 }
            .map { (priority, list) ->
                DictPackPriorityConflict(priority, list.map { it.id }.sorted())
            }
            .sortedBy { it.priority }

    /** 从当前状态取既有启用集；降级态取保留包，空闲 / 拒绝态为空。 */
    private fun enabledOf(state: DictPackState): List<DictPackEntry> = when (state) {
        is DictPackState.Switched -> state.enabled
        is DictPackState.Fallback -> listOf(state.retained)
        is DictPackState.Idle,
        is DictPackState.Rejected -> emptyList()
    }

    /** 装配拒绝态：原因、说明与原始花名册一并回带。 */
    private fun rejected(
        reason: DictPackRejectReason,
        message: String,
        roster: List<DictPackEntry>,
    ): DictPackState.Rejected =
        DictPackState.Rejected(reason = reason, message = message, rejected = roster)
}
