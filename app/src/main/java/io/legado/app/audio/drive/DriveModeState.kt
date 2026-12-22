package io.legado.app.audio.drive

/**
 * 驾驶模式状态机（AUDIO-DRIVE-01，纯 JVM 内核）。
 *
 * 〔规格口径〕超大播放 / 暂停、快退 15 秒、快进 30 秒、倍速循环、退出；高对比暗色由 UI 层
 * 承接；书名隐私遮罩，退出显示「隐私遮罩中，退出恢复」；进入驾驶模式不丢进度，退出恢复进度；
 * 退出需确认；遮罩渲染失败落纯色遮罩兜底。
 *
 * 〔状态链〕EXIT → ENTERING → DRIVING ⇄ EXIT_CONFIRM → EXIT。进度在进入时快照，
 * 退出确认后原样回传；取消退出留在驾驶态，进度不变。
 */
enum class DrivePhase { EXIT, ENTERING, DRIVING, EXIT_CONFIRM }

class DriveModeState {

    var phase: DrivePhase = DrivePhase.EXIT
        private set

    var playing: Boolean = false
        private set

    /** 当前倍速，循环档位见 [SPEED_STEPS]。 */
    var speed: Float = 1f
        private set

    /** 当前播放进度（毫秒）。 */
    var positionMs: Long = 0L
        private set

    /** 书名 / 章节标题是否处于隐私遮罩态。 */
    var masked: Boolean = true
        private set

    /** 进入驾驶模式前快照的进度；退出确认后回传。 */
    private var savedPositionMs: Long = 0L

    /** 遮罩渲染失败兜底：true 时 UI 落纯色遮罩，不尝试文字 / 图片层。 */
    var maskRenderFallback: Boolean = false
        private set

    /** 进入驾驶模式；快照当前进度，遮罩书名。 */
    fun enter(positionMs: Long): Boolean {
        if (phase != DrivePhase.EXIT) return false
        savedPositionMs = positionMs
        this.positionMs = positionMs
        phase = DrivePhase.ENTERING
        phase = DrivePhase.DRIVING
        masked = true
        return true
    }

    fun togglePlay(): Boolean {
        if (phase != DrivePhase.DRIVING && phase != DrivePhase.EXIT_CONFIRM) return false
        playing = !playing
        return true
    }

    /** 快退 15 秒，钳到 0 不下溢。 */
    fun seekBack15(): Long {
        positionMs = (positionMs - 15_000L).coerceAtLeast(0L)
        return positionMs
    }

    /** 快进 30 秒；无时长上界由调用侧章节进度兜底。 */
    fun seekForward30(): Long {
        positionMs += 30_000L
        return positionMs
    }

    /** 倍速循环：0.8 → 1.0 → 1.25 → 1.5 → 2.0。 */
    fun cycleSpeed(): Float {
        val next = SPEED_STEPS[(SPEED_STEPS.indexOf(speed) + 1) % SPEED_STEPS.size]
        speed = next
        return speed
    }

    /** 请求退出；进入退出确认态。 */
    fun exitRequest(): Boolean {
        if (phase != DrivePhase.DRIVING) return false
        phase = DrivePhase.EXIT_CONFIRM
        return true
    }

    /** 确认退出：恢复进入前进度，解除遮罩。 */
    fun exitConfirm(): Long {
        phase = DrivePhase.EXIT
        positionMs = savedPositionMs
        masked = false
        return savedPositionMs
    }

    /** 取消退出：留在驾驶态，进度与遮罩不变。 */
    fun exitCancel(): Boolean {
        if (phase != DrivePhase.EXIT_CONFIRM) return false
        phase = DrivePhase.DRIVING
        return true
    }

    /** 遮罩渲染失败：置纯色兜底标记，UI 不再尝试分层渲染。 */
    fun markMaskRenderFailed() {
        maskRenderFallback = true
    }

    /** 遮罩态展示文案；遮罩解除后由 UI 显示原书名。 */
    val maskedTitle: String
        get() = if (masked) "隐私遮罩中，退出恢复" else ""

    companion object {
        /** 驾驶态倍速循环档位。 */
        val SPEED_STEPS: List<Float> = listOf(0.8f, 1f, 1.25f, 1.5f, 2f)
    }
}
