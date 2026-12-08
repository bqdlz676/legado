package io.legado.app.core.host.readingthermae

/**
 * 状态机回执：下一态 + 标记 + 可读原因；FAILED 预留，纯 Int 输入路径不会发出。
 *
 * @param state 迁移后的浴场快照
 * @param mark 判定标记；FAILED 时 [reason] 非空
 * @param reason 拦截原因；正常通过为 null
 */
data class ThermaeResult(
    val state: ThermaeState,
    val mark: ThermaeMark,
    val reason: String?,
)

/**
 * 浴场读室状态机（纯 JVM，无渲染、无系统时钟、无平台类型；为什么这样做：事件进、回执出，
 * 水温 / 池数钳制、舒适度折算与闷浊判定收口在本类，接线侧只能发事件不能就地改快照；
 * 适用条件：纯 JVM 调度层，不持有书房 / 平台类型，本包与其他 host 子包互不 import）。
 *
 * 迁移口径：
 * - waterTempC 钳到 [10, 60]，pools 钳到 [1, 5]，越界计 clamped；
 * - comfort = min(1, (60-temp)/50*0.55 + pools/5*0.45)，再钳到 [0,1]；
 * - waterTempC > 45 判定闷浊，计 stuffy；同 temp+pools 重复提交计 idempotent；
 * - Reset 回到未设水温初始态，累计统计不清零。
 */
class ReadingthermaeHost {

    private companion object {
        const val TEMP_MIN = 10
        const val TEMP_MAX = 60
        const val POOLS_MIN = 1
        const val POOLS_MAX = 5
        const val STUFFY_LIMIT = 45
    }

    private var temp: Int? = null
    private var pools: Int? = null
    private var everClamped = false
    private var everStuffy = false
    private var failedReason: String? = null
    private val recorder = ReadingthermaeStatsRecorder()

    /** 投递一个浴场事件，返回迁移回执。 */
    fun accept(event: ThermaeEvent): ThermaeResult {
        recorder.recordEvent()
        return when (event) {
            is ThermaeEvent.SetTemp -> onSetTemp(event.c)
            is ThermaeEvent.SetPools -> onSetPools(event.n)
            is ThermaeEvent.Reset -> onReset()
        }
    }

    /** 当前累计统计只读快照。 */
    fun stats(): ReadingthermaeStats = recorder.snapshot()

    /** 当前浴场只读快照。 */
    fun state(): ThermaeState = buildState()

    /** 当前宿主显式状态。 */
    fun stage(): ThermaeStage = refreshStage()

    private fun onSetTemp(raw: Int): ThermaeResult {
        val clampedValue = raw.coerceIn(TEMP_MIN, TEMP_MAX)
        val wasClamped = raw < TEMP_MIN || raw > TEMP_MAX
        val repeat = temp != null && pools != null && temp == clampedValue
        if (wasClamped) {
            recorder.recordClamped()
            everClamped = true
        }
        if (repeat) {
            recorder.recordIdempotent()
        }
        temp = clampedValue
        val stuffy = clampedValue > STUFFY_LIMIT
        if (stuffy) {
            recorder.recordStuffy()
            everStuffy = true
        }
        return publish(mark(repeat, stuffy, wasClamped), null)
    }

    private fun onSetPools(raw: Int): ThermaeResult {
        val clampedValue = raw.coerceIn(POOLS_MIN, POOLS_MAX)
        val wasClamped = raw < POOLS_MIN || raw > POOLS_MAX
        val repeat = pools != null && temp != null && pools == clampedValue
        if (wasClamped) {
            recorder.recordClamped()
            everClamped = true
        }
        if (repeat) {
            recorder.recordIdempotent()
        }
        pools = clampedValue
        val stuffy = effectiveTemp() > STUFFY_LIMIT
        if (stuffy) {
            recorder.recordStuffy()
            everStuffy = true
        }
        return publish(mark(repeat, stuffy, wasClamped), null)
    }

    private fun onReset(): ThermaeResult {
        temp = null
        pools = null
        everClamped = false
        everStuffy = false
        failedReason = null
        return publish(ThermaeMark.OK, null)
    }

    private fun effectiveTemp(): Int = temp ?: TEMP_MIN

    private fun buildState(): ThermaeState {
        val t = effectiveTemp()
        val p = pools ?: POOLS_MIN
        return ThermaeState(ThermaeSpec(t, p), comfort(t, p), t > STUFFY_LIMIT)
    }

    private fun comfort(t: Int, p: Int): Float {
        val raw = (60f - t.toFloat()) / 50f * 0.55f + p / 5f * 0.45f
        return minOf(1f, raw).coerceIn(0f, 1f)
    }

    private fun refreshStage(): ThermaeStage = when {
        failedReason != null -> ThermaeStage.Failed
        temp == null -> ThermaeStage.Empty
        everClamped || everStuffy -> ThermaeStage.Degraded
        else -> ThermaeStage.Ready
    }

    private fun mark(idempotent: Boolean, stuffy: Boolean, clamped: Boolean): ThermaeMark = when {
        idempotent -> ThermaeMark.IDEMPOTENT
        stuffy -> ThermaeMark.STUFFY
        clamped -> ThermaeMark.CLAMPED
        else -> ThermaeMark.OK
    }

    private fun publish(mark: ThermaeMark, reason: String?): ThermaeResult =
        ThermaeResult(buildState(), mark, reason)
}
