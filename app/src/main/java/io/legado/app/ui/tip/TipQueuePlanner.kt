package io.legado.app.ui.tip

/**
 * 操作提示排队纯函数规划器（功能内核，零 android / androidx import）。
 *
 * 裁决顺序（固定，高者先收口，任一闸不过即终结）：
 * 1. 入参合法性：空白文案 → 负上限 → 负超时窗口 → 负参考时刻，逐档落 [TipDecision.Rejected]；
 * 2. 超时清理：等待队列中年龄超过 [TipArrival.ttlMs] 的条目先清出，上屏集合不做超时裁剪；
 * 3. 连续同条抑制：上一条留痕文案与本次相同 → [TipDecision.SuppressedConsecutive]；
 * 4. 同文案合并：上屏集合先查、等待队列后查，命中即计次 +1，不新增条目；
 * 5. 空位弹出：上屏条数未达上限 → [TipDecision.Popped]；
 * 6. 满员排队：上屏已满（含上限为 0）→ [TipDecision.Queued] 入等待队列尾部。
 *
 * 纯度承诺：不读时钟（参考时刻由 [TipArrival.nowMs] 注入）、不做 IO、不抛运行时异常、
 * 不就地改动入参列表；同一输入两次裁决逐字段相等。
 */
object TipQueuePlanner {

    /**
     * 规划入口：校验 → 超时清理 → 抑制 / 合并 / 弹出 / 排队，出封闭结论。
     *
     * @param snapshot 当前队列快照（不可变；本函数不改入参）
     * @param arrival 本次到达的新提示与裁决参数
     * @return 五分支封闭结论；非法入参落 [TipDecision.Rejected]
     */
    fun plan(snapshot: TipQueueSnapshot, arrival: TipArrival): TipDecision {
        if (arrival.text.isBlank()) {
            return rejectBlankText(arrival)
        }
        if (arrival.visibleCap < 0) {
            return rejectInvalidCap(arrival)
        }
        if (arrival.ttlMs < 0) {
            return rejectNegativeTtl(arrival)
        }
        if (arrival.nowMs < 0) {
            return rejectNegativeClock(arrival)
        }

        val keptWaiting = mutableListOf<QueuedTip>()
        val staleDropped = mutableListOf<QueuedTip>()
        for (entry in snapshot.waiting) {
            if (isStale(entry.enqueuedAtMs, arrival.nowMs, arrival.ttlMs)) {
                staleDropped.add(entry)
            } else {
                keptWaiting.add(entry)
            }
        }

        val lastShown = snapshot.lastShown
        if (lastShown is TipLastShown.Shown && lastShown.text == arrival.text) {
            return TipDecision.SuppressedConsecutive(
                text = arrival.text,
                reason = "上一条已弹出同文案，连续重复不再次上屏",
                visible = snapshot.visible,
                waiting = keptWaiting,
                staleDropped = staleDropped,
            )
        }

        snapshot.visible.firstOrNull { it.text == arrival.text }?.let { matched ->
            val merged = matched.copy(repeatCount = matched.repeatCount + 1)
            val newVisible = snapshot.visible.replace(matched, merged)
            return TipDecision.Merged(
                matchedId = matched.id,
                text = arrival.text,
                location = TipMatchLocation.VISIBLE,
                repeatCount = merged.repeatCount,
                visible = newVisible,
                waiting = keptWaiting,
                staleDropped = staleDropped,
            )
        }

        keptWaiting.firstOrNull { it.text == arrival.text }?.let { matched ->
            val merged = matched.copy(repeatCount = matched.repeatCount + 1)
            val newWaiting = keptWaiting.replace(matched, merged)
            return TipDecision.Merged(
                matchedId = matched.id,
                text = arrival.text,
                location = TipMatchLocation.WAITING,
                repeatCount = merged.repeatCount,
                visible = snapshot.visible,
                waiting = newWaiting,
                staleDropped = staleDropped,
            )
        }

        val tip = QueuedTip(
            id = arrival.id,
            text = arrival.text,
            enqueuedAtMs = arrival.nowMs,
            repeatCount = 1,
        )

        if (snapshot.visible.size < arrival.visibleCap) {
            return TipDecision.Popped(
                tip = tip,
                visible = snapshot.visible + tip,
                waiting = keptWaiting,
                staleDropped = staleDropped,
            )
        }

        return TipDecision.Queued(
            tip = tip,
            visible = snapshot.visible,
            waiting = keptWaiting + tip,
            staleDropped = staleDropped,
            capZero = arrival.visibleCap == 0,
        )
    }

    /**
     * 超时判定：等待年龄 = 参考时刻 − 入队时刻；严格大于超时窗口才丢弃，等于窗口仍保留。
     * 入队时刻晚于参考时刻（未来值）年龄为负，不可能超窗，保留待上层修来源时刻。
     */
    private fun isStale(enqueuedAtMs: Long, nowMs: Long, ttlMs: Long): Boolean {
        val age = nowMs - enqueuedAtMs
        return age > ttlMs
    }

    /** 列表原位替换：按条目相等定位，命中处换成合并后条目，其余条目次序不变。 */
    private fun List<QueuedTip>.replace(old: QueuedTip, new: QueuedTip): List<QueuedTip> =
        map { entry -> if (entry == old) new else entry }

    private fun rejectBlankText(arrival: TipArrival): TipDecision.Rejected =
        TipDecision.Rejected(
            reason = TipRejectReason.BLANK_TEXT,
            detail = "提示文案为空串或纯空白，拒绝入队；实际文案长度 ${arrival.text.length}",
        )

    private fun rejectInvalidCap(arrival: TipArrival): TipDecision.Rejected =
        TipDecision.Rejected(
            reason = TipRejectReason.INVALID_CAP,
            detail = "同屏条数上限为负（${arrival.visibleCap}）；零上限是合法确定序，负上限无可解释语义",
        )

    private fun rejectNegativeTtl(arrival: TipArrival): TipDecision.Rejected =
        TipDecision.Rejected(
            reason = TipRejectReason.NEGATIVE_TTL_MS,
            detail = "排队超时窗口为负（${arrival.ttlMs} ms）；负窗口会把全部等待条目立即判超时",
        )

    private fun rejectNegativeClock(arrival: TipArrival): TipDecision.Rejected =
        TipDecision.Rejected(
            reason = TipRejectReason.NEGATIVE_CLOCK_MS,
            detail = "参考时刻为负（${arrival.nowMs} ms）；毫秒时间戳不允许为负",
        )
}
