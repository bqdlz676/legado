package io.legado.app.core.host.grainpress

/**
 * 压深装配迁移器（纯 JVM，可单测；全程整数，除法前先判零）。
 *
 * 判定口径：
 * - 先判时刻、纸厚、压力合法性，非法落 Failed，不抛异常；
 * - 凹深 = 压力 × 纸厚 整除 1000（长整型中间值防溢出）；
 * - 透背判定用交叉相乘：凹深 × 3 > 纸厚 × 2，避免分数比较；
 * - 逼近透背：凹深达纸厚一半且尚未透背；浅压：凹深不足纸厚三分之一；
 * - 浅压且未到满压时，建议回到基准压力 500，加压量 = 建议压力 − 当前压力。
 */
class GrainpressHost {

    /** 基准建议压力：浅压时回到该档位。 */
    private val baselinePressure: Int = 500

    /** 满压上限。 */
    private val maxPressure: Int = 1000

    /** 初始占位面孔：未施压。 */
    var state: GrainpressFace = emptyFace()
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: GrainpressStage = GrainpressStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: GrainpressMark = GrainpressMark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串）。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: GrainpressStats = GrainpressStats.Empty
        private set

    /** 是否完成过至少一次非零施压。 */
    private var pressedOnce: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发；压深口径只在本宿主管，壳层不直改面孔。 */
    fun dispatch(event: GrainpressEvent): GrainpressFace {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is GrainpressEvent.Press -> onPress(event.pressure, event.thickness, event.nowMs)
            GrainpressEvent.Reset -> onReset()
        }
    }

    /** 一次压纹判定，装配对应面孔；校验与压相分区只此一处落笔，保证文案键与建议压力口径一致。 */
    fun press(pressure: Int, thickness: Int, nowMs: Long): GrainpressFace {
        if (nowMs < 0L) {
            return markInvalid("negative-time", "press time is negative")
        }
        if (thickness <= 0) {
            return markInvalid("non-positive-thickness", "thickness must be positive")
        }
        if (pressure < 0 || pressure > maxPressure) {
            return markInvalid("pressure-out-of-range", "pressure must be 0..1000")
        }

        if (pressure == 0) {
            state = GrainpressFace(
                pressure = 0,
                thickness = thickness,
                indentDepth = 0,
                pierced = false,
                dangerBand = false,
                recommendedPressure = baselinePressure,
                boost = baselinePressure,
                copyKey = "grainpress.pressure_zero",
                prompt = "压力为零，纸面未受压",
            )
            stats = stats.copy(placeholderCount = stats.placeholderCount + 1)
            lastMark = GrainpressMark.EMPTY
            lastHint = "pressure-zero"
            stage = GrainpressStage.Empty
            reason = ""
            return state
        }
        pressedOnce = true

        val depth = ((pressure.toLong() * thickness) / maxPressure.toLong()).toInt()
        val pierced = depth.toLong() * 3L > thickness.toLong() * 2L
        val dangerBand = !pierced && depth.toLong() * 2L >= thickness.toLong()
        val shallow = depth.toLong() * 3L < thickness.toLong()
        val recommended = if (shallow && pressure < maxPressure) baselinePressure else pressure
        val boost = if (recommended > pressure) recommended - pressure else 0

        val face = GrainpressFace(
            pressure = pressure,
            thickness = thickness,
            indentDepth = depth,
            pierced = pierced,
            dangerBand = dangerBand,
            recommendedPressure = recommended,
            boost = boost,
            copyKey = when {
                pierced -> "grainpress.pierced"
                dangerBand -> "grainpress.danger"
                else -> "grainpress.embossed"
            },
            prompt = "压力 $pressure，凹深 $depth",
        )
        state = face

        when {
            pierced || dangerBand -> {
                stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = GrainpressMark.DEGRADED
                lastHint = if (pierced) "pierced" else "danger-band"
            }
            else -> {
                stats = stats.copy(finishedCount = stats.finishedCount + 1)
                lastMark = GrainpressMark.READY
                lastHint = ""
            }
        }
        refreshStage()
        return state
    }

    private fun onPress(pressure: Int, thickness: Int, nowMs: Long): GrainpressFace =
        press(pressure, thickness, nowMs)

    private fun markInvalid(hint: String, cause: String): GrainpressFace {
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        lastMark = GrainpressMark.INVALID
        lastHint = hint
        stage = GrainpressStage.Failed
        reason = cause
        return state
    }

    private fun onReset(): GrainpressFace {
        state = emptyFace()
        pressedOnce = false
        stage = GrainpressStage.Empty
        reason = ""
        lastMark = GrainpressMark.PLAIN
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 与 Empty 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == GrainpressStage.Failed) return
        stage = when {
            stats.clampedCount > 0 -> GrainpressStage.Degraded
            !pressedOnce -> GrainpressStage.Empty
            else -> GrainpressStage.Ready
        }
    }

    private fun emptyFace(): GrainpressFace = GrainpressFace(
        pressure = 0,
        thickness = 0,
        indentDepth = 0,
        pierced = false,
        dangerBand = false,
        recommendedPressure = 0,
        boost = 0,
        copyKey = "",
        prompt = "",
    )
}
