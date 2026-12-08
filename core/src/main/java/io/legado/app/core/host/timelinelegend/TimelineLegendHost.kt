package io.legado.app.core.host.timelinelegend

import io.legado.app.core.host.timelinelegend.LegendBand
import io.legado.app.core.host.timelinelegend.LegendEvent
import io.legado.app.core.host.timelinelegend.LegendMark
import io.legado.app.core.host.timelinelegend.LegendStage
import io.legado.app.core.host.timelinelegend.LegendState
import io.legado.app.core.host.timelinelegend.TimelineLegendStats

/**
 * 时间轴图例状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 绘制序按 [LegendBand.startYear] 升序、null 排末；同岁年份保持输入原序（稳定排序），
 *   后入列的带在绘制序中居后，即重叠时后者压前者；顺序确定可复现。
 * - ② [LegendState.enabled] 为空集表示全开；隐藏集合由内部 `hidden` 维护，对外不暴露 null。
 * - ③ 密度档合法域 1..3，越界钳制并计 `clamped`。
 * - ④ 缺年份带（startYear=null）仍保留绘制；只要存在一条缺年份带，整包进 Degraded 并计 `missingYear`。
 * - ⑤ 同 [LegendBand.label] 只保留首个出现者，重复项丢弃并计 `deduped`。
 * - ⑥ 四态 Ready / Degraded / Empty（零带）/ Failed；状态用枚举承载，禁用 null 代替状态。
 *
 * 空态 / Failed 态下 Toggle 与设档之外的动作均拒绝，不抛异常；Host 不取系统时钟、不碰平台类型。
 */
class TimelineLegendHost {

    private companion object {
        const val MIN_DENSITY = 1
        const val MAX_DENSITY = 3
        const val DEFAULT_DENSITY = 2
    }

    /** 起始年升序、null 排末的绘制序比较器；同岁次序交给稳定排序保留输入原序。 */
    private val drawOrder: Comparator<LegendBand> = Comparator { a, b ->
        val ay = a.startYear
        val by = b.startYear
        if (ay == null && by == null) return@Comparator 0
        if (ay == null) return@Comparator 1
        if (by == null) return@Comparator -1
        ay.compareTo(by)
    }

    /** 当前图例快照（不可变，外部只读）。 */
    var state: LegendState = LegendState(
        bands = emptyList(),
        enabled = emptySet(),
        density = DEFAULT_DENSITY,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: LegendStage = LegendStage.Empty
        private set

    /** Failed / Degraded 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: LegendMark = LegendMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TimelineLegendStats = TimelineLegendStats.Empty
        private set

    /** 被显式隐藏的带 id；空集等价于全开（判据②）。 */
    private val hidden: MutableSet<String> = mutableSetOf()

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: LegendEvent): LegendState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is LegendEvent.DataReady -> onDataReady(event.bands)
            is LegendEvent.DataMissing -> onDataMissing(event.reason)
            is LegendEvent.Toggle -> onToggle(event.id)
            is LegendEvent.SetDensity -> onSetDensity(event.density)
            is LegendEvent.Reset -> onReset()
        }
    }

    private fun onDataReady(bands: List<LegendBand>): LegendState {
        val kept = mutableListOf<LegendBand>()
        val seenLabels = mutableSetOf<String>()
        var deduped = 0
        for (band in bands) {
            if (!seenLabels.add(band.label)) {
                deduped += 1
                continue
            }
            kept += band
        }
        val missingYear = kept.count { it.startYear == null }
        val ordered = kept.sortedWith(drawOrder)
        hidden.clear()

        if (ordered.isEmpty()) {
            stage = LegendStage.Empty
            reason = null
            state = LegendState(bands = ordered, enabled = emptySet(), density = DEFAULT_DENSITY)
            lastMark = LegendMark.PLAIN
            stats = stats.copy(
                dedupedCount = stats.dedupedCount + deduped,
                missingYearCount = stats.missingYearCount + missingYear,
                successCount = stats.successCount + 1,
            )
            return state
        }

        stage = if (missingYear > 0) LegendStage.Degraded else LegendStage.Ready
        reason = null
        state = LegendState(
            bands = ordered,
            enabled = emptySet(),
            density = state.density.coerceIn(MIN_DENSITY, MAX_DENSITY),
        )
        lastMark = LegendMark.PLAIN
        stats = stats.copy(
            dedupedCount = stats.dedupedCount + deduped,
            missingYearCount = stats.missingYearCount + missingYear,
            successCount = stats.successCount + 1,
        )
        return state
    }

    private fun onToggle(id: String): LegendState {
        if (stage == LegendStage.Empty || stage == LegendStage.Failed) {
            lastMark = LegendMark.INVALID
            stats = stats.copy(
                rejectedCount = stats.rejectedCount + 1,
                invalidCount = stats.invalidCount + 1,
            )
            return state
        }
        if (state.bands.none { it.id == id }) {
            lastMark = LegendMark.INVALID
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            return state
        }
        if (!hidden.remove(id)) {
            hidden.add(id)
        }
        lastMark = LegendMark.PLAIN
        state = state.copy(enabled = deriveEnabled())
        stats = stats.copy(successCount = stats.successCount + 1)
        return state
    }

    private fun onSetDensity(density: Int): LegendState {
        val clamped = density.coerceIn(MIN_DENSITY, MAX_DENSITY)
        if (clamped != density) {
            lastMark = LegendMark.CLAMPED
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        } else {
            lastMark = LegendMark.PLAIN
        }
        state = state.copy(density = clamped)
        stats = stats.copy(successCount = stats.successCount + 1)
        return state
    }

    private fun onReset(): LegendState {
        hidden.clear()
        stage = LegendStage.Empty
        reason = null
        lastMark = LegendMark.PLAIN
        state = LegendState(bands = emptyList(), enabled = emptySet(), density = DEFAULT_DENSITY)
        return state
    }

    private fun onDataMissing(reason: String): LegendState {
        this.reason = reason
        stage = if (state.bands.isEmpty()) LegendStage.Empty else LegendStage.Failed
        lastMark = LegendMark.PLAIN
        return state
    }

    /** 由内部隐藏集合推导对外可见集合：无隐藏时返回空集（全开口径）。 */
    private fun deriveEnabled(): Set<String> {
        if (hidden.isEmpty()) return emptySet()
        return state.bands.map { it.id }.filterNot { hidden.contains(it) }.toSet()
    }
}
