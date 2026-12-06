package io.legado.app.core.sync.delta.changeset

/**
 * 变更集归并策略（纯 JVM 内核，零状态、零平台依赖）。
 *
 * 归并口径：
 * 1. 按 [EntityChange.entityId] 聚合本地 / 远端两侧变更；
 * 2. 同一实体在同侧的多条变更折叠为最终态（同刻定序：updatedAt 晚者胜，再按 version 高者胜，
 *    再按列表后出现者胜，保证同一输入两次调用结果一致，不依赖集合遍历顺序）；
 * 3. 删除优先于修改：跨侧比较时任一侧为 Delete，最终态即 Delete，不被另一侧的 Upsert 覆盖；
 * 4. 归并全过程留痕计数（折叠条数、删除胜出条数、单边采纳条数、拒绝条数）。
 *
 * 边界口径：两侧均为空走 [ChangeSetMergeResult.NoData]；entityId 空白或 updatedAt <= 0 的
 * 变更拒绝入并，计入 rejectedCount 并留痕，不静默丢弃、不造空实体兜底。
 */
object ChangeSetMerger {

    /**
     * 归并本地与远端两侧变更集（双端主入口）。
     *
     * @param local 本机变更列表；空列表表示本端无变更。
     * @param remote 对端变更列表；空列表表示对端无变更。
     * @return sealed 结果，见 [ChangeSetMergeResult] 各分支定义。
     */
    fun merge(
        local: List<EntityChange>,
        remote: List<EntityChange>,
    ): ChangeSetMergeResult {
        // 先做合法性清洗：非法标识 / 非法时间戳拒绝入并，避免污染后续折叠与留痕口径。
        val (cleanLocal, rejectedLocal) = sanitize(local)
        val (cleanRemote, rejectedRemote) = sanitize(remote)

        // 边界分支零：两侧清洗后均无有效变更，属于空数据态，显式返回而不是给空变更集。
        if (cleanLocal.isEmpty() && cleanRemote.isEmpty()) {
            return ChangeSetMergeResult.NoData(
                "本地与远端变更均为空或全部非法，无可归并对象",
            )
        }

        // 同侧折叠：每个实体只保留最终态一条；折叠条数 = 同侧同实体多出的变更数。
        val localFolded = foldSide(cleanLocal)
        val remoteFolded = foldSide(cleanRemote)
        val collapsedCount = countCollapsed(cleanLocal, localFolded) +
            countCollapsed(cleanRemote, remoteFolded)

        val notes = mutableListOf<ChangeNote>()
        val finalEntities = mutableListOf<EntityChange>()
        var deleteWinCount = 0
        var upsertWinCount = 0

        // 实体并集：先取本地全部实体，再补远端独有实体，定序按 entityId 字典序保证确定性。
        val entityIds = (localFolded.keys + remoteFolded.keys).toSortedSet()
        entityIds.forEach { entityId ->
            val l = localFolded[entityId]
            val r = remoteFolded[entityId]
            when {
                // 单边存在：直接采纳该侧，记单边留痕；不做跨侧版本比较。
                l == null -> {
                    finalEntities += r!!
                    notes += ChangeNote.SingleSideAdopted
                }
                r == null -> {
                    finalEntities += l
                    notes += ChangeNote.SingleSideAdopted
                }
                // 删除优先于修改：任一侧为 Delete，最终态即 Delete，载荷清空。
                l.kind == ChangeKind.Delete || r.kind == ChangeKind.Delete -> {
                    val winner = if (l.kind == ChangeKind.Delete) l else r
                    finalEntities += winner.copy(payload = null)
                    deleteWinCount++
                    notes += ChangeNote.DeleteWinsOverUpsert
                }
                // 双侧均为 Upsert：版本号高者胜；同号按来源优先（本地优先）兜底。
                else -> {
                    val winner = compareUpsert(l, r)
                    finalEntities += winner
                    upsertWinCount++
                    if (l.version == r.version) {
                        notes += ChangeNote.SameVersionTiebreak
                    }
                }
            }
        }

        val stats = ChangeStats(
            localInputCount = local.size,
            remoteInputCount = remote.size,
            rejectedCount = rejectedLocal + rejectedRemote,
            collapsedCount = collapsedCount,
            deleteWinCount = deleteWinCount,
            upsertWinCount = upsertWinCount,
            finalEntityCount = finalEntities.size,
        )
        return ChangeSetMergeResult.Merged(
            final = finalEntities.toList(),
            stats = stats,
            notes = notes.toList(),
            reason = "归并完成：${finalEntities.size} 个实体最终态，删除胜出 $deleteWinCount，" +
                "修改胜出 $upsertWinCount，折叠 $collapsedCount，拒绝 ${stats.rejectedCount}",
        )
    }

    // ---- 内部实现 ----

    /** 清洗非法变更：entityId 空白、updatedAt <= 0 视为非法，返回保留列表与拒绝条数。 */
    private fun sanitize(changes: List<EntityChange>): Pair<List<EntityChange>, Int> {
        val kept = mutableListOf<EntityChange>()
        var rejected = 0
        changes.forEach { change ->
            val invalid = change.entityId.isBlank() || change.updatedAt <= 0
            if (invalid) rejected++ else kept += change
        }
        return kept to rejected
    }

    /** 同侧折叠：按 entityId 聚合，每实体保留比较器下的最终态一条。 */
    private fun foldSide(changes: List<EntityChange>): Map<String, EntityChange> {
        val folded = linkedMapOf<String, EntityChange>()
        changes.forEach { change ->
            val prev = folded[change.entityId]
            folded[change.entityId] = if (prev == null) change else laterWins(prev, change)
        }
        return folded
    }

    /** 折叠比较：updatedAt 晚者胜；同刻 version 高者胜；仍并列后出现者胜（入参顺序即出现次序）。 */
    private fun laterWins(a: EntityChange, b: EntityChange): EntityChange {
        a.updatedAt.compareTo(b.updatedAt).let { if (it != 0) return if (it >= 0) a else b }
        a.version.compareTo(b.version).let { if (it != 0) return if (it >= 0) a else b }
        return b // 同刻同版本：后出现者覆盖先出现者，保证确定性
    }

    /** 折叠条数：同侧原始条数减去折叠后实体条数；仅当同实体有多条时计折叠。 */
    private fun countCollapsed(raw: List<EntityChange>, folded: Map<String, EntityChange>): Int =
        raw.size - folded.size

    /**
     * 双侧 Upsert 比较：version 高者胜；同号按来源优先——本地优先于远端（确定性兜底，
     * 不依赖远端响应次序）。
     */
    private fun compareUpsert(local: EntityChange, remote: EntityChange): EntityChange =
        when {
            local.version > remote.version -> local
            remote.version > local.version -> remote
            else -> local // 同号来源优先：本地胜
        }
}
