package io.legado.app.core.host.shelfcrepidoma

/**
 * 状态机回执：下一态 + 标记 + 可读原因；FAILED 预留，纯 Int 输入路径不会发出。
 *
 * @param state 迁移后的台基快照
 * @param mark 判定标记；FAILED 时 [reason] 非空
 * @param reason 拦截原因；正常通过为 null
 */
data class CrepidomaResult(
    val state: CrepidomaState,
    val mark: CrepidomaMark,
    val reason: String?,
)

/**
 * 台基石阶状态机（纯 JVM，无渲染、无系统时钟、无平台类型）。
 * 为什么这样做：台阶层数与总高的钳制、单阶过陡判定收口在本类，视觉层只发事件
 * 不就地改快照，避免稳固度与过陡标记在壳层各算一套。
 *
 * 迁移口径：
 * - steps 钳到 [1, 9]，totalHeightMm 钳到 [80, 1600]，越界计 clamped；
 * - stepperMm = totalHeightMm / steps（整数除法），
 *   steadiness = min(1, 160 / stepperMm)，再钳到 [0,1]；
 * - stepperMm > 220 判过陡，计 steep；同 steps+height 重复提交计 idempotent；
 * - Reset 回到未设台阶初始态，累计统计不清零。
 */
class ShelfcrepidomaHost {

    private companion object {
        const val STEPS_MIN = 1
        const val STEPS_MAX = 9
        const val HEIGHT_MIN = 80
        const val HEIGHT_MAX = 1600
        const val STEEP_LIMIT = 220
        const val STEADY_BENCH = 160f
    }

    private var steps: Int? = null
    private var height: Int? = null
    private var everClamped = false
    private var everSteep = false
    private var failedReason: String? = null
    private val recorder = ShelfcrepidomaStatsRecorder()

    /** 投递一个台基事件，返回迁移回执。 */
    fun accept(event: CrepidomaEvent): CrepidomaResult {
        recorder.recordEvent()
        return when (event) {
            is CrepidomaEvent.SetSteps -> onSetSteps(event.n)
            is CrepidomaEvent.SetHeight -> onSetHeight(event.mm)
            is CrepidomaEvent.Reset -> onReset()
        }
    }

    /** 当前累计统计只读快照。 */
    fun stats(): ShelfcrepidomaStats = recorder.snapshot()

    /** 当前台基只读快照。 */
    fun state(): CrepidomaState = buildState()

    /** 当前宿主显式状态。 */
    fun stage(): CrepidomaStage = refreshStage()

    private fun onSetSteps(raw: Int): CrepidomaResult {
        val clampedValue = raw.coerceIn(STEPS_MIN, STEPS_MAX)
        val wasClamped = raw < STEPS_MIN || raw > STEPS_MAX
        val repeat = steps != null && height != null && steps == clampedValue
        if (wasClamped) {
            recorder.recordClamped()
            everClamped = true
        }
        if (repeat) {
            recorder.recordIdempotent()
        }
        steps = clampedValue
        val steep = effectiveStepper() > STEEP_LIMIT
        if (steep) {
            recorder.recordSteep()
            everSteep = true
        }
        return publish(mark(repeat, steep, wasClamped), null)
    }

    private fun onSetHeight(raw: Int): CrepidomaResult {
        val clampedValue = raw.coerceIn(HEIGHT_MIN, HEIGHT_MAX)
        val wasClamped = raw < HEIGHT_MIN || raw > HEIGHT_MAX
        val repeat = height != null && steps != null && height == clampedValue
        if (wasClamped) {
            recorder.recordClamped()
            everClamped = true
        }
        if (repeat) {
            recorder.recordIdempotent()
        }
        height = clampedValue
        val steep = effectiveStepper() > STEEP_LIMIT
        if (steep) {
            recorder.recordSteep()
            everSteep = true
        }
        return publish(mark(repeat, steep, wasClamped), null)
    }

    private fun onReset(): CrepidomaResult {
        steps = null
        height = null
        everClamped = false
        everSteep = false
        failedReason = null
        return publish(CrepidomaMark.OK, null)
    }

    private fun effectiveHeight(): Int = height ?: HEIGHT_MIN

    private fun effectiveStepper(): Int {
        val s = steps ?: STEPS_MIN
        return effectiveHeight() / s
    }

    private fun buildState(): CrepidomaState {
        val s = steps ?: STEPS_MIN
        val h = effectiveHeight()
        val stepper = h / s
        return CrepidomaState(CrepidomaSpec(s, h), steadiness(stepper), stepper > STEEP_LIMIT)
    }

    private fun steadiness(stepper: Int): Float {
        val raw = STEADY_BENCH / stepper.toFloat()
        return minOf(1f, raw).coerceIn(0f, 1f)
    }

    private fun refreshStage(): CrepidomaStage = when {
        failedReason != null -> CrepidomaStage.Failed
        steps == null -> CrepidomaStage.Empty
        everClamped || everSteep -> CrepidomaStage.Degraded
        else -> CrepidomaStage.Ready
    }

    private fun mark(idempotent: Boolean, steep: Boolean, clamped: Boolean): CrepidomaMark = when {
        idempotent -> CrepidomaMark.IDEMPOTENT
        steep -> CrepidomaMark.STEEP
        clamped -> CrepidomaMark.CLAMPED
        else -> CrepidomaMark.OK
    }

    private fun publish(mark: CrepidomaMark, reason: String?): CrepidomaResult =
        CrepidomaResult(buildState(), mark, reason)
}
