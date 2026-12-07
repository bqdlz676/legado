package io.legado.app.core.host.readingchartarium

/**
 * 状态机回执：下一态 + 标记 + 可读原因；FAILED 预留时状态保持上一有效快照。
 *
 * @param state 迁移后的书厅快照
 * @param mark 判定标记；FAILED 预留路径发出时 [reason] 非空
 * @param reason 拦截原因；正常通过为 null
 */
data class ChartariumResult(
    val state: ChartariumState,
    val mark: ChartariumMark,
    val reason: String?,
)

/**
 * 典籍厅状态机（纯 JVM，无渲染、无系统时钟、无平台类型）。
 *
 * 迁移口径：
 * - shelfRows 钳到 [1, 80]，readingSlots 钳到 [0, 30]，越界计 clamped；
 * - efficiency = min(1, rows/80*0.45 + slots/30*0.55)，再钳到 [0,1]；
 * - readingSlots < shelfRows/4 判堆压，计 piled；同 rows+slots 重复提交计 idempotent；
 * - 输入全为 Int，无 NaN/Inf 路径；Reset 回到未设架列初始态，累计统计不清零。
 */
class ReadingchartariumHost {

    private companion object {
        const val ROWS_MIN = 1
        const val ROWS_MAX = 80
        const val SLOTS_MIN = 0
        const val SLOTS_MAX = 30
    }

    private var rows: Int? = null
    private var slots: Int? = null
    private var everClamped = false
    private var everPiled = false
    private var failedReason: String? = null
    private val recorder = ReadingchartariumStatsRecorder()

    /** 投递一个书厅事件，返回迁移回执。 */
    fun accept(event: ChartariumEvent): ChartariumResult {
        recorder.recordEvent()
        return when (event) {
            is ChartariumEvent.SetRows -> onSetRows(event.n)
            is ChartariumEvent.SetSlots -> onSetSlots(event.k)
            is ChartariumEvent.Reset -> onReset()
        }
    }

    /** 当前累计统计只读快照。 */
    fun stats(): ReadingchartariumStats = recorder.snapshot()

    /** 当前书厅只读快照。 */
    fun state(): ChartariumState = buildState()

    /** 当前宿主显式状态。 */
    fun stage(): ChartariumStage = refreshStage()

    private fun onSetRows(raw: Int): ChartariumResult {
        val clampedValue = raw.coerceIn(ROWS_MIN, ROWS_MAX)
        val wasClamped = raw < ROWS_MIN || raw > ROWS_MAX
        val repeat = rows != null && slots != null && rows == clampedValue
        if (wasClamped) {
            recorder.recordClamped()
            everClamped = true
        }
        if (repeat) {
            recorder.recordIdempotent()
        }
        rows = clampedValue
        val piled = effectiveSlots() < clampedValue / 4
        if (piled) {
            recorder.recordPiled()
            everPiled = true
        }
        return publish(mark(repeat, piled, wasClamped), null)
    }

    private fun onSetSlots(raw: Int): ChartariumResult {
        val clampedValue = raw.coerceIn(SLOTS_MIN, SLOTS_MAX)
        val wasClamped = raw < SLOTS_MIN || raw > SLOTS_MAX
        val repeat = slots != null && rows != null && slots == clampedValue
        if (wasClamped) {
            recorder.recordClamped()
            everClamped = true
        }
        if (repeat) {
            recorder.recordIdempotent()
        }
        slots = clampedValue
        val piled = clampedValue < effectiveRows() / 4
        if (piled) {
            recorder.recordPiled()
            everPiled = true
        }
        return publish(mark(repeat, piled, wasClamped), null)
    }

    private fun onReset(): ChartariumResult {
        rows = null
        slots = null
        everClamped = false
        everPiled = false
        failedReason = null
        return publish(ChartariumMark.OK, null)
    }

    private fun effectiveRows(): Int = rows ?: ROWS_MIN

    private fun effectiveSlots(): Int = slots ?: SLOTS_MIN

    private fun buildState(): ChartariumState {
        val r = effectiveRows()
        val s = effectiveSlots()
        return ChartariumState(ChartariumSpec(r, s), efficiency(r, s), s < r / 4)
    }

    private fun efficiency(r: Int, s: Int): Float {
        val raw = r / 80f * 0.45f + s / 30f * 0.55f
        return minOf(1f, raw).coerceIn(0f, 1f)
    }

    private fun refreshStage(): ChartariumStage = when {
        failedReason != null -> ChartariumStage.Failed
        rows == null -> ChartariumStage.Empty
        everClamped || everPiled -> ChartariumStage.Degraded
        else -> ChartariumStage.Ready
    }

    private fun mark(idempotent: Boolean, piled: Boolean, clamped: Boolean): ChartariumMark = when {
        idempotent -> ChartariumMark.IDEMPOTENT
        piled -> ChartariumMark.PILED
        clamped -> ChartariumMark.CLAMPED
        else -> ChartariumMark.OK
    }

    private fun publish(mark: ChartariumMark, reason: String?): ChartariumResult =
        ChartariumResult(buildState(), mark, reason)
}
