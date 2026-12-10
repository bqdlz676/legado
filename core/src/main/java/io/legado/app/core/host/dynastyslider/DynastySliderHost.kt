package io.legado.app.core.host.dynastyslider

import io.legado.app.core.host.dynastyslider.DynastyBand
import io.legado.app.core.host.dynastyslider.SliderEvent
import io.legado.app.core.host.dynastyslider.SliderMark
import io.legado.app.core.host.dynastyslider.SliderStage
import io.legado.app.core.host.dynastyslider.SliderState
import kotlin.math.abs

/**
 * 朝代滑条联动状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单 §3 判据）：
 * - offset 恒钳在 [0,1]，越界 mark = [SliderMark.CLAMPED]；
 * - 吸附取最近朝代带中心；等距取靠前者（更早朝代）；
 * - 惯性：|velocity| > [INERTIA_THRESHOLD] 按方向跨档，最多 [MAX_INERTIA_STEPS] 档，
 *   逐档衰减；阈值以内不跨档；
 * - 缺年份带不参与吸附，仍保留在原列表并计入跳过统计，不崩溃、不拖垮整表；
 * - 重叠带按 startYear 升序稳定排序（等 startYear 保持输入序），吸附先取第一个
 *   包含当前年份的带；
 * - SnapTo 下标越界不动作，mark = [SliderMark.INVALID]，状态不变。
 */
class DynastySliderHost {

    /** 原始带清单（含缺年份带，不参与吸附但保留）；原表与可吸附表分开存，便于回查被剔除的带。 */
    var bands: List<DynastyBand> = emptyList()
        private set

    /** 可吸附带清单：缺年份带剔除后按 startYear 稳定升序；吸附与惯性只在这份清单上走，避免空年份参与距离比较。 */
    var eligibleBands: List<DynastyBand> = emptyList()
        private set

    /** 当前滑条状态（不可变，外部只读）；每次迁移整份替换，上层拿不到可变内部表。 */
    var slider: SliderState = SliderState(offset = 0f, snappedIndex = -1, dragging = false, velocity = 0f)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed；界面按枚举分流，Failed 一旦落定不被常规吸附事件覆盖。 */
    var stage: SliderStage = SliderStage.Empty
        private set

    /** Failed / Degraded 携带的原因；常规态为 null；原因只读透出供界面提示，不再参与吸附判定。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记；逐分支可观测，测试按标记判定走了拖拽/钳制/越界/跳过哪条路径。 */
    var lastMark: SliderMark = SliderMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）；提示码只读透出供界面展示，不参与后续迁移判定。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: DynastySliderStats = DynastySliderStats.Empty
        private set

