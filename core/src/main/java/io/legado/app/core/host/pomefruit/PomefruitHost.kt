package io.legado.app.core.host.pomefruit

/**
 * 石榴纹籽格排布状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：果径、籽数 ≥0 合法，负值落 Failed；任一为零落 Empty；
 * 行列边长取籽数整数平方根（递减逼近，向下取整），余数 = 籽数 - 边长平方；
 * 每格径 = 果径 / 边长（除法前先判边长为零）；过密判定：每格径 < 2。
 * 乘法走 Long 中间量防整型溢出；nowMs 仅入参透传，不读系统时钟。
 */
class PomefruitHost {

    /** 当前排布结论（不可变，外部只读）。 */
    var state: FruitResolution = FruitResolution(
        reason = FruitReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        fruitDiameter = 0,
        seedCount = 0,
        rows = 0,
        cols = 0,
        leftover = 0,
        cellDiameter = 0,
        dense = false,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: FruitStage = FruitStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FruitMark = FruitMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: PomefruitStats = PomefruitStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: FruitEvent): FruitResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is FruitEvent.Inspect -> onInspect(event)
            FruitEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: FruitEvent.Inspect): FruitResolution {
        if (e.fruitDiameter < 0 || e.seedCount < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = FruitMark.INVALID
            lastHint = "pomefruit-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = FruitStage.Failed
            return state
        }
        if (e.fruitDiameter == 0 || e.seedCount == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = FruitMark.EMPTY_ZERO
            lastHint = "pomefruit-empty-zero"
            reasonCode = 0
            state = FruitResolution(
                reason = FruitReason.EMPTY_ZERO,
                messageKey = "pomefruit-empty-zero",
                adviceKey = "pomefruit-advice-set-fruit",
                resolved = false,
                fruitDiameter = e.fruitDiameter,
                seedCount = e.seedCount,
                rows = 0,
                cols = 0,
                leftover = 0,
                cellDiameter = 0,
                dense = false,
            )
            configured = true
            stage = FruitStage.Empty
            return state
        }
        val side = integerSqrt(e.seedCount)
        val leftover = e.seedCount - side * side
        val cellDiameter = if (side > 0) e.fruitDiameter / side else 0
        val dense = cellDiameter < DENSE_CEILING
        if (dense) {
            stats = stats.copy(denseCount = stats.denseCount + 1)
            lastMark = FruitMark.DENSE
            lastHint = "pomefruit-dense"
            reasonCode = 0
            state = FruitResolution(
                reason = FruitReason.DENSE,
                messageKey = "pomefruit-dense",
                adviceKey = "pomefruit-advice-lower-seeds",
                resolved = false,
                fruitDiameter = e.fruitDiameter,
                seedCount = e.seedCount,
                rows = side,
                cols = side,
                leftover = leftover,
                cellDiameter = cellDiameter,
                dense = true,
            )
            configured = true
            stage = FruitStage.Degraded
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = FruitMark.READY
        lastHint = ""
        reasonCode = 0
        state = FruitResolution(
            reason = FruitReason.READY,
            messageKey = "pomefruit-ready",
            adviceKey = "pomefruit-advice-none",
            resolved = true,
            fruitDiameter = e.fruitDiameter,
            seedCount = e.seedCount,
            rows = side,
            cols = side,
            leftover = leftover,
            cellDiameter = cellDiameter,
            dense = false,
        )
        configured = true
        stage = FruitStage.Ready
        return state
    }

    private fun onReset(): FruitResolution {
        state = FruitResolution(
            reason = FruitReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            fruitDiameter = 0,
            seedCount = 0,
            rows = 0,
            cols = 0,
            leftover = 0,
            cellDiameter = 0,
            dense = false,
        )
        configured = false
        stage = FruitStage.Empty
        reasonCode = 0
        lastMark = FruitMark.READY
        lastHint = ""
        return state
    }

    /** 整数平方根：从 n 起递减逼近，r*r > n 即退一格；中间量走 Long。 */
    private fun integerSqrt(n: Int): Int {
        if (n <= 0) return 0
        var r = n
        while (r.toLong() * r.toLong() > n.toLong()) {
            r--
        }
        return r
    }

    companion object {
        const val CODE_INVALID_INPUT = 1
        const val DENSE_CEILING = 2
    }
}
