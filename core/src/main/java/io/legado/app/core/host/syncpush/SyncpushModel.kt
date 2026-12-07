package io.legado.app.core.host.syncpush

/** 待打包条目（纯值对象，不触碰文件系统与网络）。 */
data class PushEntry(
    val key: String,
    val modifiedMs: Long,
    val payload: String,
)

/** 推前打包快照（不可变，外部只读）。 */
data class PushState(
    val packed: Boolean,
    val pending: List<PushEntry>,
    val totalPending: Int,
    val alreadySynced: Int,
)

/** 打包事件封闭集合：筛条目的规则收口在 [SyncpushHost]。 */
sealed interface PushEvent {

    /** 按最后同步时刻筛出本地新增与改动；knownKeys 为上轮已同步过的 key 集合。 */
    data class Pack(
        val entries: List<PushEntry>,
        val knownKeys: Set<String>,
        val lastSyncedMs: Long,
        val nowMs: Long,
    ) : PushEvent

    data class Fail(val reason: String) : PushEvent

    data object Reset : PushEvent
}

/** 本包内收口标记：最近一条事件的处置结果。 */
enum class PushMark { PLAIN, NEW, CHANGED, INVALID, EMPTY, FAILED }

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class PushStage { Ready, Degraded, Empty, Failed }
