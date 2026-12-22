package io.legado.app.audio.drive

/**
 * 驾驶模式 UI 控制器（AUDIO-DRIVE-01 主路径接线面）。
 *
 * 〔职责〕在 [DriveModeState] 状态机之上提供 UI 快照与动作转发：面板 / 驾驶层只读
 * [snapshot] 渲染大按钮、倍速、进度与隐私遮罩文案，动作经本类转发到内核状态机，
 * 不在 UI 层另存进度 / 倍速副本，避免双份状态分叉。
 *
 * 〔边界〕进入时快照进度、退出确认后原样回传；取消退出留在驾驶态；遮罩渲染失败经
 * [markMaskRenderFailed] 置纯色兜底标记。高对比暗色样式由 UI 层承接，本类不持 Context。
 */
class DriveModeController(
    private val state: DriveModeState = DriveModeState(),
) {

    /** 驾驶态 UI 快照；全部字段由内核状态机派生。 */
    data class Snapshot(
        val active: Boolean,
        val playing: Boolean,
        val speed: Float,
        val positionMs: Long,
        val maskedTitle: String,
        val maskFallback: Boolean,
    )

    /** 当前所处阶段；供退出确认 / 遮罩渲染分支判断。 */
    val phase: DrivePhase get() = state.phase

    /** 派生不可变快照；未进入驾驶态时 [Snapshot.active] 为 false。 */
    fun snapshot(): Snapshot = Snapshot(
        active = state.phase == DrivePhase.DRIVING || state.phase == DrivePhase.EXIT_CONFIRM,
        playing = state.playing,
        speed = state.speed,
        positionMs = state.positionMs,
        maskedTitle = state.maskedTitle,
        maskFallback = state.maskRenderFallback,
    )

    /** 进入驾驶模式并快照当前进度；重复进入被内核拒绝。 */
    fun enter(positionMs: Long): Boolean = state.enter(positionMs)

    /** 播放 / 暂停切换。 */
    fun togglePlay(): Boolean = state.togglePlay()

    /** 快退 15 秒，钳到 0 不下溢。 */
    fun seekBack15(): Long = state.seekBack15()

    /** 快进 30 秒。 */
    fun seekForward30(): Long = state.seekForward30()

    /** 倍速循环：0.8 → 1.0 → 1.25 → 1.5 → 2.0。 */
    fun cycleSpeed(): Float = state.cycleSpeed()

    /** 请求退出，进入退出确认态。 */
    fun exitRequest(): Boolean = state.exitRequest()

    /** 确认退出：恢复进入前进度并解除遮罩。 */
    fun exitConfirm(): Long = state.exitConfirm()

    /** 取消退出：留在驾驶态，进度与遮罩不变。 */
    fun exitCancel(): Boolean = state.exitCancel()

    /** 遮罩渲染失败：置纯色兜底标记，UI 不再尝试分层渲染。 */
    fun markMaskRenderFailed() = state.markMaskRenderFailed()
}
