package io.legado.app.audio.focus

/**
 * 专注模式 UI 控制器（AUDIO-FOCUS-01 主路径接线面）。
 *
 * 〔职责〕在 [FocusSession] 闭环内核之上提供 UI 快照与动作转发：选场景 / 计时 /
 * 结束确认 / 结算 / 放弃都经本类进入内核，面板只读 [snapshot] 渲染场景、已专注时长与
 * 结算鼓励；不在 UI 层另存累计秒数，避免双份计时分叉。
 *
 * 〔边界〕过短不记成绩、第 N 次成就、分享卡载荷口径全部沿用内核；本类不读系统钟，
 * 节拍由壳层 [tick] 推入；不强制登录、不强制分享。
 */
class FocusSessionController(
    store: FocusRecordStore = FocusSession.InMemoryFocusStore(0),
) {

    private val session = FocusSession(store)

    /** 专注态 UI 快照；全部字段由内核派生。 */
    data class Snapshot(
        val phase: FocusPhase,
        val elapsedSeconds: Int,
        /** 面板摘要文案：场景 + 已专注时长；未选场景给占位。 */
        val summary: String,
    )

    /** 内核会话只读引用；结算结果 / 分享卡由 [end] 回传。 */
    val focusSession: FocusSession get() = session

    /** 派生不可变快照。 */
    fun snapshot(): Snapshot {
        val minutes = session.elapsedSeconds / 60
        val seconds = session.elapsedSeconds % 60
        val summary = when (session.phase) {
            FocusPhase.SELECTING -> "选择专注场景后开始计时"
            FocusPhase.FINISHED -> "专注结束，已记 $minutes 分 $seconds 秒"
            FocusPhase.ABANDONED -> "本次专注已放弃，不计成绩"
            else -> "已专注 $minutes 分 $seconds 秒"
        }
        return Snapshot(
            phase = session.phase,
            elapsedSeconds = session.elapsedSeconds,
            summary = summary,
        )
    }

    /** 选择专注场景；仅选择态可改。 */
    fun choose(scenario: FocusScenario): Boolean = session.choose(scenario)

    /** 开始计时；必须先选场景。 */
    fun start(durationMinutes: Int): Boolean = session.start(durationMinutes)

    /** 节拍推进；累计已专注秒数。 */
    fun tick(seconds: Int) = session.tick(seconds)

    /** 请求结束，进入确认态。 */
    fun requestEnd(): Boolean = session.requestEnd()

    /** 结束确认；取消继续返回 null。 */
    fun end(confirmed: Boolean): FocusSettlement? = session.end(confirmed)

    /** 中途放弃：不计成绩，不出结算卡。 */
    fun abandon() = session.abandon()
}
