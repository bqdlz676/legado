package io.legado.app.core.host.notepanel

import io.legado.app.core.host.notepanel.NoteEntry
import io.legado.app.core.host.notepanel.NotePanelEvent
import io.legado.app.core.host.notepanel.NotePanelStats
import io.legado.app.core.host.notepanel.NoteStage
import io.legado.app.core.host.notepanel.NoteMark
import io.legado.app.core.host.notepanel.NotePanelState

/**
 * 笔记面板迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - [NotePanelEvent.Jump] 产出 jumpTarget=chapterIndex 并保留 selectedId；
 *   [NotePanelEvent.ConsumeJump] 清空目标，一次性，不可重复消费；
 * - 同 chapterIndex 多条按 charOffset 升序（稳定排序）；
 * - [NotePanelEvent.Delete] 不存在 id 计 rejected，不抛异常；
 * - 删除当前选中项后 selectedId 置 null；
 * - entries 为空进 Empty（不是 Failed）；DataMissing 且已有数据进 Failed 并保留；
 * - Ready / Degraded（有重复偏移已合并）/ Empty / Failed 显式落态。
 */
class NotePanelHost {

    /** 当前面板状态（不可变，外部只读）。 */
    var state: NotePanelState = NotePanelState(emptyList(), null, null)
        private set

    /** 宿主显式状态。 */
    var stage: NoteStage = NoteStage.Empty
        private set

    /** Failed / 拒绝携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: NoteMark = NoteMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: NotePanelStats = NotePanelStats.Empty
        private set

    /**
     * 事件入口。
     * 为什么条目排序合并、选中与一次性跳转收口在本入口：面板快照与四态迁移只随本入口推进，
     * 外部不就地改条目表或选中/跳转目标，同一批条目重复装载结论一致，拒绝只登记台账而不改原快照。
     */
    fun dispatch(event: NotePanelEvent): NotePanelState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is NotePanelEvent.DataReady -> onDataReady(event.entries)
            is NotePanelEvent.DataMissing -> onDataMissing(event.reason)
            is NotePanelEvent.Select -> onSelect(event.id)
            is NotePanelEvent.Jump -> onJump(event.id)
            is NotePanelEvent.ConsumeJump -> onConsumeJump()
            is NotePanelEvent.Delete -> onDelete(event.id)
        }
    }

    private fun onDataReady(entries: List<NoteEntry>): NotePanelState {
        val normalized = normalize(entries)
        val merged = entries.size - normalized.size
        stats = stats.copy(mergedCount = stats.mergedCount + merged)
        state = NotePanelState(entries = normalized, selectedId = null, jumpTarget = null)
        reason = null
        lastHint = null
        when {
            normalized.isEmpty() -> stage = NoteStage.Empty
            merged > 0 -> stage = NoteStage.Degraded
            else -> stage = NoteStage.Ready
        }
        lastMark = if (merged > 0) NoteMark.MERGED else NoteMark.PLAIN
        return state
    }

    private fun onDataMissing(reason: String): NotePanelState {
        lastHint = "DATA_MISSING"
        if (state.entries.isEmpty()) {
            stage = NoteStage.Empty
        } else {
            // 已有数据：进 Failed 并保留原条目，不就地清空。
            stage = NoteStage.Failed
        }
        this.reason = reason
        lastMark = NoteMark.PLAIN
        return state
    }

    private fun onSelect(id: String): NotePanelState {
        if (state.entries.none { it.id == id }) {
            reject("UNKNOWN_NOTE", "select unknown note")
            return state
        }
        state = state.copy(selectedId = id)
        lastMark = NoteMark.PLAIN
        lastHint = null
        reason = null
        return state
    }

    private fun onJump(id: String): NotePanelState {
        val target = state.entries.firstOrNull { it.id == id }
        if (target == null) {
            reject("UNKNOWN_NOTE", "jump unknown note")
            return state
        }
        // 保留 selectedId 不动；只写一次性跳转目标。
        state = state.copy(jumpTarget = target.chapterIndex)
        lastMark = NoteMark.PLAIN
        lastHint = null
        reason = null
        return state
    }

    private fun onConsumeJump(): NotePanelState {
        if (state.jumpTarget == null) {
            reject("NO_JUMP", "consume without jump target")
            return state
        }
        state = state.copy(jumpTarget = null)
        lastMark = NoteMark.PLAIN
        lastHint = null
        reason = null
        return state
    }

    private fun onDelete(id: String): NotePanelState {
        if (state.entries.none { it.id == id }) {
            reject("UNKNOWN_NOTE", "delete unknown note")
            return state
        }
        val kept = state.entries.filter { it.id != id }
        val keptSelected = if (state.selectedId == id) null else state.selectedId
        state = state.copy(entries = kept, selectedId = keptSelected)
        lastMark = NoteMark.PLAIN
        lastHint = null
        reason = null
        refreshStage()
        return state
    }

    /** 稳定排序：先章节后偏移；同章节同偏移只留首条。 */
    private fun normalize(input: List<NoteEntry>): List<NoteEntry> {
        val sorted = input.sortedWith(compareBy({ it.chapterIndex }, { it.charOffset }))
        val out = mutableListOf<NoteEntry>()
        val seen = mutableSetOf<Pair<Int, Int>>()
        for (entry in sorted) {
            val key = entry.chapterIndex to entry.charOffset
            if (seen.add(key)) out.add(entry)
        }
        return out
    }

    private fun reject(hint: String, why: String) {
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        lastMark = NoteMark.REJECTED
        lastHint = hint
        reason = why
    }

    private fun refreshStage() {
        if (stage == NoteStage.Failed) return
        stage = when {
            state.entries.isEmpty() -> NoteStage.Empty
            stats.mergedCount > 0 -> NoteStage.Degraded
            else -> NoteStage.Ready
        }
    }
}
