package io.legado.app.core.host.searchinput

import io.legado.app.core.host.searchinput.InputEvent
import io.legado.app.core.host.searchinput.InputMark
import io.legado.app.core.host.searchinput.InputStage
import io.legado.app.core.host.searchinput.QueryState
import io.legado.app.core.host.searchinput.SearchInputStats

/**
 * 搜索输入与防抖状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单 §2 判据）：
 * - [QueryState.raw] 保留原文（含首尾空白），[QueryState.trimmed] 才是提交判定依据；
 * - 输入法组合态（composing=true，拼音未上屏）内收到 Submit 一律拦下，不改 lastSubmitted；
 * - 历史词上限 [MAX_HISTORY]，重复词前置去重（保留一份、移到队首），超上限截断；
 * - Clear 只清输入框与组合态，历史词保留，重复 Clear 幂等；
 * - Type 来源为 null 或超长 > [MAX_QUERY_LEN] 时截断到上限并记 [InputMark.CLAMPED]；
 * - 三态 Ready / Degraded（历史条目损坏已跳过）/ Empty（无历史且无输入）。
 */
class SearchInputHost {

    /** 当前输入快照（不可变，外部只读）。 */
    var query: QueryState = QueryState(raw = "", trimmed = "", composing = false, lastSubmitted = null)
        private set

    /** 历史词清单：队首为最近一次提交 / 回填词。 */
    var history: List<String> = emptyList()
        private set

    /** 宿主显式三态。 */
    var stage: InputStage = InputStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InputMark = InputMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: SearchInputStats = SearchInputStats.Empty
        private set

    /** 是否曾跳过损坏历史条目：Degraded 靠这个标志判，不能看当前列表长度。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InputEvent): QueryState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InputEvent.Type -> onType(event.text, event.composing)
            is InputEvent.Commit -> onCommit(event.raw)
            InputEvent.Submit -> onSubmit()
            InputEvent.Clear -> onClear()
            is InputEvent.RestoreHistory -> onRestoreHistory(event.list)
        }
    }

    private fun onType(text: String?, composing: Boolean): QueryState {
        val source = text ?: ""
        val clamped = text == null || source.length > MAX_QUERY_LEN
        val raw = source.take(MAX_QUERY_LEN)
        query = query.copy(raw = raw, trimmed = raw.trim(), composing = composing)
        lastMark = if (clamped) InputMark.CLAMPED else InputMark.PLAIN
        lastHint = null
        if (clamped) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        recomputeStage()
        return query
    }

    private fun onCommit(raw: String): QueryState {
        val settled = raw.take(MAX_QUERY_LEN)
        query = query.copy(raw = settled, trimmed = settled.trim(), composing = false)
        lastMark = InputMark.PLAIN
        lastHint = null
        stats = stats.copy(successCount = stats.successCount + 1)
        recomputeStage()
        return query
    }

    private fun onSubmit(): QueryState {
        // 组合态内不得触发提交判定：拼音还没上屏，提交词不成立。
        if (query.composing) {
            lastMark = InputMark.REJECTED
            lastHint = "COMPOSING"
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return query
        }
        // 提交只认 trimmed；空串提交无效，lastSubmitted 保持不变。
        if (query.trimmed.isEmpty()) {
            lastMark = InputMark.REJECTED
            lastHint = "EMPTY"
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return query
        }
        val word = query.trimmed
        query = query.copy(lastSubmitted = word)
        history = pushHistory(history, word)
        lastMark = InputMark.SUBMITTED
        lastHint = null
        stats = stats.copy(successCount = stats.successCount + 1)
        recomputeStage()
        return query
    }

    private fun onClear(): QueryState {
        // 幂等：连清两次结果一致；历史词与 lastSubmitted 保留。
        query = query.copy(raw = "", trimmed = "", composing = false)
        lastMark = InputMark.PLAIN
        lastHint = null
        recomputeStage()
        return query
    }

    private fun onRestoreHistory(list: List<String?>): QueryState {
        var skipped = 0
        var kept = 0
        var clamped = false
        var acc = mutableListOf<String>()
        for (entry in list) {
            val cleaned = entry?.trim()
            if (cleaned == null || cleaned.isEmpty()) {
                skipped += 1
                continue
            }
            val clipped = cleaned.take(MAX_QUERY_LEN)
            if (clipped.length < cleaned.length) {
                clamped = true
            }
            // 回填保留入参次序；同词只留首见，不做前置去重翻转。
            if (!acc.contains(clipped)) acc += clipped
            kept += 1
        }
        // 判据③：超上限截断记 CLAMPED；以入列有效条目数为准，避免逐条截断吞掉超上限标记。
        if (kept > MAX_HISTORY) {
            acc = acc.take(MAX_HISTORY).toMutableList()
            clamped = true
        }
        history = acc
        degraded = degraded || skipped > 0
        lastMark = when {
            skipped > 0 -> InputMark.SKIPPED
            clamped -> InputMark.CLAMPED
            else -> InputMark.PLAIN
        }
        lastHint = null
        stats = stats.copy(
            skippedCount = stats.skippedCount + skipped,
            clampedCount = stats.clampedCount + if (clamped) 1 else 0,
        )
        recomputeStage()
        return query
    }

    /** 前置去重：先移除已有同词，再插到队首，最后截断到上限。 */
    private fun pushHistory(source: List<String>, word: String): List<String> {
        val deduped = source.filterNot { it == word }
        return (listOf(word) + deduped).take(MAX_HISTORY)
    }

    private fun recomputeStage() {
        stage = when {
            history.isEmpty() && query.trimmed.isEmpty() -> InputStage.Empty
            degraded -> InputStage.Degraded
            else -> InputStage.Ready
        }
    }

    companion object {
        /** 单次输入最大字符数；超出截断。 */
        const val MAX_QUERY_LEN: Int = 200

        /** 历史词上限；超出截断。 */
        const val MAX_HISTORY: Int = 20
    }
}
