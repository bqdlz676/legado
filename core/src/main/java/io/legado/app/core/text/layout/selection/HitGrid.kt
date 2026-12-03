package io.legado.app.core.text.layout.selection

/**
 * 已排定字符的落位矩形：纯几何不可变。
 *
 * 〔序号口径〕[ordinal] 为阅读序全局序号（0 起，跨帧编号由上层排版层保证）；
 * 竖排时矩形仍按页面坐标给（x 向右、y 向下），阅读走向的顺序口径归 [WordBoundary]，
 * 本件只做几何最近邻，不判横排 / 竖排走向。
 */
data class CharBox(
    val ordinal: Int,
    val lineOrdinal: Int,
    val pageOrdinal: Int,
    val columnOrdinal: Int,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val char: String,
) {
    /** 字身水平中心，手柄锚点纵向对齐用。 */
    val centerX: Float get() = (left + right) / 2f

    /** 字身垂直中心，手柄锚点横向对齐用。 */
    val centerY: Float get() = (top + bottom) / 2f
}

/**
 * 一行落位：行带 y 区间与该行字符。
 *
 * 〔行带口径〕[top] ≤ y < [bottom] 视为落在行内；行与行之间的空隙归最近邻行，
 * 不做半行归属硬切，避免手指压在行缝上时选不到字。
 */
data class LineFrame(
    val lineOrdinal: Int,
    val pageOrdinal: Int,
    val top: Float,
    val bottom: Float,
    val cells: List<CharBox>,
)

/**
 * 命中结果：最近字符序号与置信度；空网格 [ordinal] = -1、[confidence] = 0。
 *
 * [inside] 为 true 表示落点确实压在某字矩形内；false 表示落在行间 / 字间，
 * 经距离衰减后取最近邻，上层长按放大镜与手柄吸附应以 [inside] 决定是否放大字身。
 */
data class HitResult(
    val ordinal: Int,
    val lineOrdinal: Int,
    val pageOrdinal: Int,
    val columnOrdinal: Int,
    val confidence: Float,
    val inside: Boolean,
)

/**
 * 触点到字符的命中网格：行按 y 排序可二分，字在行内按 x 最近邻。
 *
 * 〔衰减口径〕字内置信度 1.0；字间 / 行间按「纵向行距缺口 + 横向字距缺口」相对
 * [decayRadius] 线性衰减，钳到 [0,1]。半径由上层按字注尺寸注入，本层不持字号常量。
 *
 * 〔空网格兜底〕无行时不抛异常，返回 ordinal=-1 的零置信结果；调用方按无文本分支处理。
 */
class HitGrid(
    lines: List<LineFrame>,
    decayRadius: Float = DEFAULT_DECAY_RADIUS,
) {
    private val frames: List<LineFrame> = lines.sortedBy { it.top }
    private val byOrdinal: Map<Int, CharBox> =
        frames.flatMap { it.cells }.associateBy { it.ordinal }
    private val lineTops: FloatArray = FloatArray(frames.size) { frames[it].top }
    private val radius: Float = if (decayRadius > 0f) decayRadius else DEFAULT_DECAY_RADIUS

    /** 已落位字符总数。 */
    val size: Int get() = byOrdinal.size

    /** 按序号取字；序号不在网格内返回 null。 */
    fun cellAt(ordinal: Int): CharBox? = byOrdinal[ordinal]

    /** 网格内最小序号；空网格返回 -1。 */
    fun firstOrdinal(): Int = byOrdinal.keys.minOrNull() ?: -1

    /** 网格内最大序号；空网格返回 -1。 */
    fun lastOrdinal(): Int = byOrdinal.keys.maxOrNull() ?: -1

    /**
     * 命中测试：先按 y 二分最近邻行，再在行内按 x 最近邻字。
     * 行内无字（空行占位）时退回行级归属，序号记 -1 并带行 / 页信息。
     */
    fun hitTest(x: Float, y: Float): HitResult {
        if (frames.isEmpty()) return HitResult(-1, -1, -1, -1, 0f, false)
        val frame = frames[nearestLineIndex(y)]
        val cell = nearestCell(frame, x)
            ?: return HitResult(-1, frame.lineOrdinal, frame.pageOrdinal, -1, 0f, false)

        val vGap = verticalGap(frame, y)
        val hGap = horizontalGap(cell, x)
        val inside = vGap <= 0f && hGap <= 0f
        val confidence = when {
            inside -> 1f
            else -> (1f - (vGap + hGap) / radius).coerceIn(0f, 1f)
        }
        return HitResult(
            ordinal = cell.ordinal,
            lineOrdinal = cell.lineOrdinal,
            pageOrdinal = cell.pageOrdinal,
            columnOrdinal = cell.columnOrdinal,
            confidence = confidence,
            inside = inside,
        )
    }

    /** 二分定位 y 最近邻行：先找首个 top > y 的行，再与上一行比行带距离。 */
    private fun nearestLineIndex(y: Float): Int {
        if (frames.size == 1) return 0
        var lo = 0
        var hi = frames.size - 1
        while (lo < hi) {
            val mid = (lo + hi) / 2
            if (lineTops[mid] <= y) lo = mid + 1 else hi = mid
        }
        var cand = lo
        if (cand > 0 && y < lineTops[cand]) cand -= 1
        if (cand + 1 < frames.size) {
            val d0 = bandDistance(frames[cand], y)
            val d1 = bandDistance(frames[cand + 1], y)
            if (d1 < d0) cand = cand + 1
        }
        return cand
    }

    /** 点到行带的纵向缺口：行内 0；之上取 top-y，之下取 y-bottom。 */
    private fun bandDistance(frame: LineFrame, y: Float): Float = when {
        y < frame.top -> frame.top - y
        y > frame.bottom -> y - frame.bottom
        else -> 0f
    }

    /** 与 [bandDistance] 同口径，供命中置信度使用。 */
    private fun verticalGap(frame: LineFrame, y: Float): Float = bandDistance(frame, y)

    /** 行内按 x 取最近邻字：取横向缺口最小者；并列取左侧字，保证稳定序。 */
    private fun nearestCell(frame: LineFrame, x: Float): CharBox? {
        var best: CharBox? = null
        var bestGap = Float.POSITIVE_INFINITY
        for (cell in frame.cells) {
            val gap = horizontalGap(cell, x)
            if (gap < bestGap) {
                bestGap = gap
                best = cell
            }
        }
        return best
    }

    /** 点到字矩形的横向缺口：字内 0；之左取 left-x，之右取 x-right。 */
    private fun horizontalGap(cell: CharBox, x: Float): Float = when {
        x < cell.left -> cell.left - x
        x > cell.right -> x - cell.right
        else -> 0f
    }

    companion object {
        /** 距离衰减兜底半径（坐标单位继承上层排版系）；注入非正时退回此值。 */
        const val DEFAULT_DECAY_RADIUS: Float = 48f
    }
}
