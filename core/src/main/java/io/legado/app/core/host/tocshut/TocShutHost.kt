package io.legado.app.core.host.tocshut

import io.legado.app.core.host.tocshut.ChapterNode
import io.legado.app.core.host.tocshut.ShutEvent
import io.legado.app.core.host.tocshut.ShutMark
import io.legado.app.core.host.tocshut.ShutRow
import io.legado.app.core.host.tocshut.ShutStage
import io.legado.app.core.host.tocshut.ShutState
import io.legado.app.core.host.tocshut.TocShutStats
import io.legado.app.core.host.tocshut.VolumeNode

/**
 * 目录两级折叠状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点：
 * - 装载时章 id 全局去重，重复只留首条并记 Degraded；零卷落 Empty；
 * - 默认展开全部卷；定位章节时自动展开其所在卷并记当前行；
 * - 可见行序：卷行在前，展开卷下的章行紧随其后；卷行缩进 0，章行缩进 1；
 * - 卷序号 / 章下标越界记 INVALID，不改既有折叠集合；
 * - 四态：Ready / Degraded（章 id 重复）/ Empty（零卷）/ Failed（数据缺失）。
 */
class TocShutHost {

    /** 当前折叠视图快照（不可变，外部只读）。 */
    var state: ShutState = ShutState(emptyList(), emptySet(), "", 0, 0)
        private set

    /** 宿主显式状态。 */
    var stage: ShutStage = ShutStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShutMark = ShutMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TocShutStats = TocShutStats.Empty
        private set

    /** 归一化后的卷序列。 */
    private var volumes: List<VolumeNode> = emptyList()

    /** 全量章扁平化槽位：定位章节时按全量下标反查所在卷与卷内偏移。 */
    private var flat: List<FlatSlot> = emptyList()

    /** 当前展开的卷序号集合。 */
    private val expanded: MutableSet<Int> = mutableSetOf()

    /** 当前定位章行 id；未定位为空串。 */
    private var currentRowId: String = ""

    /** 事件入口。 */
    fun dispatch(event: ShutEvent): ShutState {
        val eventMs = when (event) {
            is ShutEvent.SetTree -> event.nowMs
            is ShutEvent.ExpandVolume -> event.nowMs
            is ShutEvent.CollapseVolume -> event.nowMs
            is ShutEvent.LocateChapter -> event.nowMs
            is ShutEvent.DataMissing -> event.nowMs
        }
        stats = stats.copy(eventTotal = stats.eventTotal + 1, lastEventMs = eventMs)
        when (event) {
            is ShutEvent.SetTree -> onSetTree(event.volumes)
            is ShutEvent.ExpandVolume -> onExpand(event.volumeIndex)
            is ShutEvent.CollapseVolume -> onCollapse(event.volumeIndex)
            is ShutEvent.LocateChapter -> onLocate(event.chapterIndex)
            is ShutEvent.DataMissing -> onDataMissing(event.reason)
        }
        return state
    }

    private fun onSetTree(raw: List<VolumeNode>) {
        val seen = mutableSetOf<String>()
        val keptVolumes = mutableListOf<VolumeNode>()
        var deduped = 0
        for (vol in raw) {
            val keptChapters = mutableListOf<ChapterNode>()
            for (ch in vol.chapters) {
                if (!seen.add(ch.id)) {
                    deduped += 1
                    continue
                }
                keptChapters.add(ch)
            }
            keptVolumes.add(VolumeNode(vol.title, keptChapters))
        }
        volumes = keptVolumes
        flat = buildFlat(keptVolumes)
        expanded.clear()
        for (vi in keptVolumes.indices) {
            expanded.add(vi)
        }
        currentRowId = ""
        val degraded = deduped > 0
        stats = stats.copy(
            dedupedCount = stats.dedupedCount + deduped,
            degradedCount = stats.degradedCount + if (degraded) 1 else 0,
        )
        when {
            volumes.isEmpty() -> {
                stage = ShutStage.Empty
                lastMark = ShutMark.PLAIN
            }
            degraded -> {
                stage = ShutStage.Degraded
                lastMark = ShutMark.DEGRADED
            }
            else -> {
                stage = ShutStage.Ready
                lastMark = ShutMark.PLAIN
            }
        }
        reason = ""
        publish()
    }

    private fun onExpand(volumeIndex: Int) {
        if (volumes.isEmpty() || volumeIndex < 0 || volumeIndex >= volumes.size) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = ShutMark.INVALID
            return
        }
        expanded.add(volumeIndex)
        lastMark = ShutMark.PLAIN
        publish()
    }

    private fun onCollapse(volumeIndex: Int) {
        if (volumes.isEmpty() || volumeIndex < 0 || volumeIndex >= volumes.size) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = ShutMark.INVALID
            return
        }
        expanded.remove(volumeIndex)
        lastMark = ShutMark.PLAIN
        publish()
    }

    private fun onLocate(chapterIndex: Int) {
        if (flat.isEmpty() || chapterIndex < 0 || chapterIndex >= flat.size) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = ShutMark.INVALID
            return
        }
        val slot = flat[chapterIndex]
        expanded.add(slot.volumeIndex)
        currentRowId = slot.node.id
        lastMark = ShutMark.PLAIN
        publish()
    }

    private fun onDataMissing(reason: String) {
        volumes = emptyList()
        flat = emptyList()
        expanded.clear()
        currentRowId = ""
        stage = ShutStage.Failed
        this.reason = reason
        lastMark = ShutMark.INVALID
        publish()
    }

    private fun buildFlat(vols: List<VolumeNode>): List<FlatSlot> {
        val slots = mutableListOf<FlatSlot>()
        vols.forEachIndexed { vi, vol ->
            vol.chapters.forEachIndexed { off, ch ->
                slots.add(FlatSlot(vi, off, ch))
            }
        }
        return slots
    }

    private fun buildRows(): List<ShutRow> {
        val rows = mutableListOf<ShutRow>()
        volumes.forEachIndexed { vi, vol ->
            rows.add(
                ShutRow(
                    rowId = "vol-$vi",
                    kind = ShutKind.VOLUME,
                    title = vol.title,
                    indent = 0,
                    volumeIndex = vi,
                    chapterOffset = -1,
                ),
            )
            if (vi in expanded) {
                vol.chapters.forEachIndexed { off, ch ->
                    rows.add(
                        ShutRow(
                            rowId = ch.id,
                            kind = ShutKind.CHAPTER,
                            title = ch.title,
                            indent = 1,
                            volumeIndex = vi,
                            chapterOffset = off,
                        ),
                    )
                }
            }
        }
        return rows
    }

    private fun publish() {
        state = ShutState(
            rows = buildRows(),
            expandedVolumes = expanded.toSet(),
            currentRowId = currentRowId,
            volumeCount = volumes.size,
            chapterCount = flat.size,
        )
    }

    private data class FlatSlot(
        val volumeIndex: Int,
        val offsetInVolume: Int,
        val node: ChapterNode,
    )
}
