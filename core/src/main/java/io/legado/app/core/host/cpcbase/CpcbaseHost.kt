package io.legado.app.core.host.cpcbase

/**
 * 根据地多边形度量状态机迁移器（纯 JVM，可单测；全程整数，除法前先判零，不取系统钟、不做 IO）。
 *
 * 度量口径：
 * - 两轴不等长、顶点不足 3、千分比越界记 INVALID，落 Failed；顶点表为空落 Empty；
 * - 面积走鞋带公式：sum1 = Σ xᵢ·yᵢ₊₁，sum2 = Σ yᵢ·xᵢ₊₁，两倍面积 = |sum1 - sum2|，
 *   累加全程 Long 防溢出；面积 = 两倍面积 / 2；缩放面积 = 面积 · 千分比 / 1000；
 * - 重心为顶点坐标整数均值；除 n 前先判 n > 0；
 * - 包围盒零边或面积为零判退化，落 Degraded；其余落 Ready。
 */
class CpcbaseHost {

    /** 当前度量快照（不可变，外部只读）；初始为全零占位面孔。 */
    var measure: BaseMeasure = emptyMeasure()
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: BaseStage = BaseStage.Empty
        private set

    /** Failed 原因码；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BaseMark = BaseMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: CpcbaseStats = CpcbaseStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: CpcbaseEvent): BaseMeasure {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is CpcbaseEvent.Measure -> onMeasure(event.polygon)
            CpcbaseEvent.Reset -> onReset()
        }
        return measure
    }

    private fun onMeasure(p: BasePolygon) {
        if (p.xs.size != p.ys.size) {
            enterFailed(REASON_MISMATCH, p.nowMs)
            return
        }
        val n = p.xs.size
        if (n == 0) {
            measure = emptyMeasure()
            stage = BaseStage.Empty
            reason = ""
            lastMark = BaseMark.EMPTY
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            return
        }
        if (n < MIN_POINTS) {
            enterFailed(REASON_TOO_FEW, p.nowMs)
            return
        }
        if (p.scalePermille < 0 || p.scalePermille > MAX_PERMILLE) {
            enterFailed(REASON_SCALE, p.nowMs)
            return
        }
        var sum1 = 0L
        var sum2 = 0L
        var sumX = 0L
        var sumY = 0L
        var minX = p.xs[0]
        var minY = p.ys[0]
        var maxX = p.xs[0]
        var maxY = p.ys[0]
        for (i in 0 until n) {
            val j = (i + 1) % n
            val xi = p.xs[i].toLong()
            val yi = p.ys[i].toLong()
            val xj = p.xs[j].toLong()
            val yj = p.ys[j].toLong()
            sum1 += xi * yj
            sum2 += yi * xj
            sumX += xi
            sumY += yi
            if (p.xs[i] < minX) minX = p.xs[i]
            if (p.xs[i] > maxX) maxX = p.xs[i]
            if (p.ys[i] < minY) minY = p.ys[i]
            if (p.ys[i] > maxY) maxY = p.ys[i]
        }
        val diff = sum1 - sum2
        val area2 = if (diff < 0L) -diff else diff
        val area = area2 / 2L
        val scaledArea = area * p.scalePermille / MAX_PERMILLE.toLong()
        val centerX = (sumX / n.toLong()).toInt()
        val centerY = (sumY / n.toLong()).toInt()
        val width = maxX - minX
        val height = maxY - minY
        val degenerate = area == 0L || width == 0 || height == 0
        measure = BaseMeasure(
            pointCount = n,
            minX = minX,
            minY = minY,
            maxX = maxX,
            maxY = maxY,
            area2 = area2,
            area = area,
            scaledArea = scaledArea,
            centerX = centerX,
            centerY = centerY,
        )
        stats = stats.copy(
            degenerateCount = stats.degenerateCount + (if (degenerate) 1 else 0),
            pointTotal = stats.pointTotal + n,
            areaTotal = stats.areaTotal + area,
        )
        reason = ""
        if (degenerate) {
            stage = BaseStage.Degraded(measure)
            lastMark = BaseMark.DEGENERATE
        } else {
            stage = BaseStage.Ready(measure)
            lastMark = BaseMark.PLAIN
        }
    }

    private fun enterFailed(reason: String, nowMs: Long) {
        measure = emptyMeasure()
        stage = BaseStage.Failed(reason, nowMs)
        this.reason = reason
        lastMark = BaseMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun onReset() {
        measure = emptyMeasure()
        stage = BaseStage.Empty
        reason = ""
        lastMark = BaseMark.PLAIN
    }

    private fun emptyMeasure(): BaseMeasure = BaseMeasure(
        pointCount = 0,
        minX = 0,
        minY = 0,
        maxX = 0,
        maxY = 0,
        area2 = 0L,
        area = 0L,
        scaledArea = 0L,
        centerX = 0,
        centerY = 0,
    )

    companion object {
        /** 简单多边形最少顶点数。 */
        const val MIN_POINTS: Int = 3

        /** 千分比上限：1000 为常量非零，缩放除法安全。 */
        const val MAX_PERMILLE: Int = 1000

        /** 两轴不等长原因码。 */
        const val REASON_MISMATCH: String = "cpcbase-axis-mismatch"

        /** 顶点不足原因码。 */
        const val REASON_TOO_FEW: String = "cpcbase-points-too-few"

        /** 千分比越界原因码。 */
        const val REASON_SCALE: String = "cpcbase-scale-out-of-range"
    }
}
