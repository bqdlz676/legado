package io.legado.app.core.peoplegraph.cluster

/**
 * 聚团回执（不可变视图）。
 *
 * @param cores 剔除空簇后的簇清单。
 * @param droppedEmpty 迭代后被剔除的空簇数（种子簇数 − 留存簇数）。
 * @param totalMembers 入参成员总数。
 * @param tracedAt 调用方带入的时刻（毫秒）；本包不读系统钟。
 */
data class ClusterResult(
    val cores: List<ClusterCore>,
    val droppedEmpty: Int,
    val totalMembers: Int,
    val tracedAt: Long,
)

/**
 * 阵营聚团封闭结论三态：
 * - [Clustered] 聚团完成；[result] 带簇心回执与空簇剔除计数。
 * - [Empty] 入参无成员：空态结论带原因码，不崩、不产空团伪装成正常结果。
 * - [Unacceptable] 存在非法成员（空白标识／阵营、负权重、NaN 坐标），列坏标识交上层修数据。
 */
sealed class ClusterVerdict {

    /** 聚团成功。 */
    data class Clustered(val result: ClusterResult) : ClusterVerdict()

    /** 空态：[reason] 说明缺哪类入参。 */
    data class Empty(val reason: String) : ClusterVerdict()

    /** 不可受理：[badMemberIds] 为坏成员标识清单。 */
    data class Unacceptable(val reason: String, val badMemberIds: List<String>) : ClusterVerdict()
}

/**
 * 阵营聚团入口：校验 → 种子分组 → 固定次数簇心迭代 → 空簇剔除。
 *
 * 纯函数：不联网、不读存储、不读时钟、不取随机；同入参两次调用结论逐字段一致。
 */
object ClusterProcessor {

    /**
     * 聚团主入口。
     *
     * @param members 成员快照清单。
     * @param iterations 簇心迭代轮次上限；<=0 回落默认值（理由见 [ClusterRule.DEFAULT_ITERATIONS]）。
     * @param nowMs 调用方带入的时刻（毫秒），只写进回执；本件内部不取系统钟。
     */
    fun cluster(
        members: List<ClusterMember>,
        iterations: Int = ClusterRule.DEFAULT_ITERATIONS,
        nowMs: Long,
    ): ClusterVerdict {
        if (members.isEmpty()) {
            return ClusterVerdict.Empty("${ClusterRule.EMPTY_NO_MEMBER}：入参无成员，聚团为空态")
        }

        val bad = members.filter { isInvalid(it) }
            .map { it.memberId.trim().ifEmpty { "<空白memberId>" } }
        if (bad.isNotEmpty()) {
            return ClusterVerdict.Unacceptable("存在非法成员：空白标识／阵营、负权重或 NaN 坐标", bad)
        }

        val seedFactions = members.map { ClusterRule.factionKey(it.faction) }.distinct().size
        val cores = ClusterCentroid.refine(members, iterations)
        // 空簇剔除计数：种子簇数减去留存簇数；负差钳零（防御性口径）。
        val droppedEmpty = (seedFactions - cores.size).coerceAtLeast(0)

        return ClusterVerdict.Clustered(
            ClusterResult(cores = cores, droppedEmpty = droppedEmpty, totalMembers = members.size, tracedAt = nowMs),
        )
    }

    /** 非法判定：空白标识／阵营、负权重、NaN 坐标；任一命中即坏成员。 */
    private fun isInvalid(member: ClusterMember): Boolean =
        member.memberId.trim().isEmpty() || member.faction.trim().isEmpty() ||
            member.weight < 0 || member.x.isNaN() || member.y.isNaN()
}
