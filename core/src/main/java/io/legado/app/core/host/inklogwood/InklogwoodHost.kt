package io.legado.app.core.host.inklogwood

import kotlin.math.min

/**
 * 状态机回执：下一态 + 标记 + 可读原因；FAILED 时状态保持上一有效快照。
 *
 * @param state 迁移后的染黑快照
 * @param mark 判定标记；FAILED 时 [reason] 非空
 * @param reason 拦截原因；正常通过为 null
 */
data class LogwoodResult(
    val state: LogwoodState,
    val mark: LogwoodMark,
    val reason: String?,
)

/**
 * 苏木黑状态机（纯 JVM，无渲染、无系统时钟、无平台类型）。
 *
 * 迁移口径：
 * - steeps 钳到 [0, 12]，ironMordant 钳到 [0, 1]，越界计 clamped；
 * - depth = min(1, steeps/12*0.65 + iron*0.35)，再钳到 [0,1]；
 * - ironMordant > 0.7 判定偏灰，计 greying；同 steeps+iron 重复提交计 idempotent；
 * - 非有限浮点输入兜底进 Failed；Reset 回到未设浸出初始态，累计统计不清零。
 */
class InklogwoodHost {

    private companion object {
        const val STEEPS_MIN = 0
        const val STEEPS_MAX = 12

        /** 浸出次数归一满量程：12 次时浸出项满额（判据③）。 */
        const val STEEPS_BASE = 12f
        const val IRON_LOWER = 0f
        const val IRON_UPPER = 1f
        const val GREY_LIMIT = 0.7f
    }

    private var steeps: Int? = null
    private var iron: Float? = null
    private var everClamped = false
    private var everGreying = false
    private var failedReason: String? = null
    private val recorder = InklogwoodStatsRecorder()

    /** 投递一个染黑事件，返回迁移回执。 */
    fun accept(event: LogwoodEvent): LogwoodResult {
        recorder.recordEvent()
        return when (event) {
            is LogwoodEvent.SetSteeps -> onSetSteeps(event.n)
            is LogwoodEvent.SetIron -> onSetIron(event.v)
            is LogwoodEvent.Reset -> onReset()
        }
    }

    /** 当前累计统计只读快照。 */
    fun stats(): InklogwoodStats = recorder.snapshot()

    /** 当前染黑只读快照。 */
    fun state(): LogwoodState = buildState()

    /** 当前宿主显式状态。 */
    fun stage(): LogwoodStage = refreshStage()

    private fun onSetSteeps(raw: Int): LogwoodResult {
        val clampedValue = raw.coerceIn(STEEPS_MIN, STEEPS_MAX)
        val wasClamped = raw < STEEPS_MIN || raw > STEEPS_MAX
        val repeat = steeps != null && iron != null && steeps == clampedValue
        if (wasClamped) {
            recorder.recordClamped()
            everClamped = true
        }
        if (repeat) {
            recorder.recordIdempotent()
        }
        steeps = clampedValue
        val greying = effectiveIron() > GREY_LIMIT
        if (greying) {
            recorder.recordGreying()
            everGreying = true
        }
        return publish(mark(repeat, greying, wasClamped), null)
    }

    private fun onSetIron(raw: Float): LogwoodResult {
        if (!raw.isFinite()) {
            return fail("铁媒量含非有限浮点值：$raw")
        }
        val clampedValue = raw.coerceIn(IRON_LOWER, IRON_UPPER)
        val wasClamped = raw < IRON_LOWER || raw > IRON_UPPER
        val repeat = iron != null && steeps != null && iron == clampedValue
        if (wasClamped) {
            recorder.recordClamped()
            everClamped = true
        }
        if (repeat) {
            recorder.recordIdempotent()
        }
        iron = clampedValue
        val greying = clampedValue > GREY_LIMIT
        if (greying) {
            recorder.recordGreying()
            everGreying = true
        }
        return publish(mark(repeat, greying, wasClamped), null)
    }

    private fun onReset(): LogwoodResult {
        steeps = null
        iron = null
        everClamped = false
        everGreying = false
        failedReason = null
        return publish(LogwoodMark.OK, null)
    }

    private fun fail(reason: String): LogwoodResult {
        failedReason = reason
        return publish(LogwoodMark.FAILED, reason)
    }

    private fun effectiveIron(): Float = iron ?: IRON_LOWER

    private fun buildState(): LogwoodState {
        val s = steeps ?: STEEPS_MIN
        val i = effectiveIron()
        return LogwoodState(LogwoodSpec(s, i), depth(s, i), i > GREY_LIMIT)
    }

    private fun depth(s: Int, i: Float): Float {
        val raw = s / STEEPS_BASE * 0.65f + i * 0.35f
        return min(1f, raw).coerceIn(0f, 1f)
    }

    private fun refreshStage(): LogwoodStage = when {
        failedReason != null -> LogwoodStage.Failed
        steeps == null -> LogwoodStage.Empty
        everClamped || everGreying -> LogwoodStage.Degraded
        else -> LogwoodStage.Ready
    }

    private fun mark(idempotent: Boolean, greying: Boolean, clamped: Boolean): LogwoodMark = when {
        idempotent -> LogwoodMark.IDEMPOTENT
        greying -> LogwoodMark.GREYING
        clamped -> LogwoodMark.CLAMPED
        else -> LogwoodMark.OK
    }

    private fun publish(mark: LogwoodMark, reason: String?): LogwoodResult =
        LogwoodResult(buildState(), mark, reason)
}
