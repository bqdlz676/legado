package io.legado.app.core.host.speckarea

/**
 * 斑纹压印·面积度量宿主（纯 JVM，可单测；全程整数，除法前先判零）。
 *
 * 判定口径：
 * - 先判时刻、斑径、斑数、画布合法性，非法落 Failed，不抛异常；
 * - 单斑面积 = 22·r² 整除 7（π 取整 22/7），r 为斑径；
 * - 总面积 = 单斑面积 × 斑数，乘积走 Long 防溢出；
 * - 覆盖率 = 总面积·1000 整除 画布面积，千分比；画布面积已先判正；
 * - 覆盖率逾千分之九百判过密降级；斑径为零落零面积空态。
 */
class SpeckareaHost {

    /** 斑径上限（像素半径）。 */
    private val maxRadius: Int = 64

    /** 单次度量斑数上限。 */
    private val maxCount: Int = 512

    /** 画布单边尺寸上限。 */
    private val maxDim: Int = 1024

    /** 过密覆盖率上限：千分比，超过即降级。 */
    private val denseLimit: Int = 900

    /** 初始占位面孔：未度量。 */
    var state: SpeckareaFace = emptyFace()
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: SpeckareaStage = SpeckareaStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: SpeckareaMark = SpeckareaMark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串）。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: SpeckareaStats = SpeckareaStats.Empty
        private set

    /** 是否完成过至少一次合法度量。 */
    private var measuredOnce: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: SpeckareaEvent): SpeckareaFace {
        return when (event) {
            is SpeckareaEvent.Measure -> onMeasure(event.radius, event.count, event.width, event.height, event.nowMs)
            SpeckareaEvent.Reset -> onReset()
        }
    }

    /** 一次度量，装配对应面孔；度量动作本身计入事件总数（直调与 dispatch 同口径）。 */
    fun measure(radius: Int, count: Int, width: Int, height: Int, nowMs: Long): SpeckareaFace {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        if (nowMs < 0L) {
            return markInvalid("negative-time", "measure time is negative")
        }
        if (radius < 0 || radius > maxRadius) {
            return markInvalid("radius-illegal", "radius must be 0..64")
        }
        if (count <= 0 || count > maxCount) {
            return markInvalid("count-out-of-range", "count must be 1..512")
        }
        if (width <= 0 || width > maxDim || height <= 0 || height > maxDim) {
            return markInvalid("dim-out-of-range", "width and height must be 1..1024")
        }
        measuredOnce = true

        if (radius == 0) {
            val blank = SpeckareaFace(
                radius = 0,
                count = count,
                width = width,
                height = height,
                singleArea = 0,
                totalArea = 0L,
                coveragePerMille = 0,
                copyKey = "speckarea.blank",
                prompt = "斑径为零，印痕面积为零",
            )
            state = blank
            stats = stats.copy(emptyRadiusCount = stats.emptyRadiusCount + 1)
            lastMark = SpeckareaMark.EMPTY
            lastHint = "zero-area"
            stage = SpeckareaStage.Empty
            reason = ""
            return state
        }

        val singleArea = diskArea(radius)
        val totalArea = singleArea.toLong() * count.toLong()
        val canvas = width.toLong() * height.toLong()
        val coverage = if (canvas == 0L) 0 else ((totalArea * 1000L) / canvas).toInt()

        val dense = coverage > denseLimit
        val face = SpeckareaFace(
            radius = radius,
            count = count,
            width = width,
            height = height,
            singleArea = singleArea,
            totalArea = totalArea,
            coveragePerMille = coverage,
            copyKey = if (dense) "speckarea.dense" else "speckarea.steady",
            prompt = "斑径 $radius，$count 斑，覆盖 $coverage‰",
        )
        state = face

        if (dense) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = SpeckareaMark.DEGRADED
            lastHint = "dense"
        } else {
            stats = stats.copy(finishedCount = stats.finishedCount + 1)
            lastMark = SpeckareaMark.READY
            lastHint = ""
        }
        refreshStage()
        return state
    }

    /** 单斑整数面积：22·r² 整除 7；r 已判非负。 */
    fun diskArea(radius: Int): Int =
        ((22L * radius.toLong() * radius.toLong()) / 7L).toInt()

    private fun onMeasure(radius: Int, count: Int, width: Int, height: Int, nowMs: Long): SpeckareaFace =
        measure(radius, count, width, height, nowMs)

    private fun markInvalid(hint: String, cause: String): SpeckareaFace {
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        lastMark = SpeckareaMark.INVALID
        lastHint = hint
        stage = SpeckareaStage.Failed
        reason = cause
        return state
    }

    private fun onReset(): SpeckareaFace {
        state = emptyFace()
        measuredOnce = false
        stage = SpeckareaStage.Empty
        reason = ""
        lastMark = SpeckareaMark.PLAIN
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == SpeckareaStage.Failed) return
        stage = when {
            stats.clampedCount > 0 -> SpeckareaStage.Degraded
            !measuredOnce -> SpeckareaStage.Empty
            else -> SpeckareaStage.Ready
        }
    }

    private fun emptyFace(): SpeckareaFace = SpeckareaFace(
        radius = 0,
        count = 0,
        width = 0,
        height = 0,
        singleArea = 0,
        totalArea = 0L,
        coveragePerMille = 0,
        copyKey = "",
        prompt = "",
    )
}
