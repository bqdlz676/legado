package io.legado.app.core.host.inkdutchpink

import kotlin.math.min

/**
 * 状态机回执：下一态 + 标记 + 可读原因；FAILED 时状态保持上一有效快照。
 *
 * @param state 迁移后的配色快照
 * @param mark 判定标记；FAILED 时 [reason] 非空
 * @param reason 拦截原因；正常通过为 null
 */
data class DutchpinkResult(
    val state: DutchpinkState,
    val mark: DutchpinkMark,
    val reason: String?,
)

/**
 * 荷兰粉状态机（纯 JVM，无渲染、无系统时钟、无平台类型）。
 *
 * 迁移口径：
 * - madderBase 与 chalkLoad 均钳到 [0, 1]，越界计 clamped；
 * - warmth = min(1, madderBase*0.7 + (1-chalkLoad)*0.3)，再钳到 [0,1]；
 * - chalkLoad > 0.8 判定泛碱，计 chalky；同 base+chalk 重复提交计 idempotent；
 * - 非有限浮点输入兜底进 Failed；Reset 回到未设茜素底初始态，累计统计不清零。
 */
class InkdutchpinkHost {

    private companion object {
        const val LOWER = 0f
        const val UPPER = 1f
        const val CHALKY_LIMIT = 0.8f
    }

    private var base: Float? = null
    private var chalk: Float? = null
    private var everClamped = false
    private var everChalky = false
    private var failedReason: String? = null
    private val recorder = InkdutchpinkStatsRecorder()

    /** 投递一个配色事件，返回迁移回执。 */
    fun accept(event: DutchpinkEvent): DutchpinkResult {
        recorder.recordEvent()
        return when (event) {
            is DutchpinkEvent.SetBase -> onSetBase(event.v)
            is DutchpinkEvent.SetChalk -> onSetChalk(event.v)
            is DutchpinkEvent.Reset -> onReset()
        }
    }

    /** 当前累计统计只读快照。 */
    fun stats(): InkdutchpinkStats = recorder.snapshot()

    /** 当前配色只读快照。 */
    fun state(): DutchpinkState = buildState()

    /** 当前宿主显式状态。 */
    fun stage(): DutchpinkStage = refreshStage()

    private fun onSetBase(raw: Float): DutchpinkResult {
        if (!raw.isFinite()) {
            return fail("茜素底含非有限浮点值：$raw")
        }
        val clampedValue = raw.coerceIn(LOWER, UPPER)
        val wasClamped = raw < LOWER || raw > UPPER
        val repeat = base != null && chalk != null && base == clampedValue
        if (wasClamped) {
            recorder.recordClamped()
            everClamped = true
        }
        if (repeat) {
            recorder.recordIdempotent()
        }
        base = clampedValue
        val chalky = effectiveChalk() > CHALKY_LIMIT
        if (chalky) {
            recorder.recordChalky()
            everChalky = true
        }
        return publish(mark(repeat, chalky, wasClamped), null)
    }

    private fun onSetChalk(raw: Float): DutchpinkResult {
        if (!raw.isFinite()) {
            return fail("白垩量含非有限浮点值：$raw")
        }
        val clampedValue = raw.coerceIn(LOWER, UPPER)
        val wasClamped = raw < LOWER || raw > UPPER
        val repeat = chalk != null && base != null && chalk == clampedValue
        if (wasClamped) {
            recorder.recordClamped()
            everClamped = true
        }
        if (repeat) {
            recorder.recordIdempotent()
        }
        chalk = clampedValue
        val chalky = clampedValue > CHALKY_LIMIT
        if (chalky) {
            recorder.recordChalky()
            everChalky = true
        }
        return publish(mark(repeat, chalky, wasClamped), null)
    }

    private fun onReset(): DutchpinkResult {
        base = null
        chalk = null
        everClamped = false
        everChalky = false
        failedReason = null
        return publish(DutchpinkMark.OK, null)
    }

    private fun fail(reason: String): DutchpinkResult {
        failedReason = reason
        return publish(DutchpinkMark.FAILED, reason)
    }

    private fun effectiveChalk(): Float = chalk ?: LOWER

    private fun buildState(): DutchpinkState {
        val b = base ?: LOWER
        val c = effectiveChalk()
        return DutchpinkState(DutchpinkSpec(b, c), warmth(b, c), c > CHALKY_LIMIT)
    }

    private fun warmth(b: Float, c: Float): Float {
        val raw = b * 0.7f + (1f - c) * 0.3f
        return min(UPPER, raw).coerceIn(LOWER, UPPER)
    }

    private fun refreshStage(): DutchpinkStage = when {
        failedReason != null -> DutchpinkStage.Failed
        base == null -> DutchpinkStage.Empty
        everClamped || everChalky -> DutchpinkStage.Degraded
        else -> DutchpinkStage.Ready
    }

    private fun mark(idempotent: Boolean, chalky: Boolean, clamped: Boolean): DutchpinkMark = when {
        idempotent -> DutchpinkMark.IDEMPOTENT
        chalky -> DutchpinkMark.CHALKY
        clamped -> DutchpinkMark.CLAMPED
        else -> DutchpinkMark.OK
    }

    private fun publish(mark: DutchpinkMark, reason: String?): DutchpinkResult =
        DutchpinkResult(buildState(), mark, reason)
}
