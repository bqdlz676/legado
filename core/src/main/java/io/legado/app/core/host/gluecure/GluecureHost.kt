package io.legado.app.core.host.gluecure

/**
 * 胶层固化计时宿主（纯 JVM，无 IO、无系统时钟、无协程、无正则、无随机）。
 *
 * 判定口径（按顺序命中即返回）：
 * - 探测时刻或开始时刻为负数：进 Failed 态，给时钟核对建议。
 * - 探测时刻早于开始时刻：进 Failed 态，给时刻倒流提示。
 * - 胶性不在 1..3：进 Failed 态，给胶性重选建议。
 * - 开始时刻为 0：进 Empty 态，给尚未开始提示。
 * - 已固化时长达到阈值：进 Ready 态；否则进 Degraded 态，给等待建议。
 *
 * 标准胶性可翻阈值为 12000 毫秒；快干 8000、慢干 16000。时长全部走 Long，
 * 不做浮点除法。
 */
class GluecureHost {

    private val recorder = GluecureStatsRecorder()

    private var initialized = false
    private var current: CureStage = CureStage.Empty
    private var last: CureOut = idleState()

    /** 投递一个固化探测事件，返回固化进度结果。
     * 为什么单设事件入口：壳层只发封闭事件不直改内部状态，保证探测与复位共用同一套统计口径。 */
    fun accept(event: CureEvent): CureOut = when (event) {
        is CureEvent.Probe -> probe(
            nowMs = event.nowMs,
            startMs = event.startMs,
            kind = event.kind,
        )

        CureEvent.Reset -> onReset()
    }

    /** 上报探测时刻、开始时刻与胶性，返回已固化时长与可翻判定。 */
    fun probe(nowMs: Long, startMs: Long, kind: Int): CureOut {
        recorder.recordEvent()
        if (nowMs < 0L || startMs < 0L) {
            recorder.recordFailed()
            recorder.recordClockNegative()
            current = CureStage.Failed
            initialized = true
            last = failedOut(nowMs, startMs, kind, KEY_CLOCK, MSG_CLOCK, SUG_CLOCK, REASON_CLOCK)
            return last
        }
        if (nowMs < startMs) {
            recorder.recordFailed()
            recorder.recordBackward()
            current = CureStage.Failed
            initialized = true
            last = failedOut(nowMs, startMs, kind, KEY_BACKWARD, MSG_BACKWARD, SUG_BACKWARD, REASON_BACKWARD)
            return last
        }
        if (kind != KIND_FAST && kind != KIND_STANDARD && kind != KIND_SLOW) {
            recorder.recordFailed()
            recorder.recordKindIllegal()
            current = CureStage.Failed
            initialized = true
            last = failedOut(nowMs, startMs, kind, KEY_KIND, MSG_KIND, SUG_KIND, REASON_KIND)
            return last
        }
        if (startMs == 0L) {
            recorder.recordEmpty()
            recorder.recordNotStarted()
            current = CureStage.Empty
            initialized = true
            last = CureOut(
                nowMs,
                startMs,
                kind,
                0L,
                false,
                0L,
                thresholdForKind(kind),
                KEY_NOT_STARTED,
                MSG_NOT_STARTED,
                SUG_NOT_STARTED,
                REASON_NOT_STARTED,
            )
            return last
        }
        val threshold = thresholdForKind(kind)
        val elapsed = nowMs - startMs
        val canTurn = elapsed >= threshold
        val remaining = if (canTurn) 0L else threshold - elapsed
        if (canTurn) {
            recorder.recordReady()
            recorder.recordCured()
            current = CureStage.Ready
            initialized = true
            last = CureOut(
                nowMs,
                startMs,
                kind,
                elapsed,
                true,
                remaining,
                threshold,
                KEY_CURED,
                MSG_CURED,
                SUG_CURED,
                REASON_OK,
            )
            return last
        }
        recorder.recordDegraded()
        recorder.recordCuring()
        current = CureStage.Degraded
        initialized = true
        last = CureOut(
            nowMs,
            startMs,
            kind,
            elapsed,
            false,
            remaining,
            threshold,
            KEY_CURING,
            MSG_CURING,
            SUG_CURING,
            REASON_CURING,
        )
        return last
    }

    /** 当前固化进度只读结果。 */
    fun state(): CureOut = last

    /** 当前宿主显式状态。 */
    fun stage(): CureStage = if (!initialized) CureStage.Empty else current

    /** 当前累计统计只读快照。 */
    fun stats(): GluecureStats = recorder.snapshot()

    private fun onReset(): CureOut {
        initialized = false
        current = CureStage.Empty
        last = idleState()
        return last
    }

    private fun idleState(): CureOut =
        CureOut(0L, 0L, 0, 0L, false, 0L, 0L, "", "", "", REASON_OK)

    private fun failedOut(
        nowMs: Long,
        startMs: Long,
        kind: Int,
        key: String,
        message: String,
        suggestion: String,
        reason: String,
    ): CureOut = CureOut(
        nowMs,
        startMs,
        kind,
        0L,
        false,
        0L,
        0L,
        key,
        message,
        suggestion,
        reason,
    )

    private fun thresholdForKind(kind: Int): Long = when (kind) {
        KIND_FAST -> THRESHOLD_FAST
        KIND_SLOW -> THRESHOLD_SLOW
        else -> THRESHOLD_STANDARD
    }

    private companion object {
        const val KIND_FAST = 1
        const val KIND_STANDARD = 2
        const val KIND_SLOW = 3

        const val THRESHOLD_FAST = 8000L
        const val THRESHOLD_STANDARD = 12000L
        const val THRESHOLD_SLOW = 16000L

        const val KEY_CLOCK = "glue.cure.clock"
        const val KEY_BACKWARD = "glue.cure.backward"
        const val KEY_KIND = "glue.cure.kind"
        const val KEY_NOT_STARTED = "glue.cure.notstarted"
        const val KEY_CURING = "glue.cure.curing"
        const val KEY_CURED = "glue.cure.cured"

        const val MSG_CLOCK = "时刻为负数，计时参数非法。"
        const val MSG_BACKWARD = "探测时刻早于开始时刻，时间倒流。"
        const val MSG_KIND = "胶性不在可选范围内。"
        const val MSG_NOT_STARTED = "胶层尚未开始固化。"
        const val MSG_CURING = "胶层仍在固化，暂不可翻页。"
        const val MSG_CURED = "胶层已固化，可以翻页。"

        const val SUG_CLOCK = "核对上下胶时刻，确保均为非负毫秒时间戳。"
        const val SUG_BACKWARD = "重新记录开始上胶的时刻。"
        const val SUG_KIND = "在快干、标准、慢干三种胶性中重选。"
        const val SUG_NOT_STARTED = "上胶开始后再查看固化进度。"
        const val SUG_CURING = "静置等待剩余毫秒数后再翻页。"
        const val SUG_CURED = "轻翻书页检查书脊是否服帖。"

        const val REASON_CLOCK = "clock"
        const val REASON_BACKWARD = "backward"
        const val REASON_KIND = "kind"
        const val REASON_NOT_STARTED = "notstarted"
        const val REASON_CURING = "curing"
        const val REASON_OK = "ok"
    }
}
