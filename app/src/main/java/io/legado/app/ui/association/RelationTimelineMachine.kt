package io.legado.app.ui.association

/**
 * 人物关系变更时间线归约器 · 纯函数（无状态、无平台依赖，普通 JVM 单测可直调）。
 *
 * 为什么存在：[RelationTimelineState] 只钉出口形状与阈值；本件把可迁移规则收成一组无状态
 * 纯函数——按时刻单调追加、深度满淘汰最旧并回报淘汰数、回滚到在册时刻撤销其后变更并回报
 * 撤销数、四类边界按 sealed 分支拒绝。同一输入两次调用逐字段一致：不读时钟、不用随机数、
 * 不持有可变累积态；清单遍历按下标固定序，不依赖 hash 序。
 *
 * 边界口径：边 id 空白、单批超上限、时刻倒退（含批内时刻回落）、回滚时刻不在册 →
 * [RelationTimelineState.Rejected] 带原因码与前快照；其余按已记录 / 已回滚出口分流，
 * 不静默改写输入、不出降级默认空态。淘汰与撤销都显式计数回报，不允许静默丢条目。
 */
object RelationTimelineMachine {

    /**
     * 初始空态：尚未记入任何变更；首个追加事件落正式已记录结论。
     *
     * @return 深度 0、跨度 0、淘汰数 0 的空时间线已记录态。
     */
    fun initial(): RelationTimelineState =
        RelationTimelineState.Recorded(
            changes = emptyList(),
            depth = 0,
            span = 0L,
            evictedThisTurn = 0,
        )

    /**
     * 纯函数归约：[state] + [event] → 新快照；不碰平台 / 网络 / Compose，不抛业务异常。
     *
     * @param state 当前时间线状态。
     * @param event 追加单条 / 追加一批 / 回滚事件。
     * @return 归约后的已记录、已回滚或拒绝态。
     */
    fun reduce(
        state: RelationTimelineState,
        event: RelationTimelineEvent,
    ): RelationTimelineState = when (event) {
        is RelationTimelineEvent.Append -> append(state, event.change)
        is RelationTimelineEvent.AppendBatch -> appendBatch(state, event.changes)
        is RelationTimelineEvent.Rollback -> rollback(state, event.moment)
    }

    /**
     * 追加单条变更：并入时间线，深度满时淘汰最旧条目；校验失败落拒绝态且不改写前快照。
     *
     * @param state 当前时间线状态。
     * @param change 待记录变更（边 id、动作、时刻）。
     * @return 已记录态（携带深度、跨度、本轮淘汰数）或拒绝态。
     */
    fun append(
        state: RelationTimelineState,
        change: RelationChange,
    ): RelationTimelineState = appendBatch(state, listOf(change))

