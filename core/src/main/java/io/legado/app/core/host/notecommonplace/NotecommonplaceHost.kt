package io.legado.app.core.host.notecommonplace

/**
 * 摘注去重合并状态机（纯 JVM，可单测；不读系统钟）。
 * 重复键 = 同 bookId + chapterId + 起止下标；命中重复保留最早者，计数累加；
 * 非法条目（书 / 章空白、下标为负或倒置、正文空白）不入表判 Failed。
 */
class NotecommonplaceHost {

    private val groups: MutableMap<String, MergedNote> = LinkedHashMap()
    private var stage: CommonplaceStage = CommonplaceStage.Empty
    private var hasMerged: Boolean = false
    private val recorder = NotecommonplaceStatsRecorder()

    /** 投递事件，返回迁移回执；非法条目不改动全表。 */
    fun accept(event: CommonplaceEvent): CommonplaceResult {
        recorder.recordEvent()
        return when (event) {
            is CommonplaceEvent.DataReady -> onDataReady(event.entries)
            is CommonplaceEvent.Ingest -> onIngest(event.entry)
            is CommonplaceEvent.Reset -> onReset()
        }
    }

    /** 当前合并簇只读副本，保持首次落表顺序。 */
    fun notes(): List<MergedNote> = groups.values.toList()

    /** 当前宿主四态。 */
    fun stage(): CommonplaceStage = stage

    /** 当前累计统计只读快照。 */
    fun stats(): NotecommonplaceStats {
        recorder.settleSurvivors(groups.size)
        return recorder.snapshot()
    }

    private fun onDataReady(entries: List<CommonplaceEntry>): CommonplaceResult {
        groups.clear()
        hasMerged = false
        entries.forEach { entry ->
            if (isValid(entry)) {
                ingestInternal(entry)
            } else {
                recorder.recordInvalid()
            }
        }
        refreshStage()
        return CommonplaceResult(notes(), CommonplaceMark.Ok, null)
    }

    private fun onIngest(entry: CommonplaceEntry): CommonplaceResult {
        if (!isValid(entry)) {
            stage = CommonplaceStage.Failed
            recorder.recordInvalid()
            return CommonplaceResult(notes(), CommonplaceMark.Invalid, "摘注条目非法")
        }
        ingestInternal(entry)
        refreshStage()
        val existing = groups[keyOf(entry)]
        val mark = if ((existing?.occurrences ?: 0) > 1) CommonplaceMark.Merged else CommonplaceMark.Ok
        return CommonplaceResult(notes(), mark, null)
    }

    private fun onReset(): CommonplaceResult {
        groups.clear()
        hasMerged = false
        stage = CommonplaceStage.Empty
        return CommonplaceResult(notes(), CommonplaceMark.Ok, null)
    }

    /** 内部收录：命中既有簇按最早时刻保留代表，计数累加。 */
    private fun ingestInternal(entry: CommonplaceEntry) {
        recorder.recordIngested()
        val key = keyOf(entry)
        val existing = groups[key]
        if (existing == null) {
            groups[key] = MergedNote(entry, 1, emptyList())
            return
        }
        recorder.recordMerged()
        hasMerged = true
        val old = existing.representative
        if (entry.createdAtMs < old.createdAtMs) {
            groups[key] = MergedNote(entry, existing.occurrences + 1, existing.duplicateIds + old.id)
        } else {
            groups[key] = existing.copy(occurrences = existing.occurrences + 1, duplicateIds = existing.duplicateIds + entry.id)
        }
    }

    private fun refreshStage() {
        stage = when {
            groups.isEmpty() -> CommonplaceStage.Empty
            hasMerged -> CommonplaceStage.Degraded
            else -> CommonplaceStage.Ready
        }
    }

    private fun isValid(entry: CommonplaceEntry): Boolean =
        entry.bookId.isNotBlank() &&
            entry.chapterId.isNotBlank() &&
            entry.startOffset >= 0 &&
            entry.endOffset >= entry.startOffset &&
            entry.text.isNotBlank()

    private fun keyOf(entry: CommonplaceEntry): String =
        entry.bookId.trim() + "|" + entry.chapterId.trim() + "|" +
            entry.startOffset + "|" + entry.endOffset
}

/** 状态机回执：当前合并簇 + 判定标记 + 可读原因。 */
data class CommonplaceResult(
    val notes: List<MergedNote>,
    val mark: CommonplaceMark,
    val reason: String?,
)
