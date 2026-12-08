package io.legado.app.core.host.inkcite

/**
 * 坐标反查状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 逐笔画求点到折线的最小平方距离，取最近笔画；并列时先入索引者胜；
 * - 笔内位置按最近线段的投影参数归一化到 0–1000 整数；单点笔画位置恒为 0；
 * - 空索引下查询落 Empty 并计 miss；Failed 态下查询记 INVALID；
 * - 四态：Ready（命中）/ Degraded（预留）/ Empty（无笔画）/ Failed（数据缺失）。
 */
class InkciteHost {

    /** 当前反查结果快照（不可变，外部只读）。 */
    var state: CiteState = CiteState("", -1, 0, 0, 0)
        private set

    /** 宿主显式状态。 */
    var stage: CiteStage = CiteStage.Empty
        private set

    /** Empty / Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: CiteMark = CiteMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkciteStats = InkciteStats.Empty
        private set

    /** 当前笔画索引（未过空点列剔除的全量在本字段之外）。 */
    private var index: List<CiteStroke> = emptyList()

    /** 事件入口。 */
    fun dispatch(event: CiteEvent): CiteState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is CiteEvent.IndexReady -> onIndexReady(event.strokes)
            is CiteEvent.Query -> onQuery(event.x, event.y)
            is CiteEvent.DataMissing -> onDataMissing(event.reason)
            CiteEvent.Reset -> onReset()
        }
        return state
    }

    private fun onIndexReady(strokes: List<CiteStroke>) {
        val seen = mutableSetOf<String>()
        val valid = ArrayList<CiteStroke>()
        var rejected = 0
        for (stroke in strokes) {
            if (!seen.add(stroke.id)) continue
            if (stroke.points.isEmpty()) {
                rejected += 1
                continue
            }
            valid.add(stroke)
        }
        stats = stats.copy(rejectedCount = stats.rejectedCount + rejected)
        index = valid
        state = CiteState("", -1, 0, 0, valid.size)
        reason = ""
        lastMark = CiteMark.PLAIN
        stage = if (valid.isEmpty()) CiteStage.Empty else CiteStage.Ready
    }

    private fun onQuery(x: Int, y: Int) {
        if (stage == CiteStage.Failed) {
            markInvalid()
            return
        }
        if (index.isEmpty()) {
            stats = stats.copy(missCount = stats.missCount + 1)
            reason = REASON_EMPTY
            state = CiteState("", -1, x, y, 0)
            stage = CiteStage.Empty
            lastMark = CiteMark.PLAIN
            return
        }
        var bestId = ""
        var bestDist = Long.MAX_VALUE
        var bestPos = -1
        for (stroke in index) {
            val (d, pos) = nearestOnStroke(InkPoint(x, y), stroke.points)
            if (d < bestDist) {
                bestDist = d
                bestId = stroke.id
                bestPos = pos
            }
        }
        stats = stats.copy(queryCount = stats.queryCount + 1)
        state = CiteState(bestId, bestPos, x, y, index.size)
        reason = ""
        lastMark = CiteMark.PLAIN
        stage = CiteStage.Ready
    }

    private fun onDataMissing(reason: String) {
        index = emptyList()
        stage = CiteStage.Failed
        this.reason = reason
        lastMark = CiteMark.INVALID
        state = CiteState("", -1, 0, 0, 0)
    }

    private fun onReset() {
        index = emptyList()
        stage = CiteStage.Empty
        reason = ""
        lastMark = CiteMark.PLAIN
        state = CiteState("", -1, 0, 0, 0)
    }

    private fun markInvalid() {
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        lastMark = CiteMark.INVALID
    }

    /** 返回该笔画上的最小平方距离与笔内归一化位置。 */
    private fun nearestOnStroke(p: InkPoint, pts: List<InkPoint>): Pair<Long, Int> {
        val n = pts.size
        if (n == 1) return dist2(p, pts.first()) to 0
        var bestD = Long.MAX_VALUE
        var bestSeg = 0
        for (i in 0 until n - 1) {
            val d = pointSegDistSq(p, pts[i], pts[i + 1])
            if (d < bestD) {
                bestD = d
                bestSeg = i
            }
        }
        return bestD to positionOn(pts, bestSeg, p)
    }

    /** 投影参数归一化：位置 = (seg + u)/(n-1) 映射到 0–1000，纯整数运算。 */
    private fun positionOn(pts: List<InkPoint>, seg: Int, p: InkPoint): Int {
        val a = pts[seg]
        val b = pts[seg + 1]
        val abx = (b.x - a.x).toLong()
        val aby = (b.y - a.y).toLong()
        val apx = (p.x - a.x).toLong()
        val apy = (p.y - a.y).toLong()
        val len2 = abx * abx + aby * aby
        var u = 0L
        if (len2 > 0L) {
            val dot = abx * apx + aby * apy
            u = when {
                dot <= 0L -> 0L
                dot >= len2 -> len2
                else -> dot
            }
        }
        val denom = (pts.size - 1).toLong() * len2
        val num = seg.toLong() * len2 + u
        var pos = if (denom == 0L) 0L else (1000L * num + denom / 2) / denom
        if (pos < 0L) pos = 0L
        if (pos > 1000L) pos = 1000L
        return pos.toInt()
    }

    private fun pointSegDistSq(p: InkPoint, a: InkPoint, b: InkPoint): Long {
        val abx = (b.x - a.x).toLong()
        val aby = (b.y - a.y).toLong()
        val apx = (p.x - a.x).toLong()
        val apy = (p.y - a.y).toLong()
        val len2 = abx * abx + aby * aby
        if (len2 == 0L) return apx * apx + apy * apy
        val dot = abx * apx + aby * apy
        if (dot <= 0L) return apx * apx + apy * apy
        if (dot >= len2) {
            val bpx = (p.x - b.x).toLong()
            val bpy = (p.y - b.y).toLong()
            return bpx * bpx + bpy * bpy
        }
        val cross = abx * apy - aby * apx
        return (cross * cross) / len2
    }

    private fun dist2(a: InkPoint, b: InkPoint): Long {
        val dx = (a.x - b.x).toLong()
        val dy = (a.y - b.y).toLong()
        return dx * dx + dy * dy
    }

    companion object {
        /** 空索引原因码。 */
        const val REASON_EMPTY: String = "NO_STROKE"
    }
}