    /**
     * 追加一批变更：整批校验通过后按清单次序并入；任一闸门不过整批拒绝、不落半批。
     *
     * 闸门次序：① 单批条数 ≤ [RelationTimelineLimits.MAX_BATCH]；② 每条边 id 非空白；
     * ③ 并入后时刻序列非递减（跨基线与批内均查）。通过后若现存条数超深度上限，按最旧次序
     * 淘汰多余条目，淘汰数计入本轮回报。
     *
     * @param state 当前时间线状态。
     * @param changes 待记录变更清单；空清单原样返回当前态。
     * @return 已记录态或拒绝态；拒绝态携带拒绝前快照。
     */
    fun appendBatch(
        state: RelationTimelineState,
        changes: List<RelationChange>,
    ): RelationTimelineState {
        val base = unwrap(state)

        // 闸门①：单批条数上限。超限整批退回，不逐条部分写入。
        if (changes.size > RelationTimelineLimits.MAX_BATCH) {
            return RelationTimelineState.Rejected(
                reason = RelationTimelineRejectReason.BATCH_EXCEEDED,
                detail = "单批变更 ${changes.size} 条，超过上限 " +
                    "${RelationTimelineLimits.MAX_BATCH} 条；请分批重放",
                stateBefore = base,
            )
        }

        // 闸门②：边身份空白。命中第一条即拒，不生成空身份记录。
        val blank = changes.firstOrNull { it.edgeId.isBlank() }
        if (blank != null) {
            return RelationTimelineState.Rejected(
                reason = RelationTimelineRejectReason.BLANK_EDGE_ID,
                detail = "边 id 为空白（长度 ${blank.edgeId.length}），无法按边稳定归位与回滚",
                stateBefore = base,
            )
        }

        // 闸门③：时刻单调。并入后逐条比较，任一时刻早于前一条即时刻倒退；
        // 跨基线与批内回落都在此闸拦住，相等时刻允许（同刻批量变更保持清单次序）。
        val probe = base.snapshot + changes
        for (i in 1 until probe.size) {
            if (probe[i].moment < probe[i - 1].moment) {
                return RelationTimelineState.Rejected(
                    reason = RelationTimelineRejectReason.MOMENT_REGRESSION,
                    detail = "时刻倒退：第 $i 条时刻 ${probe[i].moment} 早于 " +
                        "前一条时刻 ${probe[i - 1].moment}",
                    stateBefore = base,
                )
            }
        }

        // 并入与淘汰：超深度上限时按最旧次序淘汰多余条目，淘汰数显式回报，不静默丢条目。
        val evicted = if (probe.size > RelationTimelineLimits.MAX_DEPTH) {
            probe.size - RelationTimelineLimits.MAX_DEPTH
        } else {
            0
        }
        val kept = if (evicted > 0) probe.drop(evicted) else probe

        return RelationTimelineState.Recorded(
            changes = kept,
            depth = kept.size,
            span = spanOf(kept),
            evictedThisTurn = evicted,
        )
    }

    /**
     * 回滚到指定在册时刻：撤销时刻晚于该时刻的变更，留存时刻 ≤ 目标时刻的条目。
     *
     * 目标时刻须与某条在册变更时刻严格相等；不在册落拒绝态并保留前快照。撤销数 =
     * 撤销前条数 − 留存条数；撤销 0 条同样落已回滚态并显式回报 0。
     *
     * @param state 当前时间线状态。
     * @param moment 回滚锚定时刻。
     * @return 已回滚态（携带目标时刻、撤销数、留存快照）或拒绝态。
     */
    fun rollback(
        state: RelationTimelineState,
        moment: Long,
    ): RelationTimelineState {
        val base = unwrap(state)
        val current = base.snapshot

        // 闸门：回滚时刻必须在册。空线或时刻无匹配均拒绝，不按最近邻时刻静默靠拢。
        if (current.none { it.moment == moment }) {
            return RelationTimelineState.Rejected(
                reason = RelationTimelineRejectReason.ROLLBACK_MOMENT_NOT_FOUND,
                detail = "回滚时刻 $moment 不在时间线中（现存 ${current.size} 条变更）",
                stateBefore = base,
            )
        }

        val kept = current.filter { it.moment <= moment }
        val undone = current.size - kept.size

        return RelationTimelineState.RolledBack(
            targetMoment = moment,
            undoneCount = undone,
            changes = kept,
        )
    }

    /**
     * 取拒绝前快照：拒绝态回退到 stateBefore 继续归约，无前快照时返回自身；其余态原样返回。
     */
    private fun unwrap(state: RelationTimelineState): RelationTimelineState =
        if (state is RelationTimelineState.Rejected) state.stateBefore ?: state else state

    /**
     * 时刻跨度：最末时刻 − 最初时刻；空线或单条变更显式为 0，不算负跨度。
     * 遍历按清单固定序，首末取下标端点，不依赖集合 hash 序。
     */
    private fun spanOf(changes: List<RelationChange>): Long =
        if (changes.size <= 1) 0L else changes.last().moment - changes.first().moment
}
