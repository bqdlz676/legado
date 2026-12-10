package io.legado.app.core.host.spineflat

/** 屏宽合法下界；窄于此值不进平铺排布。 */
private const val MIN_SCREEN = 48

/** 间隙合法上界；间隙过宽溢出即钳到该值。 */
private const val MAX_GAP = 32

/** 单本书脊宽合法下界；列数过多压不到该宽时回数列数。 */
private const val MIN_SPINE = 8

/**
 * 排布回执：下一态 + 标记 + 可读原因；被拒时状态保持原样。
 *
 * @param state 迁移后的平铺快照
 * @param mark 判定标记；INVALID / REJECTED 时 [reason] 非空
 * @param reason 拦截或钳制原因；正常通过为空串
 */
data class SpineflatResult(
    val state: SpineflatState,
    val mark: SpineflatMark,
    val reason: String,
)

/**
 * 平铺书脊排布宿主（纯 JVM，无渲染、无系统时钟、无 IO）。
 *
 * 排布口径：
 * - 本数 <=0 落空态；列数 <=0 或屏宽不足落失败态，均不改既有快照。
 * - 间隙越界钳到 [0, MAX_GAP] 并计 clamped；列数压得过窄回数列数到屏宽可容。
 * - 行号 = 序号 / 列数，列号 = 序号 % 列数；x = 列号 × (书脊宽 + 间隙)。
 * - 朝向按列号奇偶交替：偶数列书脊朝右，奇数列朝左。
 */
class SpineflatHost {

    private var bookCount: Int = 0
    private var columns: Int = 0
    private var screenWidth: Int = 0
    private var slots: List<SpineflatSlot> = emptyList()
    private var reason: String = ""
    private var hasInvalid: Boolean = false
    private var clamped: Boolean = false
    private val recorder = SpineflatStatsRecorder()

    /** 投递一个排布事件，返回迁移回执。 */
    fun accept(event: SpineflatEvent): SpineflatResult {
        recorder.recordEvent()
        return when (event) {
            is SpineflatEvent.Arrange -> onArrange(event.bookCount, event.columns, event.screenWidth, event.gap)
            is SpineflatEvent.Reset -> onReset()
        }
    }

    /** 当前累计统计只读快照。 */
    fun stats(): SpineflatStats = recorder.snapshot()

    /** 当前排布只读快照。 */
    fun state(): SpineflatState = SpineflatState(
        bookCount,
        columns,
        screenWidth,
        rows(),
        slots,
        reason,
    )

    /** 当前宿主显式状态。 */
    fun stage(): SpineflatStage = refreshStage()

    private fun rows(): Int = if (bookCount == 0 || columns == 0) 0 else (bookCount + columns - 1) / columns

    private fun onArrange(rawCount: Int, rawColumns: Int, rawWidth: Int, rawGap: Int): SpineflatResult {
        if (rawCount <= 0) {
            recorder.recordRejected()
            reason = "书脊数量为零，空态待藏书"
            return SpineflatResult(state(), SpineflatMark.REJECTED, reason)
        }
        if (rawColumns <= 0 || rawWidth < MIN_SCREEN) {
            recorder.recordInvalid()
            hasInvalid = true
            reason = "列数非正或屏宽不足，平铺排布未受理"
            return SpineflatResult(state(), SpineflatMark.INVALID, reason)
        }
        var gap = rawGap
        var gapClamped = false
        if (gap < 0) {
            gap = 0
            gapClamped = true
        }
        if (gap > MAX_GAP) {
            gap = MAX_GAP
            gapClamped = true
        }
        var cols = rawColumns
        var spineWidth = rawWidth / cols
        var widthClamped = false
        if (spineWidth < MIN_SPINE) {
            cols = (rawWidth / MIN_SPINE).coerceAtLeast(1)
            spineWidth = rawWidth / cols
            widthClamped = true
        }
        if (gapClamped || widthClamped) {
            recorder.recordClamped()
            clamped = true
        }
        bookCount = rawCount
        columns = cols
        screenWidth = rawWidth
        slots = buildSlots(rawCount, cols, spineWidth, gap)
        reason = if (gapClamped || widthClamped) "间隙或列数经钳制后排布" else ""
        recorder.recordArranged(slots.size)
        val mark = if (gapClamped || widthClamped) SpineflatMark.CLAMPED else SpineflatMark.OK
        return SpineflatResult(state(), mark, reason)
    }

    private fun buildSlots(count: Int, cols: Int, spineWidth: Int, gap: Int): List<SpineflatSlot> {
        val out = ArrayList<SpineflatSlot>(count)
        val step = spineWidth + gap
        for (index in 0 until count) {
            val row = index / cols
            val col = index % cols
            val x = col * step
            out.add(SpineflatSlot(index, row, col, x, spineWidth, col % 2 == 0))
        }
        return out
    }

    private fun onReset(): SpineflatResult {
        bookCount = 0
        columns = 0
        screenWidth = 0
        slots = emptyList()
        reason = ""
        hasInvalid = false
        clamped = false
        return SpineflatResult(state(), SpineflatMark.OK, "")
    }

    private fun refreshStage(): SpineflatStage = when {
        hasInvalid -> SpineflatStage.Failed
        bookCount == 0 -> SpineflatStage.Empty
        clamped -> SpineflatStage.Degraded
        else -> SpineflatStage.Ready
    }
}
