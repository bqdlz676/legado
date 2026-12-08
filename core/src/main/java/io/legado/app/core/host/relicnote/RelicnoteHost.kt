package io.legado.app.core.host.relicnote

/**
 * 考据条目宿主（纯 JVM，无 IO / 协程 / 日志 / 随机 / 系统时钟）。
 *
 * 规则口径：
 * - 有效出处 = 书名、章名均非空白且偏移非负；其余出处计入缺失数，不进有效表。
 * - 有效出处按（书，章，偏移）三元组去重，保留首次出现顺序。
 * - 器物编号或称谓空白判非法，落 [RelicnoteState.Failed]，不静默兜底。
 * - 出处表为空，或存在缺字段出处，整条目标 Degraded。
 *
 * 收口取舍：空白编号 / 称谓与缺字段出处都如实落 Failed / Degraded，不补默认值静默放行，
 * 是为了让面板能区分「真有考据」与「资料残缺」；三元组去重保留首现顺序，避免同一出处被
 * 重复计成多条而抬高有效出处计数。
 */
sealed interface RelicnoteState {

    /** 条目编制完成，出处全部有效。 */
    data class Ready(
        val entry: NoteEntry,
    ) : RelicnoteState

    /** 条目编制完成，但存在缺字段出处；[missingSources] 为被剔出有效表的条数。 */
    data class Degraded(
        val entry: NoteEntry,
        val missingSources: Int,
    ) : RelicnoteState

    /** 无出处且链路未报非法；等待下一次编制恢复。 */
    data object Empty : RelicnoteState

    /** 入参非法：携带可读原因，等待下一次编制恢复。 */
    data class Failed(
        val reason: String,
    ) : RelicnoteState
}

/** 宿主显式状态枚举，供视觉层按态分流；与 [RelicnoteState] 一一对应。 */
enum class RelicnoteStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/**
 * 考据宿主：一次 [note] 调用迁移一次状态；统计只读累计，不参与条目判定。
 */
class RelicnoteHost {

    private var stats: RelicnoteStats = RelicnoteStats.Empty

    private var state: RelicnoteState = RelicnoteState.Empty

    /**
     * 编制器物 [relicId] / [relicName] 的考据条目，出处表 [sources]。非法入参不抛异常，落 Failed。
     */
    fun note(relicId: String, relicName: String, sources: List<SourceRef>): RelicnoteState {
        stats = stats.bumpNote()
        if (relicId.isBlank() || relicName.isBlank()) {
            state = RelicnoteState.Failed("relicId/relicName must not be blank")
            stats = stats.bumpMiss()
            return state
        }
        if (sources.isEmpty()) {
            val entry = NoteEntry(relicId, relicName, emptyList(), 1)
            state = RelicnoteState.Degraded(entry, 1)
            stats = stats.bumpMiss()
            return state
        }
        val valid = mutableListOf<SourceRef>()
        val seen = mutableSetOf<Triple<String, String, Int>>()
        var missing = 0
        for (source in sources) {
            val isValid = source.book.isNotBlank() && source.chapter.isNotBlank() && source.offset >= 0
            if (!isValid) {
                missing++
                continue
            }
            val key = Triple(source.book, source.chapter, source.offset)
            if (seen.add(key)) valid.add(source)
        }
        val entry = NoteEntry(relicId, relicName, valid.toList(), missing)
        state = if (missing == 0) {
            RelicnoteState.Ready(entry)
        } else {
            RelicnoteState.Degraded(entry, missing)
        }
        stats = stats.bumpHit(valid.size)
        return state
    }

    /** 当前状态只读副本。 */
    fun state(): RelicnoteState = state

    /** 当前宿主显式状态。 */
    fun stage(): RelicnoteStage = when (state) {
        is RelicnoteState.Ready -> RelicnoteStage.Ready
        is RelicnoteState.Degraded -> RelicnoteStage.Degraded
        is RelicnoteState.Empty -> RelicnoteStage.Empty
        is RelicnoteState.Failed -> RelicnoteStage.Failed
    }

    /** 当前累计统计只读快照。 */
    fun stats(): RelicnoteStats = stats
}
