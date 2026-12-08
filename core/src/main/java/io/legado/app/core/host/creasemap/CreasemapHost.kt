package io.legado.app.core.host.creasemap

/**
 * 折痕画布状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：宽高 ≥1、条数 ≥0 合法，越界落 Failed；条数超过上限夹紧到上限并记 Degraded；
 * 画布低于最小尺寸仍布痕但记 Degraded；折痕按序号奇偶交替横/竖，
 * 交点数 = 横向条数 × 纵向条数；坐标全部落在画布边界内。
 */
class CreasemapHost {

    /** 当前布痕结果（不可变，外部只读）。 */
    var state: MapResult = MapResult(width = 0, height = 0, count = 0, lines = emptyList(), intersections = 0)
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: MapStage = MapStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: MapMark = MapMark.PLAIN
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: CreasemapStats = CreasemapStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: MapEvent): MapResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is MapEvent.Layout -> onLayout(event)
            MapEvent.Reset -> onReset()
        }
    }

    private fun onLayout(e: MapEvent.Layout): MapResult {
        if (e.width < 1 || e.height < 1 || e.count < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = MapMark.INVALID
            lastHint = "invalid-map-input"
            reasonCode = CODE_INVALID_INPUT
            stage = MapStage.Failed
            return state
        }
        val countClamped: Boolean
        val n: Int
        if (e.count > MAX_COUNT) {
            countClamped = true
            n = MAX_COUNT
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastHint = "count-clamped"
        } else {
            countClamped = false
            n = e.count
            lastHint = ""
        }
        val small = e.width < MIN_W || e.height < MIN_H
        if (small) {
            stats = stats.copy(smallCount = stats.smallCount + 1)
        }
        val lines = buildLines(e.width, e.height, n)
        val hCount = (n + 1) / 2
        val vCount = n / 2
        val intersections = hCount * vCount
        state = MapResult(width = e.width, height = e.height, count = n, lines = lines, intersections = intersections)
        configured = true
        reasonCode = 0
        stats = stats.copy(horizontalCount = stats.horizontalCount + hCount, verticalCount = stats.verticalCount + vCount)
        lastMark = when {
            countClamped -> MapMark.COUNT_CLAMP
            small -> MapMark.SMALL
            n == 0 -> MapMark.PLAIN
            lines.last().horizontal -> MapMark.HORIZONTAL
            else -> MapMark.VERTICAL
        }
        refreshStage(countClamped, small)
        return state
    }

    /** 按序号交替横/竖；位置用整数均分，分母 n+1 已保证 ≥1。 */
    private fun buildLines(width: Int, height: Int, n: Int): List<CreaseLine> {
        val denom = n + 1
        if (denom <= 1) return emptyList()
        val out = ArrayList<CreaseLine>(n)
        for (i in 0 until n) {
            if (i % 2 == 0) {
                val y = (i + 1) * height / denom
                out.add(CreaseLine(x1 = 0, y1 = y, x2 = width, y2 = y, horizontal = true))
            } else {
                val x = (i + 1) * width / denom
                out.add(CreaseLine(x1 = x, y1 = 0, x2 = x, y2 = height, horizontal = false))
            }
        }
        return out
    }

    private fun onReset(): MapResult {
        state = MapResult(width = 0, height = 0, count = 0, lines = emptyList(), intersections = 0)
        configured = false
        stage = MapStage.Empty
        reasonCode = 0
        lastMark = MapMark.PLAIN
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage(clamped: Boolean, small: Boolean) {
        if (stage == MapStage.Failed) return
        stage = when {
            !configured -> MapStage.Empty
            clamped || small || stats.clampedCount > 0 || stats.smallCount > 0 -> MapStage.Degraded
            else -> MapStage.Ready
        }
    }

    companion object {
        const val MIN_W = 8
        const val MIN_H = 8
        const val MAX_COUNT = 64
        const val CODE_INVALID_INPUT = 1
    }
}
