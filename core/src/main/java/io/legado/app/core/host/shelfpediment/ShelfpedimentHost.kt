package io.legado.app.core.host.shelfpediment

/**
 * 状态机回执：下一态 + 标记 + 可读原因；FAILED 时状态保持上一有效快照。
 *
 * @param state 迁移后的楣部快照
 * @param mark 判定标记；FAILED 时 [reason] 非空
 * @param reason 拦截原因；正常通过为 null
 */
data class PedimentResult(
    val state: PedimentState,
    val mark: PedimentMark,
    val reason: String?,
)

/**
 * 山花楣状态机（纯 JVM，无渲染、无系统时钟、无平台类型）。
 *
 * 迁移口径：
 * - tympanumHeightMm 钳到 [50, 900]，pitchDeg 钳到 [5, 60]，越界计 clamped；
 * - poise = min(1, height/900*0.4 + pitch/60*0.6)，再钳到 [0,1]；
 * - pitchDeg < 10 判压塌，计 crushed；同 height+pitch 重复提交计 idempotent；
 * - 非有限浮点输入兜底进 Failed；Reset 回到未设楣高初始态，累计统计不清零。
 */
class ShelfpedimentHost {

    private companion object {
        const val HEIGHT_MIN = 50f
        const val HEIGHT_MAX = 900f
        const val PITCH_MIN = 5
        const val PITCH_MAX = 60
        const val CRUSH_THRESHOLD = 10
    }

    private var height: Float? = null
    private var pitch: Int? = null
    private var everClamped = false
    private var everCrushed = false
    private var wasCrushed = false
    private var failedReason: String? = null
    private val recorder = ShelfpedimentStatsRecorder()

    /** 投递一个楣部事件，返回迁移回执。 */
    fun accept(event: PedimentEvent): PedimentResult {
        recorder.recordEvent()
        return when (event) {
            is PedimentEvent.SetHeight -> onSetHeight(event.v)
            is PedimentEvent.SetPitch -> onSetPitch(event.n)
            is PedimentEvent.Reset -> onReset()
        }
    }

    /** 当前累计统计只读快照。 */
    fun stats(): ShelfpedimentStats = recorder.snapshot()

    /** 当前楣部只读快照。 */
    fun state(): PedimentState = buildState()

    /** 当前宿主显式状态。 */
    fun stage(): PedimentStage = refreshStage()

    private fun onSetHeight(raw: Float): PedimentResult {
        if (!raw.isFinite()) {
            return fail("楣高含非有限浮点值：$raw")
        }
        val clampedValue = raw.coerceIn(HEIGHT_MIN, HEIGHT_MAX)
        val wasClamped = raw < HEIGHT_MIN || raw > HEIGHT_MAX
        val repeat = height != null && pitch != null && height == clampedValue
        if (wasClamped) {
            recorder.recordClamped()
            everClamped = true
        }
        if (repeat) {
            recorder.recordIdempotent()
        }
        height = clampedValue
        // 判据④归属坡度维度：坡度未齐套前不据默认下限判压塌（次维守卫）。
        val crushed = pitch != null && (pitch ?: PITCH_MIN) < CRUSH_THRESHOLD
        if (crushed && !wasCrushed) {
            recorder.recordCrushed()
            everCrushed = true
        }
        wasCrushed = crushed
        return publish(mark(repeat, crushed, wasClamped), null)
    }

    private fun onSetPitch(raw: Int): PedimentResult {
        val clampedValue = raw.coerceIn(PITCH_MIN, PITCH_MAX)
        val wasClamped = raw < PITCH_MIN || raw > PITCH_MAX
        val repeat = pitch != null && height != null && pitch == clampedValue
        if (wasClamped) {
            recorder.recordClamped()
            everClamped = true
        }
        if (repeat) {
            recorder.recordIdempotent()
        }
        pitch = clampedValue
        val crushed = clampedValue < CRUSH_THRESHOLD
        if (crushed && !wasCrushed) {
            recorder.recordCrushed()
            everCrushed = true
        }
        wasCrushed = crushed
        return publish(mark(repeat, crushed, wasClamped), null)
    }

    private fun onReset(): PedimentResult {
        height = null
        pitch = null
        everClamped = false
        everCrushed = false
        wasCrushed = false
        failedReason = null
        return publish(PedimentMark.OK, null)
    }

    private fun fail(reason: String): PedimentResult {
        failedReason = reason
        return publish(PedimentMark.FAILED, reason)
    }

    private fun effectivePitch(): Int = pitch ?: PITCH_MIN

    private fun buildState(): PedimentState {
        val h = height ?: HEIGHT_MIN
        val p = effectivePitch()
        return PedimentState(PedimentSpec(h, p), poise(h, p), p < CRUSH_THRESHOLD)
    }

    private fun poise(h: Float, p: Int): Float {
        val raw = h / HEIGHT_MAX * 0.4f + p / 60f * 0.6f
        return minOf(1f, raw).coerceIn(0f, 1f)
    }

    private fun refreshStage(): PedimentStage = when {
        failedReason != null -> PedimentStage.Failed
        height == null -> PedimentStage.Empty
        everClamped || everCrushed -> PedimentStage.Degraded
        else -> PedimentStage.Ready
    }

    private fun mark(idempotent: Boolean, crushed: Boolean, clamped: Boolean): PedimentMark = when {
        idempotent -> PedimentMark.IDEMPOTENT
        crushed -> PedimentMark.CRUSHED
        clamped -> PedimentMark.CLAMPED
        else -> PedimentMark.OK
    }

    private fun publish(mark: PedimentMark, reason: String?): PedimentResult =
        PedimentResult(buildState(), mark, reason)
}
