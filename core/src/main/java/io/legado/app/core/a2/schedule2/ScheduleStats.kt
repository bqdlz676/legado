package io.legado.app.core.a2.schedule2

/**
 * 排程层画像快照：窗口数、zeroLen/emptyMask/invalid 计数、平均窗口长度。
 *
 * 平均长度只取合法非零窗口：零长与非法窗口不参与均值，否则会把均值拉低、掩盖真实排程密度。
 */
data class ScheduleStats(
    val windows: Long,
    val zeroLen: Long,
    val emptyMask: Long,
    val invalid: Long,
    val totalMinutes: Long,
) {

    companion object {
        /** 空基线：四项计数与总时长归零。 */
        val Empty: ScheduleStats = ScheduleStats(0, 0, 0, 0, 0)
    }

    /** 合法非零窗口数；均值分母。 */
    val validWindows: Long get() = windows - zeroLen - invalid

    /** 平均窗口长度（分钟）；无合法窗口时为 0，不除零。 */
    val avgWindowMinutes: Double
        get() = if (validWindows == 0L) 0.0 else totalMinutes.toDouble() / validWindows
}

/** 累计窗口与重复展开事件，收口为只读快照。 */
class ScheduleProfiler {

    private var windows = 0L
    private var zeroLen = 0L
    private var emptyMask = 0L
    private var invalid = 0L
    private var totalMinutes = 0L

    fun recordSlot(result: SlotResult) {
        windows++
        when (result.status) {
            SlotStatus.ZERO_LEN -> zeroLen++
            SlotStatus.INVALID -> invalid++
            SlotStatus.VALID -> totalMinutes += result.slot!!.lengthMinutes
        }
    }

    fun recordRepeat(result: RepeatResult) {
        when (result.status) {
            RepeatStatus.EMPTY_MASK -> emptyMask++
            RepeatStatus.INVALID -> invalid++
            RepeatStatus.OK -> Unit
        }
    }

    fun snapshot(): ScheduleStats =
        ScheduleStats(windows, zeroLen, emptyMask, invalid, totalMinutes)
}
