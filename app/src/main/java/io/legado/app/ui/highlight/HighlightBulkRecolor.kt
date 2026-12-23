package io.legado.app.ui.highlight

/**
 * 一次批量换色（或撤销）的结果信封：除下一态外，显式回报本次变更记录，便于外层接入撤销栈。
 *
 * 为什么存在：换色成功与撤销成功都要把变更快照交给外层持久化 / 入栈；拒绝态记录为 null，
 * 不静默造一条空记录。
 *
 * @property state 迁移后的下一态；拒绝态原样落在 [state] 内。
 * @property record 本次产生（apply）或被还原（revert）的变更记录；拒绝与空白态为 null。
 */
data class HighlightBulkRecolorResult(
    val state: HighlightBulkChangeState,
    val record: HighlightBulkChangeRecord? = null,
)

/**
 * 高亮批量换色纯函数状态机：零平台依赖，只做选集校验、批量落档、记录留痕与按记录还原。
 *
 * 为什么存在：把「空集 / 非法档 / 空白标识 / 重复标识 / 超上限 / 全同档显式拒绝 → 受影响条目
 * 落目标档并生成一条可撤销记录 → 撤销按记录还原原色档、重复撤销拒绝」的编排规则从
 * ViewModel 抽成无状态纯函数；同一 `(state, event, 阈值)` 两次调用逐字段一致，不读时钟、
 * 不抛运行时异常、不就地改动入参列表，可在单测里逐分支推演。
 *
 * 〔迁移口径〕
 * - 选集为空 → [HighlightBulkChangeRejectReason.SELECTION_EMPTY]，不按空默认选集兜底；
 * - 目标档键不在封闭集 → [HighlightBulkChangeRejectReason.TARGET_TIER_INVALID]，不就近取相邻档；
 * - 标识空白 → [HighlightBulkChangeRejectReason.MARK_ID_INVALID]；标识重复 →
 *   [HighlightBulkChangeRejectReason.DUPLICATE_ID]，整批拒绝；
 * - 条数超 [HighlightBulkChangeLimits.MAX_BULK_SIZE] →
 *   [HighlightBulkChangeRejectReason.OVER_LIMIT]，整批拒绝、不截断后段；
 * - 全部条目本就同档 → [HighlightBulkChangeRejectReason.SAME_TIER_IDENTICAL]，幂等不造记录；
 * - 部分条目本就同档时，仅受影响条目进入变更记录，同档条目原样保留、不参与还原；
 * - 撤销依据最近一条已应用记录还原原色档；无已应用记录时撤销拒绝，重复撤销拒绝。
 *
 * 〔定序口径〕记录内标识与输出清单按标识字典序升序排列；结果确定、不依赖 hash 序或输入遍历的
 * 偶然次序。
 *
 * 〔纯度边界〕本件不执行真正的库内着色、不接持久化、不碰 Compose 与视图对象；本件只产出
 * 变更记录，撤销栈归同包 [HighlightUndoMachine]，本件不建第二套栈。单条区间命中裁决归
 * [HighlightSpanResolver]，本件不引用其符号。
 */
object HighlightBulkRecolor {

    /** 空白初始态：链路尚未接收任何成功换色动作。 */
    fun initial(): HighlightBulkChangeState = HighlightBulkChangeState.Empty

    /**
     * 状态迁移主入口：按事件分发到 apply、revert 两条纯函数路径。
     *
     * @param state 迁移前状态；拒绝态在撤销路径原样透传。
     * @param event 输入事件；变更序号由 [HighlightBulkChangeEvent.Apply.changeSeq] 注入。
     * @return 迁移结果信封，携带下一态与变更记录。
     */
    fun transition(
        state: HighlightBulkChangeState,
        event: HighlightBulkChangeEvent,
    ): HighlightBulkRecolorResult = when (event) {
        is HighlightBulkChangeEvent.Apply ->
            apply(state, event.entries, event.targetTierKey, event.changeSeq)

        HighlightBulkChangeEvent.Revert -> revert(state)
    }

