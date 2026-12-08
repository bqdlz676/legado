package io.legado.app.core.host.grainseed

/**
 * 扰动布点迁移器（纯 JVM，可单测；全程整数，除法前先判零）。
 *
 * 判定口径：
 * - 先判时刻与列行合法性，非法落 Failed，不抛异常；
 * - 每格扰动由种子、列、行经整数混叠哈希推导，取值 −50..50，同种子同网格可复现；
 * - 平方均值 = 各格扰动平方之和 整除 格数；空格数 = 扰动为零的格子；
 * - 平方均值超出散度上限，或空格逾四分之一，判定需要重排。
 */
class GrainseedHost {

    /** 网格单边最大格数。 */
    private val maxDim: Int = 64

    /** 平方均值散度上限：超过即判定扰动过散。 */
    private val spreadLimit: Int = 128

    /** 当前网格扁平化存储；未布点时为空数组。 */
    private var grid: IntArray = IntArray(0)

    private var gridCols: Int = 0
    private var gridRows: Int = 0

    /** 初始占位面孔：未布点。 */
    var state: GrainseedFace = emptyFace()
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: GrainseedStage = GrainseedStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: GrainseedMark = GrainseedMark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串）。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: GrainseedStats = GrainseedStats.Empty
        private set

    /** 是否完成过至少一次合法布点。 */
    private var seededOnce: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发；布点口径只在本宿主管，壳层不直改网格。 */
    fun dispatch(event: GrainseedEvent): GrainseedFace {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is GrainseedEvent.Seed -> onSeed(event.seed, event.cols, event.rows, event.nowMs)
            GrainseedEvent.Reset -> onReset()
        }
    }

    /** 一次布点，装配对应面孔；校验与扰动推导只此一处落笔，保证可复现网格与重排判定口径一致。 */
    fun seed(seed: Long, cols: Int, rows: Int, nowMs: Long): GrainseedFace {
        if (nowMs < 0L) {
            return markInvalid("negative-time", "seed time is negative")
        }
        if (cols <= 0 || cols > maxDim || rows <= 0 || rows > maxDim) {
            return markInvalid("dim-out-of-range", "cols and rows must be 1..64")
        }
        seededOnce = true

        val cells = cols * rows
        val values = IntArray(cells)
        var sumSq: Long = 0
        var zeros = 0
        var k = 0
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val v = cellValue(seed, c, r)
                values[k] = v
                sumSq += v.toLong() * v.toLong()
                if (v == 0) zeros++
                k++
            }
        }
        val squareMean = (sumSq / cells.toLong()).toInt()
        val reorderNeeded = squareMean > spreadLimit || zeros * 4 > cells

        grid = values
        gridCols = cols
        gridRows = rows

        val face = GrainseedFace(
            seed = seed,
            cols = cols,
            rows = rows,
            cellCount = cells,
            squareMean = squareMean,
            zeroCellCount = zeros,
            reorderNeeded = reorderNeeded,
            copyKey = if (reorderNeeded) "grainseed.reorder" else "grainseed.steady",
            prompt = "种子 $seed，网格 ${cols}×$rows",
        )
        state = face

        if (reorderNeeded) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = GrainseedMark.DEGRADED
            lastHint = "reorder"
        } else {
            stats = stats.copy(finishedCount = stats.finishedCount + 1)
            lastMark = GrainseedMark.READY
            lastHint = ""
        }
        refreshStage()
        return state
    }

    /** 取指定格扰动值；越界或未布点返回 0。 */
    fun valueAt(col: Int, row: Int): Int {
        if (col < 0 || row < 0 || col >= gridCols || row >= gridRows) return 0
        return grid[row * gridCols + col]
    }

    private fun onSeed(seed: Long, cols: Int, rows: Int, nowMs: Long): GrainseedFace =
        seed(seed, cols, rows, nowMs)

    /** 整数混叠哈希：同种子同坐标稳定复现，不取系统钟。 */
    private fun cellValue(seed: Long, col: Int, row: Int): Int {
        var h = seed xor (col.toLong() * 2654435761L) xor (row.toLong() * 2246822519L)
        h = h * 6364136223846793005L + 1442695040888963407L
        val v = (h ushr 32).toInt() and 0xFFFF
        return (v % 101) - 50
    }

    private fun markInvalid(hint: String, cause: String): GrainseedFace {
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        lastMark = GrainseedMark.INVALID
        lastHint = hint
        stage = GrainseedStage.Failed
        reason = cause
        return state
    }

    private fun onReset(): GrainseedFace {
        state = emptyFace()
        grid = IntArray(0)
        gridCols = 0
        gridRows = 0
        seededOnce = false
        stage = GrainseedStage.Empty
        reason = ""
        lastMark = GrainseedMark.PLAIN
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == GrainseedStage.Failed) return
        stage = when {
            stats.clampedCount > 0 -> GrainseedStage.Degraded
            !seededOnce -> GrainseedStage.Empty
            else -> GrainseedStage.Ready
        }
    }

    private fun emptyFace(): GrainseedFace = GrainseedFace(
        seed = 0L,
        cols = 0,
        rows = 0,
        cellCount = 0,
        squareMean = 0,
        zeroCellCount = 0,
        reorderNeeded = false,
        copyKey = "",
        prompt = "",
    )
}