    /** 是否曾收到过非空带清单：空态靠这个标志判，不能看列表长度。 */
    private var hasBands: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: SliderEvent): SliderState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            SliderEvent.DragStart -> onDragStart()
            is SliderEvent.Drag -> onDrag(event.delta)
            is SliderEvent.DragEnd -> onDragEnd(event.velocity)
            is SliderEvent.SnapTo -> onSnapTo(event.index)
            is SliderEvent.DataReady -> onDataReady(event.bands)
            is SliderEvent.DataMissing -> onDataMissing(event.reason)
        }
    }

    private fun onDragStart(): SliderState {
        slider = slider.copy(dragging = true)
        lastMark = SliderMark.PLAIN
        lastHint = null
        return slider
    }

    private fun onDrag(delta: Float): SliderState {
        // 判据③：增量非有限值拒入；coerceIn 救不回 NaN/Inf，须先判有限性，状态保持不变。
        if (!delta.isFinite()) {
            lastMark = SliderMark.INVALID
            lastHint = null
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            return slider
        }
        val raw = slider.offset + delta
        val clamped = raw < 0f || raw > 1f
        val newOffset = raw.coerceIn(0f, 1f)
        slider = slider.copy(offset = newOffset, dragging = true)
        lastMark = if (clamped) SliderMark.CLAMPED else SliderMark.DRAGGED
        lastHint = null
        stats = stats.copy(
            clampedCount = stats.clampedCount + if (clamped) 1 else 0,
            successCount = stats.successCount + 1,
        )
        return slider
    }

    private fun onDragEnd(velocity: Float): SliderState {
        // 判据③：甩动速度进惯性衰减/快照，非有限值拒入；Inf 参与衰减与比较夹不回来。
        if (!velocity.isFinite()) {
            lastMark = SliderMark.INVALID
            lastHint = null
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            return slider
        }
        if (eligibleBands.isEmpty()) {
            slider = slider.copy(dragging = false, velocity = velocity)
            lastMark = if (bands.isEmpty()) SliderMark.PLAIN else SliderMark.SKIPPED
            lastHint = null
            return slider
        }

        // 1. 先取第一个包含当前年份的带；找不到再退回中心最近者。
        val currentYear = yearAt(slider.offset)
        var target = eligibleBands.firstOrNull { band ->
            val start = band.startYear
            val end = band.endYear
            start != null && end != null && start <= currentYear && currentYear <= end
        } ?: nearestCenter()

        // 2. 惯性：超阈值按方向跨档，最多 3 档，逐档衰减。
        if (abs(velocity) > INERTIA_THRESHOLD) {
            var index = eligibleBands.indexOf(target)
            var v = abs(velocity)
            val dir = if (velocity > 0f) 1 else -1
            var steps = 0
            while (v > INERTIA_THRESHOLD && steps < MAX_INERTIA_STEPS) {
                val next = index + dir
                if (next < 0 || next >= eligibleBands.size) break
                index = next
                v *= INERTIA_DECAY
                steps++
            }
            target = eligibleBands[index]
        }

        val snapped = eligibleBands.indexOf(target)
        slider = slider.copy(
            offset = centerOffset(target),
            snappedIndex = snapped,
            dragging = false,
            velocity = velocity,
        )
        lastMark = SliderMark.PLAIN
        lastHint = null
        stats = stats.copy(successCount = stats.successCount + 1)
        return slider
    }

    private fun onSnapTo(index: Int): SliderState {
        if (index < 0 || index >= bands.size) {
            lastMark = SliderMark.INVALID
            lastHint = null
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            return slider
        }
        val band = bands[index]
        if (band.startYear == null || band.endYear == null) {
            // 该缺年份带入表时已在 onDataReady 计入 skippedCount，此处只标记跳过、不重复计。
            lastMark = SliderMark.SKIPPED
            lastHint = null
            return slider
        }
        val targetIndex = eligibleBands.indexOf(band)
        slider = slider.copy(
            offset = centerOffset(band),
            snappedIndex = targetIndex,
            dragging = false,
            velocity = 0f,
        )
        lastMark = SliderMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        return slider
    }

    private fun onDataReady(bands: List<DynastyBand>): SliderState {
        this.bands = bands
        // 口径对齐 Stats：缺年份带入表即被排除，按条数累计 skippedCount；
        // SnapTo 再命中该带只标 SKIPPED，不重复计数。
        val missingCount = bands.count { it.startYear == null || it.endYear == null }
        eligibleBands = bands.filter { it.startYear != null && it.endYear != null }
            .sortedBy { it.startYear ?: 0 }
        hasBands = bands.isNotEmpty()
        stage = when {
            bands.isEmpty() -> SliderStage.Empty
            bands.any { it.startYear == null || it.endYear == null } -> SliderStage.Degraded
            else -> SliderStage.Ready
        }
        reason = null
        slider = SliderState(offset = 0f, snappedIndex = -1, dragging = false, velocity = 0f)
        lastMark = SliderMark.PLAIN
        lastHint = null
        stats = stats.copy(skippedCount = stats.skippedCount + missingCount)
        return slider
    }

    private fun onDataMissing(reason: String): SliderState {
        this.reason = reason
        stage = if (!hasBands) SliderStage.Empty else SliderStage.Failed
        lastMark = SliderMark.PLAIN
        lastHint = null
        return slider
    }

    /** 中心归一化偏移；唯一带或区间退化时落在 0.5。 */
    private fun centerOffset(band: DynastyBand): Float {
        val min = yearMin() ?: return 0.5f
        val max = yearMax() ?: return 0.5f
        if (max <= min) return 0.5f
        val start = band.startYear ?: return 0.5f
        val end = band.endYear ?: return 0.5f
        val center = (start + end) / 2f
        return ((center - min) / (max - min)).coerceIn(0f, 1f)
    }

    /** 最近中心带：严格小于才替换，等距保留先遍历到的（升序 = 更早朝代）。 */
    private fun nearestCenter(): DynastyBand {
        var best = eligibleBands.first()
        var bestDist = abs(centerOffset(best) - slider.offset)
        eligibleBands.forEach { band ->
            val dist = abs(centerOffset(band) - slider.offset)
            if (dist < bestDist) {
                best = band
                bestDist = dist
            }
        }
        return best
    }

    private fun yearAt(offset: Float): Int {
        val min = yearMin() ?: return 0
        val max = yearMax() ?: return min
        return (min + offset * (max - min)).toInt()
    }

    private fun yearMin(): Int? = eligibleBands.mapNotNull { it.startYear }.minOrNull()

    private fun yearMax(): Int? = eligibleBands.mapNotNull { it.endYear }.maxOrNull()

    companion object {
        /** 惯性跨档阈值：每秒归一化单位。 */
        const val INERTIA_THRESHOLD: Float = 0.35f

        /** 单次惯性最多跨档数。 */
        const val MAX_INERTIA_STEPS: Int = 3

        /** 每跨一档速度衰减系数。 */
        private const val INERTIA_DECAY: Float = 0.6f
    }
}
