package io.legado.app.core.host.shelfstylobate

/**
 * 状态机回执：下一态 + 标记 + 可读原因；FAILED 时状态保持上一有效快照。
 *
 * @param state 迁移后的台座快照
 * @param mark 判定标记；FAILED 时 [reason] 非空
 * @param reason 拦截原因；正常通过为 null
 */
data class StylobateResult(
    val state: StylobateState,
    val mark: StylobateMark,
    val reason: String?,
)

/**
 * 柱座台状态机（纯 JVM，无渲染、无系统时钟、无平台类型）。
 *
 * 迁移口径：
 * - deckDepthMm 钳到 [50, 1200]，stepCount 钳到 [1, 5]，越界计 clamped；
 * - levelness = min(1, deckDepthMm/1200*0.55 + stepCount/5*0.45)，再钳到 [0,1]；
 * - stepCount < 2 判沉降，计 subsided；同 depth+steps 重复提交计 idempotent；
 * - 非有限浮点输入兜底进 Failed；Reset 回到未设台面初始态，累计统计不清零。
 */
class ShelfstylobateHost {

    private companion object {
        const val DEPTH_MIN = 50f
        const val DEPTH_MAX = 1200f
        const val STEP_MIN = 1
        const val STEP_MAX = 5
    }

    private var depth: Float? = null
    private var steps: Int? = null
    private var everClamped = false
    private var everSubsided = false
    private var failedReason: String? = null
    private val recorder = ShelfstylobateStatsRecorder()

    /** 投递一个台座事件，返回迁移回执。 */
    fun accept(event: StylobateEvent): StylobateResult {
        recorder.recordEvent()
        return when (event) {
            is StylobateEvent.SetDepth -> onSetDepth(event.v)
            is StylobateEvent.SetSteps -> onSetSteps(event.n)
            is StylobateEvent.Reset -> onReset()
        }
    }

    /** 当前累计统计只读快照。 */
    fun stats(): ShelfstylobateStats = recorder.snapshot()

    /** 当前台座只读快照。 */
    fun state(): StylobateState = buildState()

    /** 当前宿主显式状态。 */
    fun stage(): StylobateStage = refreshStage()

    private fun onSetDepth(raw: Float): StylobateResult {
        if (!raw.isFinite()) {
            return fail("台面进深含非有限浮点值：$raw")
        }
        val clampedValue = raw.coerceIn(DEPTH_MIN, DEPTH_MAX)
        val wasClamped = raw < DEPTH_MIN || raw > DEPTH_MAX
        val repeat = depth != null && steps != null && depth == clampedValue
        if (wasClamped) {
            recorder.recordClamped()
            everClamped = true
        }
        if (repeat) {
            recorder.recordIdempotent()
        }
        depth = clampedValue
        val subsided = effectiveSteps() < 2
        if (subsided) {
            recorder.recordSubsided()
            everSubsided = true
        }
        return publish(mark(repeat, subsided, wasClamped), null)
    }

    private fun onSetSteps(raw: Int): StylobateResult {
        val clampedValue = raw.coerceIn(STEP_MIN, STEP_MAX)
        val wasClamped = raw < STEP_MIN || raw > STEP_MAX
        val repeat = steps != null && depth != null && steps == clampedValue
        if (wasClamped) {
            recorder.recordClamped()
            everClamped = true
        }
        if (repeat) {
            recorder.recordIdempotent()
        }
        steps = clampedValue
        val subsided = clampedValue < 2
        if (subsided) {
            recorder.recordSubsided()
            everSubsided = true
        }
        return publish(mark(repeat, subsided, wasClamped), null)
    }

    private fun onReset(): StylobateResult {
        depth = null
        steps = null
        everClamped = false
        everSubsided = false
        failedReason = null
        return publish(StylobateMark.OK, null)
    }

    private fun fail(reason: String): StylobateResult {
        failedReason = reason
        return publish(StylobateMark.FAILED, reason)
    }

    private fun effectiveSteps(): Int = steps ?: STEP_MIN

    private fun buildState(): StylobateState {
        val d = depth ?: DEPTH_MIN
        val s = effectiveSteps()
        return StylobateState(StylobateSpec(d, s), levelness(d, s), s < 2)
    }

    private fun levelness(d: Float, s: Int): Float {
        val raw = d / DEPTH_MAX * 0.55f + s / 5f * 0.45f
        return minOf(1f, raw).coerceIn(0f, 1f)
    }

    private fun refreshStage(): StylobateStage = when {
        failedReason != null -> StylobateStage.Failed
        depth == null -> StylobateStage.Empty
        everClamped || everSubsided -> StylobateStage.Degraded
        else -> StylobateStage.Ready
    }

    private fun mark(idempotent: Boolean, subsided: Boolean, clamped: Boolean): StylobateMark = when {
        idempotent -> StylobateMark.IDEMPOTENT
        subsided -> StylobateMark.SUBSIDED
        clamped -> StylobateMark.CLAMPED
        else -> StylobateMark.OK
    }

    private fun publish(mark: StylobateMark, reason: String?): StylobateResult =
        StylobateResult(buildState(), mark, reason)
}
