package io.legado.app.core.host.syncconflict

/** 冲突判定条目（纯值对象，不触碰文件系统与网络）。 */
data class ConflictEntry(
    val key: String,
    val modifiedMs: Long,
    val payload: String,
)

/** 三端取值收口：某端缺条目时落 [Absent]，不用 null 兜底。 */
sealed interface SideValue {
    data class Present(val entry: ConflictEntry) : SideValue
    data object Absent : SideValue
}

/** 单 key 三方对照记录（不可变，外部只读）。 */
data class ConflictRecord(
    val key: String,
    val baseline: SideValue,
    val local: SideValue,
    val remote: SideValue,
    val winner: String,
    val status: String,
)

/** 冲突判定快照（不可变，外部只读）。 */
data class ConflictState(
    val records: Map<String, ConflictRecord>,
    val conflictCount: Int,
    val localWon: Int,
    val remoteWon: Int,
    val cleanCount: Int,
)

/** 判定事件封闭集合：冲突收口与胜者建议收口在 [SyncconflictHost]。 */
sealed interface ConflictEvent {

    /** 拿本地 / 远端 / 基线三端条目逐 key 判定；nowMs 口径入参。 */
    data class Judge(
        val local: List<ConflictEntry>,
        val remote: List<ConflictEntry>,
        val baseline: List<ConflictEntry>,
        val nowMs: Long,
    ) : ConflictEvent

    data class Fail(val reason: String) : ConflictEvent

    data object Reset : ConflictEvent
}

/** 本包内收口标记：最近一条事件的处置结果。 */
enum class ConflictMark { PLAIN, CONFLICT, LOCAL_FRESH, REMOTE_FRESH, CLEAN, INVALID, EMPTY, FAILED }

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class ConflictStage { Ready, Degraded, Empty, Failed }
