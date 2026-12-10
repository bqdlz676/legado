package io.legado.app.core.host.spinecurve

/** 角度钳制上界（度）；超过 ±90 度一律回钳。 */
private const val MAX_ANGLE = 90

/** 角度每偏 1 度的缩放衰减千分比。 */
private const val SCALE_DECAY_PER_DEG = 5

/** 正弦整数近似表：0..90 度、步长 10 度，值为 sin × 1000 四舍五入。 */
private val SIN_PERMILLE = intArrayOf(0, 174, 342, 500, 643, 766, 866, 940, 985, 1000)

/**
 * 排布回执：下一态 + 标记 + 可读原因；被拒时状态保持原样。
 *
 * @param state 迁移后的弧架快照
 * @param mark 判定标记；INVALID / REJECTED 时 [reason] 非空
 * @param reason 拦截或钳制原因；正常通过为空串
 */
data class SpinecurveResult(
    val state: SpinecurveState,
    val mark: SpinecurveMark,
    val reason: String,
)

/**
 * 弧形书架排布宿主（纯 JVM，无渲染、无系统时钟、无 IO）。
 *
 * 排布口径：
 * - 本数 <=0 落空态；半径 <=0 落失败态，均不改既有快照。
 * - 起始角钳到 [-90, 90]，展角负值钳到 0；任一钳制计 clamped。
 * - 逐本角度 = 起始角 + 序号 × 步长，再钳 ±90；缩放 = 1000 - |角度|×5，钳 0..1000。
 * - dx / dy 由整数三角近似表换算：半径 × 余弦 / 正弦千分比，整数像素落位。
 */
class SpinecurveHost {

    private var bookCount: Int = 0
    private var radius: Int = 0
    private var startDeg: Int = 0
    private var slots: List<SpinecurveSlot> = emptyList()
    private var reason: String = ""
    private var hasInvalid: Boolean = false
    private var clamped: Boolean = false
    private val recorder = SpinecurveStatsRecorder()

    /** 投递一个排布事件，返回迁移回执。 */
    fun accept(event: SpinecurveEvent): SpinecurveResult {
        recorder.recordEvent()
        return when (event) {
            is SpinecurveEvent.Layout -> onLayout(event.bookCount, event.radius, event.startDeg, event.spreadDeg)
            is SpinecurveEvent.Reset -> onReset()
        }
    }

    /** 当前累计统计只读快照。 */
    fun stats(): SpinecurveStats = recorder.snapshot()

    /** 当前排布只读快照。 */
    fun state(): SpinecurveState = SpinecurveState(
        bookCount,
        radius,
        startDeg,
        slots,
        reason,
    )

    /** 当前宿主显式状态。 */
    fun stage(): SpinecurveStage = refreshStage()

    private fun onLayout(rawCount: Int, rawRadius: Int, rawStart: Int, rawSpread: Int): SpinecurveResult {
        if (rawCount <= 0) {
            recorder.recordRejected()
            reason = "弧架本数为零，空态待藏书"
            return SpinecurveResult(state(), SpinecurveMark.REJECTED, reason)
        }
        if (rawRadius <= 0) {
            recorder.recordInvalid()
            hasInvalid = true
            reason = "弧半径非正，弧形排布未受理"
            return SpinecurveResult(state(), SpinecurveMark.INVALID, reason)
        }
        var start = rawStart.coerceIn(-MAX_ANGLE, MAX_ANGLE)
        var spread = rawSpread
        var anyClamped = start != rawStart
        if (spread < 0) {
            spread = 0
            anyClamped = true
        }
        if (anyClamped) {
            recorder.recordClamped()
            clamped = true
        }
        bookCount = rawCount
        radius = rawRadius
        startDeg = start
        slots = buildSlots(rawCount, rawRadius, start, spread)
        reason = if (anyClamped) "起始角或展角经钳制后排布" else ""
        recorder.recordLaid(slots.size)
        val mark = if (anyClamped) SpinecurveMark.CLAMPED else SpinecurveMark.OK
        return SpinecurveResult(state(), mark, reason)
    }

    private fun buildSlots(count: Int, rad: Int, start: Int, spread: Int): List<SpinecurveSlot> {
        val out = ArrayList<SpinecurveSlot>(count)
        val step = spread / count
        for (index in 0 until count) {
            val rawAngle = start + index * step
            val angle = rawAngle.coerceIn(-MAX_ANGLE, MAX_ANGLE)
            val attenuation = kotlin.math.abs(angle) * SCALE_DECAY_PER_DEG
            val scale = (1000 - attenuation).coerceIn(0, 1000)
            val dx = rad * cosPermille(angle) / 1000
            val dy = rad * sinPermille(angle) / 1000
            out.add(SpinecurveSlot(index, angle, scale, dx, dy))
        }
        return out
    }

    private fun sinPermille(deg: Int): Int {
        val d = deg.coerceIn(-MAX_ANGLE, MAX_ANGLE)
        val sign = d < 0
        val abs = kotlin.math.abs(d)
        if (abs >= MAX_ANGLE) {
            return if (sign) -1000 else 1000
        }
        val i = abs / 10
        val f = abs % 10
        val low = SIN_PERMILLE[i]
        val high = SIN_PERMILLE[i + 1]
        val v = low * (10 - f) / 10 + high * f / 10
        return if (sign) -v else v
    }

    private fun cosPermille(deg: Int): Int = sinPermille(MAX_ANGLE - deg)

    private fun onReset(): SpinecurveResult {
        bookCount = 0
        radius = 0
        startDeg = 0
        slots = emptyList()
        reason = ""
        hasInvalid = false
        clamped = false
        return SpinecurveResult(state(), SpinecurveMark.OK, "")
    }

    private fun refreshStage(): SpinecurveStage = when {
        hasInvalid -> SpinecurveStage.Failed
        bookCount == 0 -> SpinecurveStage.Empty
        clamped -> SpinecurveStage.Degraded
        else -> SpinecurveStage.Ready
    }
}
