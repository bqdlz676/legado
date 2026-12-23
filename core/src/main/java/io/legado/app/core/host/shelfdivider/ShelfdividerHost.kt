package io.legado.app.core.host.shelfdivider

import io.legado.app.core.host.shelfdivider.DividerSpec
import io.legado.app.core.host.shelfdivider.DividerState
import io.legado.app.core.host.shelfdivider.ShelfdividerEvent
import io.legado.app.core.host.shelfdivider.ShelfdividerRole
import io.legado.app.core.host.shelfdivider.ShelfdividerStage
import io.legado.app.core.host.shelfdivider.ShelfdividerStats

/**
 * 书架隔板状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，隔板归一与折叠减薄规则收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型，非有限浮点输入进 Failed，快照内不出现 NaN。
 *
 * 迁移要点（对应派单判据）：
 * - ① groups ≤ 1 时不放隔板，计 rejected。
 * - ② afterIndex 越界丢弃，计 dropped。
 * - ③ thicknessDp 钳到 [2, 12] dp，越界计 clamped。
 * - ④ 折叠态下隔板厚度乘 0.5，计 thinned。
 * - ⑤ 同 afterIndex 重复保留先到者，计 deduped。
 * - ⑥ 四态 Ready / Degraded（dropped / clamped / thinned / deduped）/ Empty（无分组）/ Failed。
 */
class ShelfdividerHost {

    private companion object {
        /** 厚度下限 dp（判据③）。 */
        const val THICK_MIN = 2f

        /** 厚度上限 dp（判据③）。 */
        const val THICK_MAX = 12f

        /** 折叠态厚度折算系数（判据④）。 */
        const val COLLAPSE_FACTOR = 0.5f
    }

    /** 当前隔板快照（不可变，外部只读）。 */
    var state: DividerState = DividerState(specs = emptyList(), collapsed = false)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfdividerStage = ShelfdividerStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfdividerRole = ShelfdividerRole.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfdividerStats = ShelfdividerStats.Empty
        private set

    /** 当前隔板基础规格（未折算折叠厚度）。 */
    private var kept: MutableList<DividerSpec> = mutableListOf()

    /** 当前折叠态。 */
    private var collapsed: Boolean = false

    /** 降级置位：发生过 dropped / clamped / thinned / deduped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfdividerEvent): DividerState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfdividerEvent.DataReady -> onDataReady(event.groups)
            is ShelfdividerEvent.SetCollapsed -> onSetCollapsed(event.flag)
            is ShelfdividerEvent.Reset -> onReset()
        }
    }

    private fun onDataReady(groups: List<DividerSpec>): DividerState {
        if (stage == ShelfdividerStage.Failed) {
            return reject()
        }
        // 判据①：≤1 组不放隔板。
        if (groups.size <= 1) {
            kept = mutableListOf()
            return reject()
        }
        val groupCount = groups.size
        val nextKept = mutableListOf<DividerSpec>()
        val seen = mutableSetOf<Int>()
        var dropped = 0
        var clamped = 0
        var deduped = 0
        for (raw in groups) {
            // 判据②：索引越界丢弃。
            if (raw.afterIndex < 0 || raw.afterIndex >= groupCount) {
                dropped += 1
                continue
            }
            // 判据⑤：同索引重复保留先到者。
            if (seen.contains(raw.afterIndex)) {
                deduped += 1
                continue
            }
            seen.add(raw.afterIndex)
            if (raw.thicknessDp.isNaN() || raw.thicknessDp.isInfinite()) {
                fail("隔板厚度非有限值：${raw.thicknessDp}")
                return state
            }
            // 判据③：厚度双向钳制。
            val base = raw.thicknessDp.coerceIn(THICK_MIN, THICK_MAX)
            if (base != raw.thicknessDp) {
                clamped += 1
            }
            nextKept.add(DividerSpec(afterIndex = raw.afterIndex, thicknessDp = base))
        }
        kept = nextKept
        if (dropped > 0) {
            degraded = true
            stats = stats.copy(droppedCount = stats.droppedCount + dropped)
        }
        if (clamped > 0) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + clamped)
        }
        if (deduped > 0) {
            degraded = true
            stats = stats.copy(dedupedCount = stats.dedupedCount + deduped)
        }
        // 已处于折叠态时，新载入隔板同样按减薄口径计 thinned。
        if (collapsed && nextKept.isNotEmpty()) {
            degraded = true
            stats = stats.copy(thinnedCount = stats.thinnedCount + nextKept.size)
        }
        lastMark = when {
            dropped > 0 -> ShelfdividerRole.DROPPED
            clamped > 0 -> ShelfdividerRole.CLAMPED
            deduped > 0 -> ShelfdividerRole.DEDUPED
            else -> ShelfdividerRole.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetCollapsed(flag: Boolean): DividerState {
        if (stage == ShelfdividerStage.Failed) {
            return reject()
        }
        if (flag == collapsed) {
            lastMark = ShelfdividerRole.PLAIN
            return publish()
        }
        collapsed = flag
        if (flag) {
            // 判据④：进入折叠态，现存隔板逐块计 thinned。
            degraded = true
            stats = stats.copy(thinnedCount = stats.thinnedCount + kept.size)
            lastMark = ShelfdividerRole.THINNED
        } else {
            lastMark = ShelfdividerRole.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): DividerState {
        kept = mutableListOf()
        collapsed = false
        degraded = false
        stage = ShelfdividerStage.Empty
        reason = null
        lastMark = ShelfdividerRole.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfdividerStage.Failed) {
            return
        }
        stage = when {
            kept.isEmpty() -> ShelfdividerStage.Empty
            degraded -> ShelfdividerStage.Degraded
            else -> ShelfdividerStage.Ready
        }
    }

    private fun reject(): DividerState {
        lastMark = ShelfdividerRole.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfdividerStage.Failed
        lastMark = ShelfdividerRole.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): DividerState {
        val specs = kept.map { base ->
            val display = if (collapsed) base.thicknessDp * COLLAPSE_FACTOR else base.thicknessDp
            DividerSpec(afterIndex = base.afterIndex, thicknessDp = display)
        }
        state = DividerState(specs = specs, collapsed = collapsed)
        return state
    }
}
