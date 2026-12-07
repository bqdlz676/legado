package io.legado.app.core.host.koiweight

import kotlin.math.abs

/**
 * 榜单汇总统计宿主：从排序结果提取总量、均分与榜首，供概览面板使用。
 * 为什么只从榜单条目汇总：贡献分解已在 Host 完成，Stats 不再重复归一化，避免两套口径漂移。
 * 适用条件：榜单来自同一 KoiWeightHost；空榜单返回零值对象，不抛异常。
 */
class KoiWeightStats {

    /** 主入口：汇总 TopK 内条目的个体数、轨迹长度、平均分与榜首群组。 */
    fun summarize(rank: WeightRank): WeightStats {
        // 空榜单回零值对象，榜首兜底空串；适用条件：排序失败或 TopK 截成空。
        if (rank.topK.isEmpty()) {
            return WeightStats(0, 0.0, 0.0, "", rank.mode, WeightCode.EMPTY)
        }
        val totalMembers = rank.topK.sumOf { it.memberCount }
        val totalLength = rank.topK.sumOf { it.trackLength }
        val averageScore = rank.topK.map { it.score }.average()
        val topGroup = rank.topK.first().groupId
        return WeightStats(totalMembers, totalLength, averageScore, topGroup, rank.mode, WeightCode.OK)
    }

    /** 榜单是否为空：空榜单所有派生指标都按零态处理，展示层先查这里。 */
    fun isEmpty(stats: WeightStats): Boolean = stats.totalMembers == 0 && stats.topGroup.isEmpty()

    /** 平均得分是否达标：均分高于阈值视为整体活跃；阈值由业务场景调整。 */
    fun isActive(stats: WeightStats, threshold: Double = 0.3): Boolean =
        stats.averageScore >= threshold

    /** 轨迹长度是否占主导：总长度除以总成员数得到人均轨迹，供规模分层参考。 */
    fun lengthPerMember(stats: WeightStats): Double {
        if (stats.totalMembers == 0) {
            return 0.0
        }
        return stats.totalLength / stats.totalMembers
    }

    /** 两套模式得分差：用于对照偏数与偏长结论是否一致，差越大说明口径越敏感。 */
    fun modeScoreDelta(countRank: WeightRank, lengthRank: WeightRank): Double {
        val countTop = countRank.topK.firstOrNull()?.score ?: 0.0
        val lengthTop = lengthRank.topK.firstOrNull()?.score ?: 0.0
        return abs(countTop - lengthTop)
    }

    /** 个体数总量占比表：各群组成员数除以总量；总量为 0 时返回空表。 */
    fun memberShareTable(stats: WeightStats, rank: WeightRank): Map<String, Double> {
        if (stats.totalMembers == 0) {
            return emptyMap()
        }
        return rank.topK.associate { it.groupId to it.memberCount.toDouble() / stats.totalMembers }
    }

    /** 轨迹长度总量占比表：与成员占比表互为两套分解口径，互不混用。 */
    fun lengthShareTable(stats: WeightStats, rank: WeightRank): Map<String, Double> {
        if (stats.totalLength == 0.0) {
            return emptyMap()
        }
        return rank.topK.associate { it.groupId to it.trackLength / stats.totalLength }
    }

    /** 榜首人均轨迹：榜首长度除以榜首成员数；成员数为 0 时回 0。 */
    fun topLengthPerMember(rank: WeightRank): Double {
        val top = rank.topK.firstOrNull() ?: return 0.0
        if (top.memberCount == 0) {
            return 0.0
        }
        return top.trackLength / top.memberCount
    }

    /** 两套模式榜首是否一致：一致说明排序结论对权重口径不敏感。 */
    fun leadersAgree(countRank: WeightRank, lengthRank: WeightRank): Boolean =
        topGroupIdSafe(countRank) == topGroupIdSafe(lengthRank)

    /** 榜首标识安全取值：空榜回空串，避免两套模式对照时取到 null。 */
    private fun topGroupIdSafe(rank: WeightRank): String = rank.topK.firstOrNull()?.groupId ?: ""

    /** 榜单规模：TopK 条目数只读封装，供面板显示上榜条数。 */
    fun listedCount(rank: WeightRank): Int = rank.topK.size

    /** 人均成员规模：总成员数除以上榜条数；无条目回 0。 */
    fun averageMembersPerGroup(rank: WeightRank): Double {
        if (rank.topK.isEmpty()) {
            return 0.0
        }
        return rank.topK.sumOf { it.memberCount }.toDouble() / rank.topK.size
    }

    /** 人均轨迹长度：总长度除以上榜条数；无条目回 0。 */
    fun averageLengthPerGroup(rank: WeightRank): Double {
        if (rank.topK.isEmpty()) {
            return 0.0
        }
        return rank.topK.sumOf { it.trackLength } / rank.topK.size
    }

    /** 集中度：榜首得分占全量得分之和；全量得分为 0 时回 0，避免除零。 */
    fun concentration(rank: WeightRank): Double {
        val total = rank.topK.sumOf { it.score }
        if (total <= 0.0) {
            return 0.0
        }
        return (rank.topK.firstOrNull()?.score ?: 0.0) / total
    }

    /** 榜单是否有头部群组：集中度高于阈值视为头部突出；阈值默认 0.4。 */
    fun hasLeader(rank: WeightRank, threshold: Double = 0.4): Boolean =
        concentration(rank) >= threshold

    /** 榜单是否有上榜条目：条数非空即有内容，概览层先查这里再渲染。 */
    fun hasEntries(rank: WeightRank): Boolean = rank.topK.isNotEmpty()

    /** 榜单规模分层：按上榜条数返回稀/中/密三档标签，供面板分组展示。 */
    fun scaleLabel(rank: WeightRank): String {
        val n = listedCount(rank)
        return when {
            n <= 1 -> "稀疏"
            n <= 5 -> "适中"
            else -> "密集"
        }
    }
}
