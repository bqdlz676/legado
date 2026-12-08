package io.legado.app.core.host.dicnote

/**
 * 查词笔记归档宿主（纯 JVM，无 IO / 协程 / 日志 / 随机 / 系统时钟）。
 *
 * 规则口径：
 * - 归一键 = 词面 + 书 + 章；同键重复归档合并：次数 +1，刷新最近时刻，首见时刻保留。
 * - 列举按书过滤，章可选；排序为最近时刻降序 → 词面字典序升序（确定性兜底）。
 * - 词面或书标识为空落 [DicnoteState.Failed]，不静默建条；章标识可为空串（全书归档）。
 */
sealed interface DicnoteState {

    /** 本次归档新建条目，在册表完整。 */
    data class Ready(
        val entries: List<NoteEntry>,
    ) : DicnoteState

    /** 本次归档为同键合并；[merges] 为累计合并次数。 */
    data class Degraded(
        val entries: List<NoteEntry>,
        val merges: Int,
    ) : DicnoteState

    /** 尚无在册条目；链路正常。 */
    data object Empty : DicnoteState

    /** 入参非法：携带可读原因，等待下一次归档恢复。 */
    data class Failed(
        val reason: String,
    ) : DicnoteState
}

/** 宿主显式状态枚举，供视觉层按态分流；与 [DicnoteState] 一一对应。 */
enum class DicnoteStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/** 笔记归档宿主；时刻一律由入参 [nowMs] 注入。 */
class DicnoteHost {

    private val entries: MutableList<NoteEntry> = mutableListOf()

    private var stats: DicnoteStats = DicnoteStats.Empty

    private var state: DicnoteState = DicnoteState.Empty

    /**
     * 归档一次查词；返回迁移后的状态，不入异常路径。
     * 为什么同键合并：词面+书+章命中已有条目只累加次数并刷新最近时刻，首见时刻保留，避免同词重复建条。
     */
    fun archive(
        word: String,
        bookId: String,
        chapterId: String,
        nowMs: Long,
    ): DicnoteState {
        stats = stats.bumpArchive()
        val w = word.trim()
        val b = bookId.trim()
        if (w.isEmpty() || b.isEmpty()) {
            state = DicnoteState.Failed("blank word or bookId")
            return state
        }
        val c = chapterId.trim()
        val existing = entries.firstOrNull {
            it.word == w && it.bookId == b && it.chapterId == c
        }
        if (existing != null) {
            val merged = existing.copy(
                count = existing.count + 1,
                lastSeenMs = nowMs,
            )
            val index = entries.indexOf(existing)
            entries[index] = merged
            stats = stats.bumpMerge().bumpEntries(entries.size)
            state = DicnoteState.Degraded(entries.toList(), stats.snapshot().merges)
            return state
        }
        entries.add(NoteEntry(w, b, c, nowMs, nowMs, 1))
        stats = stats.bumpEntries(entries.size)
        state = DicnoteState.Ready(entries.toList())
        return state
    }

    /**
     * 按书 [bookId] 列举；[chapterId] 为 null 不限章，非空时精确到章。
     * 返回只读副本，最近时刻降序、词面升序。
     * 为什么加词面兜底：最近时刻相同的批次按字典序定序，重跑列举顺序稳定。
     */
    fun list(bookId: String, chapterId: String?): List<NoteEntry> {
        val b = bookId.trim()
        return entries.filter { entry ->
            entry.bookId == b && (chapterId == null || entry.chapterId == chapterId.trim())
        }.sortedWith(
            compareByDescending<NoteEntry> { it.lastSeenMs }.thenBy { it.word },
        )
    }

    /** 当前状态只读副本；引用透出后内部条目表不被外部改乱。 */
    fun state(): DicnoteState = state

    /** 当前宿主显式状态；视觉层按枚举分流，不必逐条密封状态做 when。 */
    fun stage(): DicnoteStage = when (state) {
        is DicnoteState.Ready -> DicnoteStage.Ready
        is DicnoteState.Degraded -> DicnoteStage.Degraded
        is DicnoteState.Empty -> DicnoteStage.Empty
        is DicnoteState.Failed -> DicnoteStage.Failed
    }

    /** 当前累计统计只读快照。 */
    fun stats(): DicnoteStats = stats
}
