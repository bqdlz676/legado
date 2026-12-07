package io.legado.app.core.host.syncpull

/** 待合并条目（纯值对象，不触碰文件系统与网络）。 */
data class PullEntry(
    val key: String,
    val modifiedMs: Long,
    val payload: String,
)

/** 拉后合并快照（不可变，外部只读）。 */
data class PullState(
    val merged: Map<String, PullEntry>,
    val pendingMissing: List<String>,
    val mergedCount: Int,
)

/** 合并事件封闭集合：并入与补缺的规则收口在 [SyncpullHost]。 */
sealed interface PullEvent {

    /** 把远端条目并入本地；expectedKeys 为合并后应当齐备的 key 集合。 */
    data class Merge(
        val local: List<PullEntry>,
        val remote: List<PullEntry>,
        val expectedKeys: Set<String>,
        val nowMs: Long,
    ) : PullEvent

    data class Fail(val reason: String) : PullEvent

    data object Reset : PullEvent
}

/** 本包内收口标记：最近一条事件的处置结果。 */
enum class PullMark { PLAIN, LOCAL_WON, REMOTE_WON, ADDED, PENDING_MISSING, INVALID, EMPTY, FAILED }

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class PullStage { Ready, Degraded, Empty, Failed }
