package io.legado.app.core.host.omenmark

/**
 * 星图标注状态机迁移器（纯 JVM，可单测）。
 *
 * 标注要点（对应派单主题：星图标注）：
 * - 赤经古度 0..364 映到画布横坐标，赤纬 -90..90 映到纵坐标；越界先夹紧；
 * - 标注框尺寸固定；与已落框矩形相交时按固定步长先横后纵错位，记录 dx / dy；
 * - 发生错位或坐标夹紧即落 Degraded；空序列落 Empty；星图缺失落 Failed。
 */
class OmenmarkHost {

    /** 当前标注快照（不可变，外部只读）。 */
    var state: MarkState = MarkState(emptyList(), 0, 0, 0L)
        private set

    /** 宿主显式状态。 */
    var stage: MarkStage = MarkStage.Empty
        private set

    /** Empty / Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: MarkMark = MarkMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: OmenmarkStats = OmenmarkStats.Empty
        private set

    /**
     * 事件入口：每条事件先计入事件总数，再按封闭集合分发。
     * 为什么事件收口在这一个分派：赤经赤纬夹紧、矩形相交错位与位移记录只此一处改内部标注，
     * 外部不就地挪框，保证 Ready/Degraded/Empty/Failed 四态迁移与投影口径一致。
     */
    fun dispatch(event: OmenmarkEvent): MarkState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is OmenmarkEvent.MarkReady -> onMarkReady(event.points, event.nowMs)
            is OmenmarkEvent.MarkMissing -> onMarkMissing(event.reason)
            OmenmarkEvent.Reset -> onReset()
        }
        return state
    }

    private fun onMarkReady(points: List<SkyMark>, nowMs: Long) {
        if (points.isEmpty()) {
            state = MarkState(emptyList(), 0, 0, nowMs)
            stage = MarkStage.Empty
            reason = "标注点序列为空"
            lastMark = MarkMark.PLAIN
            return
        }
        val placed = mutableListOf<MarkBox>()
        val entries = mutableListOf<MarkEntry>()
        var displaced = 0
        points.forEach { point ->
            val ra = clampInt(point.ra, RA_MIN, RA_MAX)
            val dec = clampInt(point.dec, DEC_MIN, DEC_MAX)
            val baseX = ra
            val baseY = DEC_MAX - dec
            var bx = baseX
            var by = baseY
            var tries = 0
            while (intersectsAny(bx, by, placed) && tries < MAX_TRIES) {
                bx += DISPLACE_STEP
                if (bx + BOX_WIDTH > CANVAS_WIDTH) {
                    bx = 0
                    by += DISPLACE_STEP
                }
                tries += 1
            }
            val box = MarkBox(
                x = bx,
                y = by,
                width = BOX_WIDTH,
                height = BOX_HEIGHT,
                dx = bx - baseX,
                dy = by - baseY,
                displaced = bx != baseX || by != baseY,
            )
            placed.add(box)
            if (box.displaced) {
                displaced += 1
            }
            entries.add(MarkEntry(source = point, box = box, ra = ra, dec = dec))
        }
        val clamped = entries.count { it.ra != it.source.ra || it.dec != it.source.dec }
        state = MarkState(entries, entries.size, displaced, nowMs)
        stats = stats.copy(displacedCount = stats.displacedCount + displaced)
        stats = stats.copy(markedCount = stats.markedCount + entries.size)
        reason = ""
        when {
            entries.isEmpty() -> {
                stage = MarkStage.Empty
                lastMark = MarkMark.PLAIN
            }
            displaced > 0 || clamped > 0 -> {
                stage = MarkStage.Degraded
                lastMark = MarkMark.DEGRADED
            }
            else -> {
                stage = MarkStage.Ready
                lastMark = MarkMark.PLAIN
            }
        }
    }

    private fun onMarkMissing(reason: String) {
        state = MarkState(emptyList(), 0, 0, 0L)
        stage = MarkStage.Failed
        this.reason = reason
        lastMark = MarkMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun onReset() {
        state = MarkState(emptyList(), 0, 0, 0L)
        stage = MarkStage.Empty
        reason = ""
        lastMark = MarkMark.PLAIN
    }

    private fun intersectsAny(x: Int, y: Int, placed: List<MarkBox>): Boolean =
        placed.any { other ->
            x < other.x + other.width &&
                x + BOX_WIDTH > other.x &&
                y < other.y + other.height &&
                y + BOX_HEIGHT > other.y
        }

    private fun clampInt(value: Int, min: Int, max: Int): Int =
        when {
            value < min -> min
            value > max -> max
            else -> value
        }

    companion object {
        /** 赤经下界（含）。 */
        const val RA_MIN: Int = 0

        /** 赤经上界（含）。 */
        const val RA_MAX: Int = 364

        /** 赤纬下界（含）。 */
        const val DEC_MIN: Int = -90

        /** 赤纬上界（含）。 */
        const val DEC_MAX: Int = 90

        /** 画布宽（古度整圆）。 */
        const val CANVAS_WIDTH: Int = 365

        /** 画布高（赤纬跨度）。 */
        const val CANVAS_HEIGHT: Int = 181

        /** 标注框宽（固定）。 */
        const val BOX_WIDTH: Int = 40

        /** 标注框高（固定）。 */
        const val BOX_HEIGHT: Int = 20

        /** 单次错位步长。 */
        const val DISPLACE_STEP: Int = 24

        /** 错位尝试上限，超出后保留末位落点。 */
        const val MAX_TRIES: Int = 8
    }
}
