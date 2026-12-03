package io.legado.app.ui.webdav

import kotlin.math.abs

/**
 * WebDAV 同步冲突三方判定器（纯 JVM 对象，零平台依赖，可直接跑单测）。
 *
 * 〔判定序 · 前序命中即拒绝，不再后移相位〕
 *  1. 基线不存在 → [SyncConflictState.MissingBaseline]：无参照不做三方比对；
 *  2. 存在侧时刻 ≤ 0（本地 → 远端 → 基线顺序）→ [SyncConflictState.InvalidTimestamp]；
 *  3. 两侧相对基线的分叉分别算出后，按存在性与分叉矩阵落确定序 / 冲突态：
 *     - 两侧均未改 → [SyncConflictState.UpToDate]；
 *     - 仅本地分叉 → [SyncConflictState.LocalModified] 或 [SyncConflictState.LocalDeletedRemoteKept]；
 *     - 仅远端分叉 → [SyncConflictState.RemoteModified] 或 [SyncConflictState.RemoteDeletedLocalKept]；
 *     - 两侧皆分叉：皆删 → [SyncConflictState.BothDeleted]；一侧删一侧改 →
 *       [SyncConflictState.EditDeleteConflict]；皆在 → [SyncConflictState.BothModified]。
 *
 * 〔纯度承诺〕时间与基线均由入参传入：本件不读系统时钟、不起线程、不碰网络、不读写存储；
 * 不就地改动入参；同一输入两次调用结论逐项一致。容差取默认值
 * [SyncConflictLimits.CLOCK_SKEW_TOLERANCE_MS]，也可由调用方显式注入；注入值须 ≥ 0。
 */
object SyncConflictJudger {

    /**
     * 对单个条目做三方冲突判定。
     *
     * @param local 本地侧镜像；不存在表示本地已删
     * @param remote 远端侧镜像；不存在表示远端已删
     * @param baseline 上次同步留存的基线快照；缺失时整单拒绝，不做新条目兜底
     * @param toleranceMs 时钟偏差容忍带（ms，含边界）；默认取 [SyncConflictLimits.CLOCK_SKEW_TOLERANCE_MS]
     * @return sealed 结论族；穷尽分支取值，禁 `null`
     */
    fun judge(
        local: SyncEndpoint,
        remote: SyncEndpoint,
        baseline: SyncEndpoint,
        toleranceMs: Long = SyncConflictLimits.CLOCK_SKEW_TOLERANCE_MS,
    ): SyncConflictState {
        if (!baseline.exists) {
            return SyncConflictState.MissingBaseline
        }
        invalidTimestamp(local, SyncRejectSide.LOCAL)?.let { return it }
        invalidTimestamp(remote, SyncRejectSide.REMOTE)?.let { return it }
        invalidTimestamp(baseline, SyncRejectSide.BASELINE)?.let { return it }

        val localDiverged = diverged(local, baseline, toleranceMs)
        val remoteDiverged = diverged(remote, baseline, toleranceMs)

        return when {
            !localDiverged && !remoteDiverged ->
                SyncConflictState.UpToDate(local.modifiedAt, remote.modifiedAt)

            localDiverged && !remoteDiverged -> when {
                !local.exists ->
                    SyncConflictState.LocalDeletedRemoteKept(remote.modifiedAt)
                else ->
                    SyncConflictState.LocalModified(local.modifiedAt, remote.modifiedAt)
            }

            !localDiverged && remoteDiverged -> when {
                !remote.exists ->
                    SyncConflictState.RemoteDeletedLocalKept(local.modifiedAt)
                else ->
                    SyncConflictState.RemoteModified(local.modifiedAt, remote.modifiedAt)
            }

            else -> when {
                !local.exists && !remote.exists ->
                    SyncConflictState.BothDeleted

                !local.exists ->
                    SyncConflictState.EditDeleteConflict(
                        deletedSide = SyncRejectSide.LOCAL,
                        modifiedSide = SyncRejectSide.REMOTE,
                        modifiedAt = remote.modifiedAt,
                    )

                !remote.exists ->
                    SyncConflictState.EditDeleteConflict(
                        deletedSide = SyncRejectSide.REMOTE,
                        modifiedSide = SyncRejectSide.LOCAL,
                        modifiedAt = local.modifiedAt,
                    )

                else -> {
                    val gap = abs(local.modifiedAt - remote.modifiedAt)
                    SyncConflictState.BothModified(
                        localAt = local.modifiedAt,
                        remoteAt = remote.modifiedAt,
                        localRemoteGapMs = gap,
                        withinBand = gap <= toleranceMs,
                    )
                }
            }
        }
    }

    /**
     * 存在侧时刻非法（≤ 0）时返回拒绝态；缺失侧不校验时刻（时刻为 0 哨兵属合法删除镜像）。
     */
    private fun invalidTimestamp(
        endpoint: SyncEndpoint,
        side: SyncRejectSide,
    ): SyncConflictState.InvalidTimestamp? {
        if (endpoint.exists && endpoint.modifiedAt <= 0) {
            return SyncConflictState.InvalidTimestamp(side, endpoint.modifiedAt)
        }
        return null
    }

    /**
     * 一侧相对基线是否分叉：存在性不一致，或同在而时刻差超出容忍带；同在且都缺失视为未分叉。
     */
    private fun diverged(
        side: SyncEndpoint,
        baseline: SyncEndpoint,
        toleranceMs: Long,
    ): Boolean {
        if (side.exists != baseline.exists) return true
        if (!side.exists) return false
        return abs(side.modifiedAt - baseline.modifiedAt) > toleranceMs
    }
}
