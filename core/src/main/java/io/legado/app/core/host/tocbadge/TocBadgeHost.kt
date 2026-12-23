package io.legado.app.core.host.tocbadge

import io.legado.app.core.host.tocbadge.BadgeEntry
import io.legado.app.core.host.tocbadge.BadgeEvent
import io.legado.app.core.host.tocbadge.BadgeKind
import io.legado.app.core.host.tocbadge.BadgeMark
import io.legado.app.core.host.tocbadge.BadgeStage
import io.legado.app.core.host.tocbadge.BadgeState
import io.legado.app.core.host.tocbadge.BadgeVolume
import io.legado.app.core.host.tocbadge.TocBadgeStats

/**
 * 目录徽标状态机迁移器（纯 JVM，可单测）。
 *
 * 归约规则：
 * - 总章数为负：输入非法，徽标 NONE，本轮落 Degraded；
 * - 未读章数为负：钳到 0 并记 CLAMPED；
 * - 总章数 0：NONE，数字 0；
 * - 未读 0 且已缓存：CACHED；未读 0 未缓存：DONE；未读大于 0：UNREAD，数字即未读数；
 * - RefreshVolume 找不到目标卷记 INVALID；四态：Ready / Degraded / Empty / Failed。
 */
class TocBadgeHost {

    /** 当前徽标快照（不可变，外部只读）。 */
    var state: BadgeState = BadgeState(emptyList())
        private set

    /** 宿主显式状态。 */
    var stage: BadgeStage = BadgeStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BadgeMark = BadgeMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TocBadgeStats = TocBadgeStats.Empty
        private set

    /** 已归约徽标条目，按装载顺序保留。 */
    private var entries: List<BadgeEntry> = emptyList()

    /** 事件入口。 */
    fun dispatch(event: BadgeEvent): BadgeState {
        val eventMs = when (event) {
            is BadgeEvent.SetVolumes -> event.nowMs
            is BadgeEvent.RefreshVolume -> event.nowMs
            is BadgeEvent.DataMissing -> event.nowMs
        }
        stats = stats.copy(eventTotal = stats.eventTotal + 1, lastEventMs = eventMs)
        when (event) {
            is BadgeEvent.SetVolumes -> onSetVolumes(event.volumes)
            is BadgeEvent.RefreshVolume -> onRefresh(event.volumeIndex, event.unreadChapters, event.cached)
            is BadgeEvent.DataMissing -> onDataMissing(event.reason)
        }
        return state
    }

    private fun onSetVolumes(raw: List<BadgeVolume>) {
        entries = raw.map { classify(it) }
        val illegal = entries.any { it.totalChapters < 0 }
        when {
            entries.isEmpty() -> {
                stage = BadgeStage.Empty
                lastMark = BadgeMark.PLAIN
            }
            illegal -> {
                stage = BadgeStage.Degraded
                lastMark = BadgeMark.DEGRADED
                stats = stats.copy(degradedCount = stats.degradedCount + 1)
            }
            else -> {
                stage = BadgeStage.Ready
                // 未读章数被钳到 0 的条目存在时，本轮落 CLAMPED 标记（与钳制计数同口径）。
                lastMark = if (raw.any { it.unreadChapters < 0 }) {
                    BadgeMark.CLAMPED
                } else {
                    BadgeMark.PLAIN
                }
            }
        }
        reason = ""
        publish()
    }

    private fun onRefresh(volumeIndex: Int, unreadChapters: Int, cached: Boolean) {
        val index = entries.indexOfFirst { it.volumeIndex == volumeIndex }
        if (index < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BadgeMark.INVALID
            return
        }
        val old = entries[index]
        val rebuilt = classify(BadgeVolume(volumeIndex, old.totalChapters, unreadChapters, cached))
        val next = entries.toMutableList()
        next[index] = rebuilt
        entries = next
        lastMark = BadgeMark.PLAIN
        publish()
    }

    private fun onDataMissing(reason: String) {
        entries = emptyList()
        stage = BadgeStage.Failed
        this.reason = reason
        lastMark = BadgeMark.INVALID
        publish()
    }

    private fun classify(volume: BadgeVolume): BadgeEntry {
        if (volume.totalChapters < 0) {
            return BadgeEntry(
                volumeIndex = volume.volumeIndex,
                totalChapters = volume.totalChapters,
                unreadChapters = volume.unreadChapters,
                cached = volume.cached,
                kind = BadgeKind.NONE,
                number = 0,
            )
        }
        var unread = volume.unreadChapters
        if (unread < 0) {
            unread = 0
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        val kind = when {
            volume.totalChapters == 0 -> BadgeKind.NONE
            unread == 0 && volume.cached -> BadgeKind.CACHED
            unread == 0 -> BadgeKind.DONE
            else -> BadgeKind.UNREAD
        }
        val number = if (kind == BadgeKind.UNREAD) unread else 0
        return BadgeEntry(
            volumeIndex = volume.volumeIndex,
            totalChapters = volume.totalChapters,
            unreadChapters = unread,
            cached = volume.cached,
            kind = kind,
            number = number,
        )
    }

    private fun publish() {
        state = BadgeState(entries = entries)
    }
}
