package io.legado.app.core.host.tochit

import io.legado.app.core.host.tochit.HitEvent
import io.legado.app.core.host.tochit.HitMark
import io.legado.app.core.host.tochit.HitStage
import io.legado.app.core.host.tochit.HitState
import io.legado.app.core.host.tochit.TocHitEntry
import io.legado.app.core.host.tochit.TocHitStats

/**
 * 目录点击反查状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点：
 * - 装载时章 id 去重，重复只留首条并记 Degraded；零条目落 Empty；
 * - Pick 按可见行下标反查：命中返回章节号、卷序号与卷内偏移；
 * - 下标为负或超出条目数记 INVALID，不清空既有命中；
 * - 四态：Ready / Degraded（id 重复）/ Empty（零条目）/ Failed（数据缺失）。
 */
class TocHitHost {

    /** 当前反查快照（不可变，外部只读）。 */
    var state: HitState = HitState(emptyList(), -1, MISSING)
        private set

    /** 宿主显式状态。 */
    var stage: HitStage = HitStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: HitMark = HitMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TocHitStats = TocHitStats.Empty
        private set

    /** 归一化后的目录条目，下标即可见行下标。 */
    private var entries: List<TocHitEntry> = emptyList()

    /** 最近命中行下标；未命中为 -1。 */
    private var hitRowIndex: Int = -1

    /** 最近命中条目；未命中为 [MISSING]。 */
    private var hit: TocHitEntry = MISSING

    /** 事件入口。 */
    fun dispatch(event: HitEvent): HitState {
        val eventMs = when (event) {
            is HitEvent.SetEntries -> event.nowMs
            is HitEvent.Pick -> event.nowMs
            is HitEvent.DataMissing -> event.nowMs
        }
        stats = stats.copy(eventTotal = stats.eventTotal + 1, lastEventMs = eventMs)
        when (event) {
            is HitEvent.SetEntries -> onSetEntries(event.entries)
            is HitEvent.Pick -> onPick(event.rowIndex)
            is HitEvent.DataMissing -> onDataMissing(event.reason)
        }
        return state
    }

    private fun onSetEntries(raw: List<TocHitEntry>) {
        val seen = mutableSetOf<String>()
        val kept = mutableListOf<TocHitEntry>()
        var deduped = 0
        for (entry in raw) {
            if (!seen.add(entry.chapterId)) {
                deduped += 1
                continue
            }
            kept.add(entry)
        }
        entries = kept
        hitRowIndex = -1
        hit = MISSING
        val degraded = deduped > 0
        stats = stats.copy(
            dedupedCount = stats.dedupedCount + deduped,
            degradedCount = stats.degradedCount + if (degraded) 1 else 0,
        )
        when {
            entries.isEmpty() -> {
                stage = HitStage.Empty
                lastMark = HitMark.PLAIN
            }
            degraded -> {
                stage = HitStage.Degraded
                lastMark = HitMark.DEGRADED
            }
            else -> {
                stage = HitStage.Ready
                lastMark = HitMark.PLAIN
            }
        }
        reason = ""
        publish()
    }

    private fun onPick(rowIndex: Int) {
        if (entries.isEmpty()) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = HitMark.INVALID
            return
        }
        if (rowIndex < 0 || rowIndex >= entries.size) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = HitMark.INVALID
            return
        }
        hit = entries[rowIndex]
        hitRowIndex = rowIndex
        lastMark = HitMark.PLAIN
        publish()
    }

    private fun onDataMissing(reason: String) {
        entries = emptyList()
        hitRowIndex = -1
        hit = MISSING
        stage = HitStage.Failed
        this.reason = reason
        lastMark = HitMark.INVALID
        publish()
    }

    private fun publish() {
        state = HitState(rows = entries, hitRowIndex = hitRowIndex, hit = hit)
    }

    private companion object {
        /** 未命中占位条目：字段全 -1 / 空串，避免 null 兜底。 */
        val MISSING: TocHitEntry = TocHitEntry("", -1, -1, -1)
    }
}
