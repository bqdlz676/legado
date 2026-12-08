package io.legado.app.core.host.fleckdens

/**
 * 金屑密度迁移器（纯 JVM，可单测；全程整数，除法前先判零，乘法走 Long）。
 *
 * 判定口径：
 * - 先判时刻、面积、直径合法性，非法落 Failed，不抛异常；
 * - 单片占位 = 直径 × 直径（Long 防溢出），每平方厘片数 = 10000 / 占位；
 * - 总片数 = 每平方厘片数 × 面积，乘积走 Long 后回折 Int；
 * - 过密阈值 = 面积 / 直径 / 4，总片数严格大于阈值即判过密。
 */
class FleckdensHost {

    /** 单片占位平方厘的基准刻度（每平方厘米基准格数）。 */
    private val baseGrid: Long = 10000L

    /** 初始占位面孔：未量取。 */
    var state: FleckdensFace = emptyFace()
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: FleckdensStage = FleckdensStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FleckdensMark = FleckdensMark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串）。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: FleckdensStats = FleckdensStats.Empty
        private set

    /** 是否完成过至少一次合法量取。 */
    private var measuredOnce: Boolean = false

    /** 事件入口：每条事件先累计 eventTotal，再按密度量取或 Reset 分发；
     *  计数与收口在同一处，避免漏计事件或把复位误当成一次量取结论。 */
    fun dispatch(event: FleckdensEvent): FleckdensFace {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is FleckdensEvent.Density -> density(event.area, event.diameter, event.nowMs)
            FleckdensEvent.Reset -> onReset()
        }
    }

    /** 一次量取，装配对应面孔。 */
    fun density(area: Int, diameter: Int, nowMs: Long): FleckdensFace {
        if (nowMs < 0L) {
            return markInvalid("negative-time", "density time is negative")
        }
        if (area < 0) {
            return markInvalid("area-negative", "area must not be negative")
        }
        if (diameter < 0) {
            return markInvalid("diameter-negative", "diameter must not be negative")
        }
        if (area == 0 || diameter == 0) {
            measuredOnce = false
            stats = stats.copy(placeholderCount = stats.placeholderCount + 1)
            val face = FleckdensFace(
                area = area,
                diameter = diameter,
                flakesPerSqCm = 0,
                totalFlakes = 0,
                overDense = false,
                copyKey = "fleckdens.empty",
                prompt = "面积 $area，直径 $diameter，无可排布金屑",
            )
            state = face
            stage = FleckdensStage.Empty
            reason = ""
            lastMark = FleckdensMark.EMPTY
            lastHint = if (area == 0) "area-zero" else "diameter-zero"
            return state
        }
        measuredOnce = true

        val footprint = diameter.toLong() * diameter.toLong()
        val perSqCm = if (footprint > 0L) (baseGrid / footprint).toInt() else 0
        val totalRaw = perSqCm.toLong() * area.toLong()
        val totalFlakes = if (totalRaw > Int.MAX_VALUE.toLong()) Int.MAX_VALUE else totalRaw.toInt()
        val threshold = (area / diameter) / 4
        val overDense = totalFlakes > threshold

        val face = FleckdensFace(
            area = area,
            diameter = diameter,
            flakesPerSqCm = perSqCm,
            totalFlakes = totalFlakes,
            overDense = overDense,
            copyKey = if (overDense) "fleckdens.overdense" else "fleckdens.sparse",
            prompt = "面积 $area 平方厘，直径 $diameter，每厘 $perSqCm 片，共 $totalFlakes 片",
        )
        state = face

        if (overDense) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = FleckdensMark.DEGRADED
            lastHint = "overdense"
        } else {
            stats = stats.copy(finishedCount = stats.finishedCount + 1)
            lastMark = FleckdensMark.READY
            lastHint = ""
        }
        refreshStage()
        return state
    }

    /** 过密阈值快照：面积 / 直径 / 4，供单测对照口径。 */
    fun densityThreshold(area: Int, diameter: Int): Int {
        if (diameter <= 0 || area <= 0) return 0
        return (area / diameter) / 4
    }

    private fun markInvalid(hint: String, cause: String): FleckdensFace {
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        lastMark = FleckdensMark.INVALID
        lastHint = hint
        stage = FleckdensStage.Failed
        reason = cause
        return state
    }

    private fun onReset(): FleckdensFace {
        state = emptyFace()
        measuredOnce = false
        stage = FleckdensStage.Empty
        reason = ""
        lastMark = FleckdensMark.PLAIN
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == FleckdensStage.Failed) return
        stage = when {
            stats.clampedCount > 0 -> FleckdensStage.Degraded
            !measuredOnce -> FleckdensStage.Empty
            else -> FleckdensStage.Ready
        }
    }

    private fun emptyFace(): FleckdensFace = FleckdensFace(
        area = 0,
        diameter = 0,
        flakesPerSqCm = 0,
        totalFlakes = 0,
        overDense = false,
        copyKey = "",
        prompt = "",
    )
}
