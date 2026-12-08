package io.legado.app.core.host.drumheadweight

/**
 * 舞队排序统计层：对一份 [DrumheadWeightResult] 做领头人、分差、均分与贡献占比汇总。
 * 口径：只统计已排名行；非法成员不计入均分。空结果返回全零确定对象。
 */
class DrumheadWeightStats {

    /** 汇总结果。 */
    data class Summary(
        val rankedCount: Int,
        val invalidCount: Int,
        val leaderId: String?,
        val topScore: Double,
        val spread: Double,
        val averageTotal: Double,
        val beatShare: Double,
        val syncShare: Double
    ) {
        /** 空排名判定。 */
        val isEmpty: Boolean get() = rankedCount == 0
    }

    /** 汇总入口：单遍扫描累加总分、拍数部分与整齐部分。 */
    fun summarize(result: DrumheadWeightResult): Summary {
        val rows = result.all
        if (rows.isEmpty()) {
            return Summary(0, result.invalidIds.size, null, 0.0, 0.0, 0.0, 0.0, 0.0)
        }
        var totalSum = 0.0
        var beatSum = 0.0
        var syncSum = 0.0
        var max = rows.first().total
        var min = rows.first().total
        for (row in rows) {
            totalSum += row.total
            beatSum += row.beatPart
            syncSum += row.syncPart
            if (row.total > max) max = row.total
            if (row.total < min) min = row.total
        }
        val beatShare = if (totalSum <= 0.0) 0.0 else beatSum / totalSum
        val syncShare = if (totalSum <= 0.0) 0.0 else syncSum / totalSum
        return Summary(
            rankedCount = rows.size,
            invalidCount = result.invalidIds.size,
            leaderId = rows.first().id,
            topScore = max,
            spread = max - min,
            averageTotal = totalSum / rows.size,
            beatShare = beatShare,
            syncShare = syncShare
        )
    }

    /** 领头人编号：空排名返回 null，界面据此区分「无人上榜」与「榜首为空串」。 */
    fun leaderOf(result: DrumheadWeightResult): String? =
        result.all.firstOrNull()?.id

    /** 首尾分差：衡量队头与队尾拉开的距离；分差大说明梯队分化明显，小则成员水平接近。 */
    fun spreadOf(result: DrumheadWeightResult): Double {
        if (result.all.isEmpty()) return 0.0
        val scores = result.all.map { it.total }
        return (scores.maxOrNull() ?: 0.0) - (scores.minOrNull() ?: 0.0)
    }

    /** 人均总分：空队列记 0；均值只取已排名行，非法成员不参与摊薄。 */
    fun averageOf(result: DrumheadWeightResult): Double {
        if (result.all.isEmpty()) return 0.0
        return result.all.map { it.total }.average()
    }

    /** 两方案名次对照：返回编号 → 两套名次，供观察权重切换带来的位次变化。 */
    fun compareSchemes(
        beat: DrumheadWeightResult,
        sync: DrumheadWeightResult
    ): Map<String, Pair<Int?, Int?>> {
        val beatRank = beat.all.associate { it.id to it.rank }
        val syncRank = sync.all.associate { it.id to it.rank }
        val ids = (beatRank.keys + syncRank.keys)
        return ids.associateWith { id -> beatRank[id] to syncRank[id] }
    }

    /** 位次上升人数：整齐方案相对拍数方案名次变小（数值更靠前）的成员数。 */
    fun climbers(
        beat: DrumheadWeightResult,
        sync: DrumheadWeightResult
    ): Int {
        val diff = compareSchemes(beat, sync)
        return diff.values.count { (b, s) -> b != null && s != null && s < b }
    }

    /** 人均拍数部分：空排名记 0。 */
    fun averageBeatPart(result: DrumheadWeightResult): Double {
        if (result.all.isEmpty()) return 0.0
        return result.all.map { it.beatPart }.average()
    }

    /** 人均整齐部分：空排名记 0。 */
    fun averageSyncPart(result: DrumheadWeightResult): Double {
        if (result.all.isEmpty()) return 0.0
        return result.all.map { it.syncPart }.average()
    }

    /** 总分档位：按综合得分判断成员所处梯队；档界写死在此函数，便于测试等值归属。 */
    fun scoreBand(total: Double): String = when {
        total <= 0.0 -> "未得分"
        total < 0.35 -> "跟随档"
        total < 0.65 -> "中坚档"
        else -> "领头档"
    }

    /** 榜单切片：取前 k 名；k 超人数时返回全量、负数返回空表，边界口径与 Host TopK 一致。 */
    fun sliceTop(result: DrumheadWeightResult, k: Int): List<DrumheadWeightRank> {
        if (k <= 0) return emptyList()
        return result.all.take(k)
    }

    /** 贡献占比档位：供界面判断本队是“靠完成量”还是“靠整齐度”见长。 */
    fun shareLabel(beatShare: Double): String = when {
        beatShare <= 0.0 -> "无拍数贡献"
        beatShare < 0.4 -> "整齐见长"
        beatShare <= 0.6 -> "双项均衡"
        else -> "拍数见长"
    }
}
