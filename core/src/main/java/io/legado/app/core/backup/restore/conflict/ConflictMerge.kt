package io.legado.app.core.backup.restore.conflict

/**
 * 单字段两侧取值快照（不可变）。
 *
 * @param local 本地取值；null 表示本地无此字段。
 * @param remote 远端取值；null 表示远端无此字段。
 * @param localAtMs 本地更新时刻（毫秒，入参注入）。
 * @param remoteAtMs 远端更新时刻（毫秒，入参注入）。
 */
data class FieldValue(
    val local: String?,
    val remote: String?,
    val localAtMs: Long,
    val remoteAtMs: Long,
)

/**
 * 字段级合并结果（不可变）。
 *
 * @property merged 字段名 → 采纳取值；空 map 表示无字段可合并。
 * @property conflicts 发生双边分歧、经裁决取值的字段名清单（保持入表顺序）。
 * @property winnerByField 冲突字段 → 胜出来源，供说明层取措辞。
 */
data class MergeResult(
    val merged: Map<String, String>,
    val conflicts: List<String>,
    val winnerByField: Map<String, PickSource>,
) {
    /** 冲突字段数。 */
    fun conflictCount(): Int = conflicts.size
}

/**
 * 字段级合并：未冲突字段直接取在场侧；双边分歧字段按 [ConflictPick] 裁决，产出合并结果与冲突清单。
 */
object ConflictMerge {

    fun merge(fields: Map<String, FieldValue>): MergeResult {
        val merged = LinkedHashMap<String, String>()
        val conflicts = mutableListOf<String>()
        val winners = LinkedHashMap<String, PickSource>()

        fields.forEach { (name, field) ->
            val local = field.local
            val remote = field.remote
            val localPresent = !local.isNullOrBlank()
            val remotePresent = !remote.isNullOrBlank()

            when {
                !localPresent && remotePresent -> merged[name] = remote!!
                localPresent && !remotePresent -> merged[name] = local!!
                localPresent && remotePresent && local == remote -> merged[name] = local!!
                localPresent && remotePresent -> {
                    val localCandidate = PickCandidate(name, PickSource.LOCAL, field.localAtMs)
                    val remoteCandidate = PickCandidate(name, PickSource.REMOTE, field.remoteAtMs)
                    val winner = ConflictPick.winner(localCandidate, remoteCandidate)
                    merged[name] = if (winner.source == PickSource.LOCAL) local!! else remote!!
                    conflicts.add(name)
                    winners[name] = winner.source
                }
            }
        }
        return MergeResult(merged = merged, conflicts = conflicts, winnerByField = winners)
    }
}
