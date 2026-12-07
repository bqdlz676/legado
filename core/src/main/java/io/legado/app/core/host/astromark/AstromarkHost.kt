package io.legado.app.core.host.astromark

/**
 * 星等亮度映射状态机迁移器（纯 JVM，可单测）。
 *
 * 映射要点（对应派单主题：星等亮度映射）：
 * - 空 id 或星等越界（-30..100 之外）拒收，计 rejectedCount，不进快照；
 * - 可见上限 6.5 等（65）：亮于等于上限可见，暗于上限不可见；
 * - 半径 = 14 - 星等/5，夹紧 1..14；透明度 = 100 - 星等，夹紧 10..100；
 * - 有拒收落 Degraded；零有效条目或全部不可见落 Empty；源缺失落 Failed。
 */
class AstromarkHost {

    /** 当前映射快照（不可变，外部只读）。 */
    var state: MarkState = MarkState(emptyList(), 0, 0)
        private set

    /** 宿主显式状态。 */
    var stage: MarkStage = MarkStage.Empty
        private set

    /** Empty / Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: MarkMark = MarkMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: AstromarkStats = AstromarkStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: AstromarkEvent): MarkState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is AstromarkEvent.DataReady -> onDataReady(event.stars)
            is AstromarkEvent.DataMissing -> onDataMissing(event.reason)
            AstromarkEvent.Reset -> onReset()
        }
        return state
    }

    private fun onDataReady(stars: List<StarSource>) {
        val entries = mutableListOf<MarkEntry>()
        var rejected = 0
        stars.forEach { star ->
            if (star.id.isBlank() || star.magTenths < MAG_MIN || star.magTenths > MAG_MAX) {
                rejected += 1
                return@forEach
            }
            val visible = star.magTenths <= LIMIT_TENTHS
            val radius = clampInt(RADIUS_BASE - star.magTenths / 5, RADIUS_MIN, RADIUS_MAX)
            val opacity = clampInt(OPACITY_BASE - star.magTenths, OPACITY_MIN, OPACITY_MAX)
            entries.add(
                MarkEntry(
                    source = star,
                    magTenths = star.magTenths,
                    radius = radius,
                    opacity = opacity,
                    visible = visible,
                ),
            )
        }
        val visibleCount = entries.count { it.visible }
        val invisibleCount = entries.size - visibleCount
        state = MarkState(entries, visibleCount, invisibleCount)
        stats = stats.copy(rejectedCount = stats.rejectedCount + rejected)
        reason = null
        when {
            entries.isEmpty() || visibleCount == 0 -> {
                stage = MarkStage.Empty
                lastMark = if (entries.isEmpty()) MarkMark.PLAIN else MarkMark.DEGRADED
            }
            rejected > 0 -> {
                stage = MarkStage.Degraded
                lastMark = MarkMark.DEGRADED
            }
            else -> {
                stage = MarkStage.Ready
                lastMark = MarkMark.PLAIN
            }
        }
    }

    private fun onDataMissing(reason: String) {
        state = MarkState(emptyList(), 0, 0)
        stage = MarkStage.Failed
        this.reason = reason
        lastMark = MarkMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun onReset() {
        state = MarkState(emptyList(), 0, 0)
        stage = MarkStage.Empty
        reason = null
        lastMark = MarkMark.PLAIN
    }

    private fun clampInt(value: Int, min: Int, max: Int): Int =
        when {
            value < min -> min
            value > max -> max
            else -> value
        }

    companion object {
        /** 合法星等下界（十分之一等，-3.0 等）。 */
        const val MAG_MIN: Int = -30

        /** 合法星等上界（十分之一等，10.0 等）。 */
        const val MAG_MAX: Int = 100

        /** 肉眼可见上限（十分之一等，6.5 等）。 */
        const val LIMIT_TENTHS: Int = 65

        private const val RADIUS_BASE: Int = 14
        private const val RADIUS_MIN: Int = 1
        private const val RADIUS_MAX: Int = 14
        private const val OPACITY_BASE: Int = 100
        private const val OPACITY_MIN: Int = 10
        private const val OPACITY_MAX: Int = 100
    }
}
