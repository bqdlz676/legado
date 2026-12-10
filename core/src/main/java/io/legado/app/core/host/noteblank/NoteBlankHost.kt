package io.legado.app.core.host.noteblank

/**
 * 空态装配迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 三种成因各配固定文案键：无批注 / 筛选无结果 / 加载失败；
 * - ② 建议动作文案按成因派生；
 * - ③ 仅筛选无结果态允许清空筛选建议（suggestionEnabled 为真），其余为假；
 * - ④ NO_RESULT 却声明无筛选属口径不一致，记 Degraded 并计 inconsistentCount；
 * - ⑤ ClearFilters 只登记待执行动作，不改面孔；
 * - ⑥ 四态 Ready / Degraded / Empty / Failed 穷尽。
 */
class NoteBlankHost {

    /** 当前空态快照（不可变，外部只读）。 */
    var state: BlankState = BlankState.Empty(REASON_EMPTY)
        private set

    /** 宿主显式四态。 */
    var stage: BlankStage = BlankStage.Empty
        private set

    /** Empty / Failed 携带的原因码；初始空态落 [REASON_EMPTY]，常规态为空串。 */
    var reason: String = REASON_EMPTY
        private set

    /** 最近一次事件处置标记。 */
    var lastMark: BlankMark = BlankMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: NoteBlankStats = NoteBlankStats.Empty
        private set

    /** 最近一次呈现注入的时刻毫秒；Host 不读系统钟。 */
    var lastNowMs: Long = 0L
        private set

    /** 待执行的宿主动作；无待动作为空串。 */
    var pendingAction: String = ""
        private set

    /**
     * 事件入口。
     * 为什么成因派生、不一致判定与待执行动作登记收口在本入口：空态面孔与四态迁移只随本入口推进，
     * 外部不就地改文案键或建议使能，同一事件重复呈现结论一致，复位只清当前面孔与待动作而累计台账不清零。
     */
    fun dispatch(event: BlankEvent): BlankState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is BlankEvent.Present -> onPresent(event)
            is BlankEvent.DataMissing -> onDataMissing(event.reason)
            BlankEvent.ClearFilters -> onClearFilters()
            BlankEvent.Reset -> onReset()
        }
        return state
    }

    private fun onPresent(event: BlankEvent.Present) {
        if (stage == BlankStage.Failed) {
            markInvalid()
            return
        }
        lastNowMs = event.nowMs
        val face = buildFace(event.cause)
        val inconsistent = event.cause == BlankCause.NO_RESULT && !event.hasFilter
        if (inconsistent) {
            stats = stats.copy(inconsistentCount = stats.inconsistentCount + 1)
            stage = BlankStage.Degraded
            reason = ""
            state = BlankState.Degraded(face, ISSUE_INCONSISTENT)
            lastMark = BlankMark.DEGRADED
        } else {
            stage = BlankStage.Ready
            reason = ""
            state = BlankState.Ready(face)
            lastMark = BlankMark.PLAIN
        }
    }

    private fun onClearFilters() {
        if (stage == BlankStage.Failed) {
            markInvalid()
            return
        }
        pendingAction = ACTION_CLEAR_FILTERS
        stats = stats.copy(actionCount = stats.actionCount + 1)
        lastMark = BlankMark.PLAIN
    }

    private fun onDataMissing(reason: String) {
        pendingAction = ""
        stage = BlankStage.Failed
        this.reason = reason
        state = BlankState.Failed(reason)
        lastMark = BlankMark.INVALID
    }

    private fun onReset() {
        pendingAction = ""
        stage = BlankStage.Empty
        reason = REASON_RESET
        state = BlankState.Empty(REASON_RESET)
        lastMark = BlankMark.PLAIN
    }

    private fun buildFace(cause: BlankCause): BlankFace = when (cause) {
        BlankCause.NO_NOTES -> BlankFace(
            cause = cause,
            copyKey = KEY_NO_NOTES,
            suggestion = SUG_NO_NOTES,
            suggestionEnabled = false,
        )
        BlankCause.NO_RESULT -> BlankFace(
            cause = cause,
            copyKey = KEY_NO_RESULT,
            suggestion = SUG_NO_RESULT,
            suggestionEnabled = true,
        )
        BlankCause.LOAD_FAILED -> BlankFace(
            cause = cause,
            copyKey = KEY_LOAD_FAILED,
            suggestion = SUG_LOAD_FAILED,
            suggestionEnabled = false,
        )
    }

    private fun markInvalid() {
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        lastMark = BlankMark.INVALID
    }

    companion object {
        /** 初始空态原因码。 */
        const val REASON_EMPTY: String = "INIT"

        /** 复位后的原因码。 */
        const val REASON_RESET: String = "RESET"

        /** 无批注文案键。 */
        const val KEY_NO_NOTES: String = "note.blank.no_notes"

        /** 筛选无结果文案键。 */
        const val KEY_NO_RESULT: String = "note.blank.no_result"

        /** 加载失败文案键。 */
        const val KEY_LOAD_FAILED: String = "note.blank.load_failed"

        /** 无批注建议。 */
        const val SUG_NO_NOTES: String = "去正文划选，生成第一条批注"

        /** 无结果建议。 */
        const val SUG_NO_RESULT: String = "清除筛选条件，查看全部批注"

        /** 加载失败建议。 */
        const val SUG_LOAD_FAILED: String = "稍后重试"

        /** 清空筛选待执行动作名。 */
        const val ACTION_CLEAR_FILTERS: String = "CLEAR_FILTERS"

        /** 无结果却无筛选的不一致说明。 */
        const val ISSUE_INCONSISTENT: String = "NO_RESULT_WITHOUT_FILTER"
    }
}
