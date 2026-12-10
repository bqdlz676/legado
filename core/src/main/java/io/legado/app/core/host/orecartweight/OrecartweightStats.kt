package io.legado.app.core.host.orecartweight

/**
 * 权重聚合宿主：从排序总账中取榜首、总分合计、条均品位、条均体积、条均总分与前三段号。
 * 口径取舍：只统计排序成功的条目；无效总账回全零，避免空清单除零。
 */
class OrecartweightStats {

    /**
     * 汇总入口：遍历排序条目累加总分与体量均值，首条即榜首，前三段号按序截取。
     */
    fun summarize(rank: WeightRank): WeightStats {
        val items = rank.items
        if (!rank.isOk || items.isEmpty()) {
            return WeightStats(0, "", 0.0, 0.0, 0.0, 0.0, emptyList(), false)
        }

        var totalScore = 0.0
        var gradeSum = 0.0
        var volumeSum = 0.0
        for (item in items) {
            totalScore += item.score
            gradeSum += item.rawGrade
            volumeSum += item.rawVolume
        }

        // 条均以条目数为分母；此处条目数已由非空分支保证大于零
        val averageGrade = gradeSum / items.size
        val averageVolume = volumeSum / items.size
        val averageScore = totalScore / items.size
        val topId = items.first().segmentId
        // 前三段号：清单不足三条时按实际条数截取，不补占位号
        val topThree = items.take(3).map { it.segmentId }
        // 品位主导：榜首条目的品位占比过半，即其高分主要来自品位段
        val gradeDominated = items.first().gradeShare > 0.5

        return WeightStats(
            total = items.size,
            topSegmentId = topId,
            totalScore = totalScore,
            averageGrade = averageGrade,
            averageVolume = averageVolume,
            averageScore = averageScore,
            topThreeIds = topThree,
            gradeDominated = gradeDominated
        )
    }

    /**
     * 空清单兜底：与 summarize(无效总账) 等价，显式表达"无段可排序"。
     */
    fun empty(): WeightStats {
        return WeightStats(0, "", 0.0, 0.0, 0.0, 0.0, emptyList(), false)
    }

    /**
     * 榜首一句话：段号、所用方案与是否品位主导，供注记列表直接落一行。
     */
    fun summaryLine(rank: WeightRank, stats: WeightStats): String {
        if (!rank.isOk) return "无可排序矿段"
        val driver = if (stats.gradeDominated) "品位主导" else "体积主导"
        return "榜首 ${stats.topSegmentId}（${rank.scheme.label}，$driver）"
    }

    /**
     * 体量离散度：条均体积与最大体积之比，反映体积是否集中在少数段。
     * 最大体积为零时返回零，禁止除零。
     */
    fun volumeConcentration(rank: WeightRank): Double {
        val items = rank.items
        if (!rank.isOk || items.isEmpty()) return 0.0
        val maxVolume = items.maxOf { it.rawVolume }
        if (maxVolume <= 0.0) return 0.0
        return (items.sumOf { it.rawVolume } / items.size) / maxVolume
    }

    /**
     * 前三段号一行文字：顿号连接；空清单返回空串，供注记列表直接展示。
     */
    fun topThreeText(stats: WeightStats): String {
        return stats.topThreeIds.joinToString("、")
    }

    /**
     * 条目是否多于三条：决定前三清单是否已截断，供注记页提示"另有若干条"。
     */
    fun hasMoreThanThree(stats: WeightStats): Boolean {
        return stats.total > 3
    }

    /**
     * 条均品位一行文字：保留两位小数；无条目时返回"无品位数据"。
     */
    fun gradeAverageText(stats: WeightStats): String {
        if (stats.total <= 0) return "无品位数据"
        return "条均品位 %.2f".format(stats.averageGrade)
    }
}
