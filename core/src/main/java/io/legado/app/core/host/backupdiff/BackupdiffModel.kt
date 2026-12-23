package io.legado.app.core.host.backupdiff

/** 备份与本地差异模型：纯 JVM 纯数据，新旧时刻均为 Long 入参，不引 java.time。 */

/** 差异三类：Added 本地无此条；Overwritten 备份较新将覆盖；Kept 保留本地不覆盖。 */
enum class DiffKind {

    Added,
    Overwritten,
    Kept,
}

/** 差异条目：backupMs 为备份侧时刻，localMs 为本地侧时刻；0 表示该侧无此条。 */
data class DiffEntry(
    val id: String,
    val name: String,
    val backupMs: Long,
    val localMs: Long,
)

/** 差异快照：三类清单、本地较新冲突 id 清单、条目总数。 */
data class DiffSnapshot(
    val added: List<DiffEntry>,
    val overwritten: List<DiffEntry>,
    val kept: List<DiffEntry>,
    val conflictIds: List<String>,
    val total: Int,
)

/** 宿主四态：Ready 比对干净；Degraded 含被跳过的非法条目；Empty 无源；Failed 全部非法。 */
sealed interface DiffStage {

    data object Ready : DiffStage

    data object Degraded : DiffStage

    data object Empty : DiffStage

    data object Failed : DiffStage
}

/** 判定标记：Ok 干净；Degraded 跳过非法；Invalid 全非法；EmptySource 无源。 */
enum class DiffMark {

    Ok,
    Degraded,
    Invalid,
    EmptySource,
}

/** 状态机输入事件封闭集合；nowMs 为比对时刻入参，宿主不自取时钟。 */
sealed interface DiffEvent {

    /** 源差异条目就绪，替换内部全量。 */
    data class DataReady(
        val entries: List<DiffEntry>,
    ) : DiffEvent

    /** 按当前源条目比对；nowMs 仅作时刻留痕，不参与新旧口径。 */
    data class Compare(
        val nowMs: Long,
    ) : DiffEvent

    /** 复位：清空条目与快照。 */
    data object Reset : DiffEvent
}

/** 比对回执：当前快照 + 判定标记 + 可读原因；无原因给空串。 */
data class DiffResult(
    val snapshot: DiffSnapshot,
    val mark: DiffMark,
    val reason: String,
)