    /**
     * 批量换色路径：前置校验 → 筛出受影响条目 → 生成一条变更记录进入已应用态。
     *
     * @param state 迁移前状态；拒绝态视为无既有记录，本次换色可重新落档。
     * @param entries 选中条目清单；机器不就地改动。
     * @param targetTierKey 目标色档键；须落在封闭合法集内。
     * @param changeSeq 变更序号，由调用方序号源注入。
     */
    fun apply(
        state: HighlightBulkChangeState,
        entries: List<HighlightBulkChangeEntry>,
        targetTierKey: String,
        changeSeq: Long,
    ): HighlightBulkRecolorResult {
        if (entries.isEmpty()) {
            return reject(
                HighlightBulkChangeRejectReason.SELECTION_EMPTY,
                "待换色标记集为空，无可换色条目"
            )
        }
        if (!HighlightBulkChangeLimits.isValidTierKey(targetTierKey)) {
            return reject(
                HighlightBulkChangeRejectReason.TARGET_TIER_INVALID,
                "目标色档键不在封闭合法集内：$targetTierKey"
            )
        }
        val blankIndex = entries.indexOfFirst { it.markId.isBlank() }
        if (blankIndex >= 0) {
            return reject(
                HighlightBulkChangeRejectReason.MARK_ID_INVALID,
                "第 ${blankIndex + 1} 条标识为空白或纯空白"
            )
        }
        val markIds = entries.map { it.markId }
        if (markIds.size != markIds.distinct().size) {
            val dup = markIds.groupingBy { it }.eachCount().filterValues { it > 1 }.keys.first()
            return reject(
                HighlightBulkChangeRejectReason.DUPLICATE_ID,
                "选中集内标识重复：$dup"
            )
        }
        if (entries.size > HighlightBulkChangeLimits.MAX_BULK_SIZE) {
            return reject(
                HighlightBulkChangeRejectReason.OVER_LIMIT,
                "选中条数 ${entries.size} 超过上限 ${HighlightBulkChangeLimits.MAX_BULK_SIZE}"
            )
        }
        val invalidOriginal = entries.firstOrNull {
            !HighlightBulkChangeLimits.isValidTierKey(it.originalTierKey)
        }
        if (invalidOriginal != null) {
            return reject(
                HighlightBulkChangeRejectReason.TARGET_TIER_INVALID,
                "条目 ${invalidOriginal.markId} 原色档键不在封闭合法集内：${invalidOriginal.originalTierKey}"
            )
        }

        val affected = entries.filter { it.originalTierKey != targetTierKey }
        if (affected.isEmpty()) {
            return reject(
                HighlightBulkChangeRejectReason.SAME_TIER_IDENTICAL,
                "全部条目原色档均为目标档 $targetTierKey，无变更（幂等）"
            )
        }

        val ordered = affected.sortedBy { it.markId }
        val originalTierByMark = ordered.associate { it.markId to it.originalTierKey }
        val record = HighlightBulkChangeRecord(
            changeSeq = changeSeq,
            targetTierKey = targetTierKey,
            originalTierByMark = originalTierByMark,
        )
        return HighlightBulkRecolorResult(HighlightBulkChangeState.Applied(record), record)
    }

    /**
     * 撤销路径：依据最近一条已应用记录还原各条目原色档；无已应用记录则拒绝。
     *
     * @param state 迁移前状态；仅已应用态可撤销。
     */
    fun revert(state: HighlightBulkChangeState): HighlightBulkRecolorResult = when (state) {
        is HighlightBulkChangeState.Applied -> {
            val record = state.record
            HighlightBulkRecolorResult(HighlightBulkChangeState.Empty, record)
        }

        HighlightBulkChangeState.Empty -> reject(
            HighlightBulkChangeRejectReason.NOTHING_TO_REVERT,
            "无可撤销的已应用批量变更记录"
        )

        is HighlightBulkChangeState.Rejected -> HighlightBulkRecolorResult(state)
    }

    /** 构造拒绝信封：变更记录为 null，拒绝态不回退默认档、不静默降级。 */
    private fun reject(
        reason: HighlightBulkChangeRejectReason,
        message: String,
    ): HighlightBulkRecolorResult =
        HighlightBulkRecolorResult(HighlightBulkChangeState.Rejected(reason, message))
}
