package io.legado.app.core.host.transstack

/**
 * 译文栈宿主（纯 JVM，无渲染、无 IO、无系统时钟、无协程）。
 *
 * 合并口径：
 * - 排序：同一段原文的各引擎候选按置信分降序；同分按引擎标识升序破并列，保证结果确定。
 * - 去重：文本与栈上已有条目完全相同的候选被剔除，保留置信分更高的一条；
 *   去重条数单独登记，不影响首选译文的选取。
 * - 前两名置信分相同记并列；有去重或并列进 Degraded；无候选进 Empty；
 *   时间戳为负、段落键为空、引擎标识为空或置信分出界直接进 Failed 态，结果归零位。
 */
class TransstackHost {

    private val recorder = TransstackStatsRecorder()

    private var initialized = false
    private var last: StackOutcome = emptyOutcome()

    /** 投递一个入栈事件，返回迁移回执。 */
    fun accept(event: StackEvent): StackOutcome = when (event) {
        is StackEvent.Push -> push(event.paragraphKey, event.entries, event.nowMs)
        is StackEvent.Reset -> onReset()
    }

    /**
     * 按段落键与引擎候选合并入栈；非法输入返回 INVALID 回执，结果归零。
     */
    fun push(paragraphKey: String, entries: List<EngineEntry>, nowMs: Long): StackOutcome {
        recorder.recordPush()
        val invalidReason = validate(paragraphKey, entries, nowMs)
        if (invalidReason.isNotEmpty()) {
            recorder.recordInvalid()
            initialized = true
            last = StackOutcome(emptyResult(), StackMark.INVALID, invalidReason)
            return last
        }
        if (entries.isEmpty()) {
            recorder.recordEmpty()
            initialized = true
            last = StackOutcome(emptyResult(), StackMark.EMPTY, "")
            return last
        }
        val sorted = entries.sortedWith(
            compareByDescending<EngineEntry> { it.score }.thenBy { it.engine },
        )
        val kept = ArrayList<EngineEntry>(sorted.size)
        val seen = HashSet<String>()
        var deduped = 0
        for (entry in sorted) {
            if (!seen.add(entry.text)) {
                deduped++
                recorder.recordDeduped()
            } else {
                kept.add(entry)
            }
        }
        val tie = kept.size >= 2 && kept[0].score == kept[1].score
        if (tie) recorder.recordTie()
        val stackEntries = kept.mapIndexed { index, entry ->
            StackEntry(
                rank = index + 1,
                engine = entry.engine,
                text = entry.text,
                score = entry.score,
            )
        }
        val winner = kept[0]
        val result = StackResult(
            entries = stackEntries,
            winnerEngine = winner.engine,
            winnerText = winner.text,
            winnerScore = winner.score,
            deduped = deduped,
            tie = tie,
            sourceMarks = kept.map { it.engine },
        )
        recorder.recordWinner()
        val mark = when {
            deduped > 0 -> StackMark.DEDUP
            tie -> StackMark.TIE
            else -> StackMark.OK
        }
        if (mark == StackMark.OK) recorder.recordReady() else recorder.recordDegraded()
        initialized = true
        last = StackOutcome(result = result, mark = mark, reason = "")
        return last
    }

    /** 当前合并只读回执。 */
    fun state(): StackOutcome = last

    /** 当前宿主显式状态。 */
    fun stage(): StackStage = when {
        !initialized -> StackStage.Empty
        last.mark == StackMark.INVALID -> StackStage.Failed
        last.mark == StackMark.EMPTY -> StackStage.Empty
        last.mark == StackMark.DEDUP || last.mark == StackMark.TIE -> StackStage.Degraded
        else -> StackStage.Ready
    }

    /** 当前累计统计只读快照。 */
    fun stats(): TransstackStats = recorder.snapshot()

    private fun onReset(): StackOutcome {
        initialized = false
        last = emptyOutcome()
        return last
    }

    private fun validate(paragraphKey: String, entries: List<EngineEntry>, nowMs: Long): String {
        if (nowMs < 0) return "nowMs negative"
        if (paragraphKey.isBlank()) return "paragraph key blank"
        for (entry in entries) {
            if (entry.engine.isBlank()) return "engine blank"
            if (entry.score < SCORE_MIN || entry.score > SCORE_MAX) return "score out of range"
        }
        return ""
    }

    private fun emptyResult(): StackResult = StackResult(
        entries = emptyList(),
        winnerEngine = "",
        winnerText = "",
        winnerScore = 0,
        deduped = 0,
        tie = false,
        sourceMarks = emptyList(),
    )

    private fun emptyOutcome(): StackOutcome = StackOutcome(
        result = emptyResult(),
        mark = StackMark.OK,
        reason = "",
    )

    private companion object {

        /** 置信分下限（含）。 */
        const val SCORE_MIN = 0

        /** 置信分上限（含）。 */
        const val SCORE_MAX = 100
    }
}
