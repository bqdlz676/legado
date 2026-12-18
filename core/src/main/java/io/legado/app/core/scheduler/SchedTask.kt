package io.legado.app.core.scheduler

/**
 * 可暂停后台任务状态机（纯内存快照，零线程）。
 *
 * 状态链：[WAITING] → [RUNNING] ⇄ [PAUSED]；[RUNNING] → [DONE]；
 * 任意非终态 → [CANCELLED]。终态 [DONE]/[CANCELLED] 不可再迁。
 * 暂停保留 [progress]，恢复不丢进度；非法迁移原样拒绝（返回 false），不抛异常。
 */
enum class BgState { WAITING, RUNNING, PAUSED, CANCELLED, DONE }

/**
 * 一条可暂停任务。
 *
 * @param id 稳定标识；评估与取消按 id 关联。
 * @param kind 任务类型，决定优先级与是否受后台门禁约束。
 * @param state 初始状态，默认等待。
 * @param progress 进度 0..100；越界夹取。
 */
class SchedTask(
    val id: String,
    val kind: TaskKind,
    state: BgState = BgState.WAITING,
    progress: Int = 0,
) {
    var state: BgState = state
        private set

    var progress: Int = progress.coerceIn(0, 100)
        private set

    /** 是否终态：终态任务不再参与调度。 */
    val terminal: Boolean
        get() = state == BgState.DONE || state == BgState.CANCELLED

    /** 开始：WAITING/PAUSED → RUNNING。 */
    fun start(): Boolean = transition(
        from = setOf(BgState.WAITING, BgState.PAUSED),
        to = BgState.RUNNING,
    )

    /** 暂停：RUNNING → PAUSED，进度保留。 */
    fun pause(): Boolean = transition(setOf(BgState.RUNNING), BgState.PAUSED)

    /** 恢复：PAUSED → RUNNING，进度保留。 */
    fun resume(): Boolean = transition(setOf(BgState.PAUSED), BgState.RUNNING)

    /** 取消：非终态 → CANCELLED。 */
    fun cancel(): Boolean = transition(
        from = setOf(BgState.WAITING, BgState.RUNNING, BgState.PAUSED),
        to = BgState.CANCELLED,
    )

    /** 完成：RUNNING → DONE。 */
    fun complete(): Boolean = transition(setOf(BgState.RUNNING), BgState.DONE)

    /** 推进进度；终态不更新。 */
    fun updateProgress(value: Int) {
        if (!terminal) progress = value.coerceIn(0, 100)
    }

    private fun transition(from: Set<BgState>, to: BgState): Boolean {
        if (terminal || state !in from) return false
        state = to
        return true
    }
}
