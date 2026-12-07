package io.legado.app.core.host.scribblepath

/**
 * 笔迹路径宿主（纯 JVM，无渲染、无 IO、无系统时钟、无协程）。
 *
 * 职责口径：
 * - 简化折线：在连续三点中剔除共线冗余点（叉积为零且中点夹在两端之间）。
 * - 求总长：各段平方距离走整数开方近似后求和，不引入浮点。
 * - 测速：逐段比较「平方距离 / 时间平方」，跨段用交叉乘法避免除法；峰值取整数近似。
 *
 * 状态口径（优先级从高到低）：
 * - nowMs 为负或点内 t 为负：进 Failed，报告归零位。
 * - 点不足两点：进 Empty。
 * - 点全部重合、时间倒流或时间戳重复：进 Degraded。
 * - 其余进 Ready。
 */
class ScribblepathHost {

    private val recorder = ScribblepathStatsRecorder()
    private var initialized = false
    private var last: PathOutcome = emptyOutcome()

    /** 投递一个分析事件，返回迁移回执。 */
    fun accept(event: PathEvent): PathOutcome = when (event) {
        is PathEvent.Inspect -> inspect(event.points, event.nowMs)
        is PathEvent.Reset -> onReset()
    }

    /**
     * 按采样触点清单做一次路径分析；非法输入返回 INVALID 回执，报告归零。
     */
    fun inspect(points: List<PathPoint>, nowMs: Long): PathOutcome {
        recorder.recordInspect()
        val invalidReason = validate(points, nowMs)
        if (invalidReason.isNotEmpty()) {
            recorder.recordInvalid()
            initialized = true
            last = PathOutcome(emptyReport(nowMs), PathMark.INVALID, invalidReason)
            return last
        }
        if (points.size <= 1) {
            recorder.recordEmpty()
            initialized = true
            last = PathOutcome(
                report = emptyReport(nowMs).copy(
                    pointCount = points.size,
                    simplifiedCount = points.size,
                ),
                mark = PathMark.EMPTY,
                reason = "",
            )
            return last
        }
        val simplified = simplify(points)
        val monotonic = isMonotonic(points)
        val duplicateT = hasDuplicateTime(points)
        val collapsed = simplified.size <= 1
        val total = totalLength(simplified)
        val peak = peakSpeed(simplified)
        val removed = points.size - simplified.size
        when {
            collapsed || !monotonic || duplicateT -> recorder.recordDegraded()
            else -> recorder.recordReady()
        }
        if (removed > 0) recorder.recordRedundant(removed.toLong())
        recorder.recordSegments((simplified.size - 1).toLong())
        val report = PathReport(
            pointCount = points.size,
            simplifiedCount = simplified.size,
            removedCount = removed,
            totalLength = total,
            peakSpeed = peak,
            monotonicTime = monotonic,
            nowMs = nowMs,
        )
        initialized = true
        last = PathOutcome(
            report = report,
            mark = if (collapsed || !monotonic || duplicateT) PathMark.DEGRADED else PathMark.OK,
            reason = "",
        )
        return last
    }

    /** 当前路径只读回执。 */
    fun state(): PathOutcome = last

    /** 当前宿主显式状态。 */
    fun stage(): PathStage = when {
        !initialized -> PathStage.Empty
        last.mark == PathMark.INVALID -> PathStage.Failed
        last.mark == PathMark.EMPTY -> PathStage.Empty
        last.mark == PathMark.DEGRADED -> PathStage.Degraded
        else -> PathStage.Ready
    }

    /** 当前累计统计只读快照。 */
    fun stats(): ScribblepathStats = recorder.snapshot()

    /** 共线冗余剔除：对外暴露便于测试逐段断言，内部口径与 [inspect] 一致。 */
    internal fun simplify(points: List<PathPoint>): List<PathPoint> {
        if (points.size <= 2) return points.toList()
        val out = ArrayList<PathPoint>(points.size)
        out.add(points[0])
        var anchor = 0
        var i = 1
        while (i < points.size - 1) {
            val a = points[anchor]
            val b = points[i]
            val c = points[i + 1]
            if (collinear(a, b, c) && between(a, b, c)) {
                i++
            } else {
                out.add(b)
                anchor = i
                i++
            }
        }
        out.add(points.last())
        return out
    }

    /** 折线总长：各段整数开方近似后求和。 */
    internal fun totalLength(points: List<PathPoint>): Long {
        var sum = 0L
        for (i in 1 until points.size) {
            val dx = (points[i].x - points[i - 1].x).toLong()
            val dy = (points[i].y - points[i - 1].y).toLong()
            sum += isqrt(dx * dx + dy * dy)
        }
        return sum
    }

    /** 笔速峰值：只统计 dt > 0 的时段，跨段交叉乘法比较，整数近似出值。 */
    internal fun peakSpeed(points: List<PathPoint>): Long {
        if (points.size < 2) return 0L
        var bestSq = -1L
        var bestDt = 1L
        for (i in 1 until points.size) {
            val dt = points[i].t - points[i - 1].t
            if (dt <= 0L) continue
            val dx = (points[i].x - points[i - 1].x).toLong()
            val dy = (points[i].y - points[i - 1].y).toLong()
            val sq = dx * dx + dy * dy
            if (bestSq < 0L || sq * bestDt * bestDt > bestSq * dt * dt) {
                bestSq = sq
                bestDt = dt
            }
        }
        if (bestSq < 0L) return 0L
        return isqrt(bestSq) / bestDt
    }

    private fun validate(points: List<PathPoint>, nowMs: Long): String {
        if (nowMs < 0) return "nowMs negative"
        points.forEach { if (it.t < 0) return "point time negative" }
        return ""
    }

    private fun isMonotonic(points: List<PathPoint>): Boolean {
        for (i in 1 until points.size) {
            if (points[i].t < points[i - 1].t) return false
        }
        return true
    }

    private fun hasDuplicateTime(points: List<PathPoint>): Boolean {
        for (i in 1 until points.size) {
            if (points[i].t == points[i - 1].t) return true
        }
        return false
    }

    private fun collinear(a: PathPoint, b: PathPoint, c: PathPoint): Boolean {
        val cross = (b.x.toLong() - a.x) * (c.y.toLong() - a.y) -
            (b.y.toLong() - a.y) * (c.x.toLong() - a.x)
        return cross == 0L
    }

    private fun between(a: PathPoint, b: PathPoint, c: PathPoint): Boolean {
        val dot = (a.x - b.x).toLong() * (c.x - b.x) +
            (a.y - b.y).toLong() * (c.y - b.y)
        return dot <= 0L
    }

    /** 整数平方根近似（牛顿迭代），入参非负；结果向下取整。 */
    private fun isqrt(v: Long): Long {
        if (v <= 0L) return 0L
        var x = v
        var y = (x + 1L) / 2L
        while (y < x) {
            x = y
            y = (x + v / x) / 2L
        }
        return x
    }

    private fun onReset(): PathOutcome {
        initialized = false
        last = emptyOutcome()
        return last
    }

    private fun emptyReport(nowMs: Long): PathReport = PathReport(
        pointCount = 0,
        simplifiedCount = 0,
        removedCount = 0,
        totalLength = 0L,
        peakSpeed = 0L,
        monotonicTime = true,
        nowMs = nowMs,
    )

    private fun emptyOutcome(): PathOutcome = PathOutcome(
        report = emptyReport(0L),
        mark = PathMark.OK,
        reason = "",
    )
}
