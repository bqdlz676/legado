package io.legado.app.core.a2.syncx2

/** 合并结论：本地胜 / 远端胜 / 同戳平局按设备序 / 删除留痕 / 旧版本拒绝。 */
enum class MergeOutcome { LOCAL_WIN, REMOTE_WIN, TIE, DELETE_WINS, STALE_VERSION }

/**
 * 合并回执：当选条目、结论分档、tie/deleteWins/staleVersion 三路标记。
 * 不可变一帧：裁决依据与当选结果来自同一对条目，拆开读会出现标记与赢家错位。
 */
data class MergeResult(
    val winner: SyncItem,
    val outcome: MergeOutcome,
    val tie: Boolean,
    val deleteWins: Boolean,
    val staleVersion: Boolean,
)

/**
 * 同键两条目的冲突合并。
 *
 * 裁决顺序：先拦版本回灌；再看删除对修改（删除胜，留墓碑）；
 * 然后时间戳大者胜；时间戳相同标 tie，按设备序 rank 小者稳定当选。
 *
 * 为什么设备序作为平局兜底：同戳没有内容新旧可言，必须有一条确定性规则，
 * 否则两台设备各选各的，下次同步再冲突；rank 固定后结果可复现、可对账。
 */
object Merger {

    /**
     * @param localRank  本地设备在稳定序中的排位，越小越优先
     * @param remoteRank 远端设备在稳定序中的排位
     */
    fun merge(
        local: SyncItem,
        remote: SyncItem,
        localRank: Int,
        remoteRank: Int,
    ): MergeResult {
        if (remote.isStaleAgainst(local)) {
            return MergeResult(local, MergeOutcome.STALE_VERSION, tie = false, deleteWins = false, staleVersion = true)
        }
        if (local.deleted && !remote.deleted) {
            return MergeResult(local, MergeOutcome.DELETE_WINS, tie = false, deleteWins = true, staleVersion = false)
        }
        if (remote.deleted && !local.deleted) {
            return MergeResult(remote, MergeOutcome.DELETE_WINS, tie = false, deleteWins = true, staleVersion = false)
        }
        return when {
            remote.timestampMs > local.timestampMs ->
                MergeResult(remote, MergeOutcome.REMOTE_WIN, tie = false, deleteWins = false, staleVersion = false)
            remote.timestampMs < local.timestampMs ->
                MergeResult(local, MergeOutcome.LOCAL_WIN, tie = false, deleteWins = false, staleVersion = false)
            else -> {
                val winner = if (localRank <= remoteRank) local else remote
                MergeResult(winner, MergeOutcome.TIE, tie = true, deleteWins = false, staleVersion = false)
            }
        }
    }
}
