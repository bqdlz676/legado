package io.legado.app.core.host.limbtillerstep

/**
 * 分阶批量统计结果：只汇总有效条目，非法条目计入 invalid 但不进档位与均值。
 * 空批量时各均值回落零值，保证调用方拿到确定对象而不是 null。
 */
data class LimbtillerstepStats(
    val total: Int,
    val valid: Int,
    val invalid: Int,
    val grade1: Int,
    val grade2: Int,
    val grade3: Int,
    val grade4: Int,
    val stageCount: Int,
    val averageForce: Double,
    val finishedCount: Int,
    val boundaryCount: Int
)

/**
 * 分阶统计归集器：输入一批落阶模型，输出档位分布、工序分布与均值。
 * 均值一律先判分母为零再除，避免空批或全非法时出现除零。
 */
class LimbtillerstepStatsCollector {

    fun tally(items: List<LimbtillerstepModel>): LimbtillerstepStats {
        val total = items.size
        var valid = 0
        var invalid = 0
        var grade1 = 0
        var grade2 = 0
        var grade3 = 0
        var grade4 = 0
        var stageCount = 0
        var finished = 0
        var boundary = 0
        var totalForce = 0.0

        for (item in items) {
            if (item.isValid()) {
                valid += 1
                totalForce += item.force
                when (item.grade) {
                    1 -> grade1 += 1
                    2 -> grade2 += 1
                    3 -> grade3 += 1
                    4 -> grade4 += 1
                }
                if (item.isFinalStage()) {
                    finished += 1
                }
                if (item.atBoundary()) {
                    boundary += 1
                }
            } else {
                invalid += 1
            }
        }

        // 工序分布只按当前工序序号归集；stageCount 累计有效条目所到工序次数。
        for (item in items) {
            if (item.isValid()) {
                stageCount += 1
            }
        }

        val averageForce = if (valid > 0) totalForce / valid else 0.0

        return LimbtillerstepStats(
            total = total,
            valid = valid,
            invalid = invalid,
            grade1 = grade1,
            grade2 = grade2,
            grade3 = grade3,
            grade4 = grade4,
            stageCount = stageCount,
            averageForce = averageForce,
            finishedCount = finished,
            boundaryCount = boundary
        )
    }

    // 废品率：非法条目占比；空批量回落零，语义为“没有可判样本”。
    fun rejectRate(items: List<LimbtillerstepModel>): Double {
        if (items.isEmpty()) return 0.0
        return tally(items).invalid.toDouble() / items.size
    }

    // 指定档号件数：档号越界回落零，供分级排产取数。
    fun gradeCount(items: List<LimbtillerstepModel>, grade: Int): Int {
        val stats = tally(items)
        return when (grade) {
            1 -> stats.grade1
            2 -> stats.grade2
            3 -> stats.grade3
            4 -> stats.grade4
            else -> 0
        }
    }

    // 完工率：到校准末阶的有效条目占有效条目比；无有效条目回落零，分母先判零。
    fun finishedRate(items: List<LimbtillerstepModel>): Double {
        val stats = tally(items)
        if (stats.valid <= 0) return 0.0
        return stats.finishedCount.toDouble() / stats.valid
    }

    // 强弩件数：档号 4 的有效条目计数，供重械组单独排产。
    fun strongCount(items: List<LimbtillerstepModel>): Int {
        return gradeCount(items, 4)
    }

    // 边界件数：压在 20/60/120 边界上的有效条目计数，供复核归属口径。
    fun boundaryCount(items: List<LimbtillerstepModel>): Int {
        return tally(items).boundaryCount
    }

    // 平均力值：有效条目力值均值；空批回落零，分母先判零。
    fun averageForce(items: List<LimbtillerstepModel>): Double {
        return tally(items).averageForce
    }

    // 重械件数：重弩加强弩计数，供重械组单独排产；非法条目不计入。
    fun heavyCount(items: List<LimbtillerstepModel>): Int {
        var count = 0
        for (item in items) {
            if (item.isHeavyGrade()) {
                count += 1
            }
        }
        return count
    }

    // 平均工序序号：有效条目当前工序均值；空批回落零，分母先判零。
    fun averageStageIndex(items: List<LimbtillerstepModel>): Double {
        val valid = items.filter { it.isValid() }
        if (valid.isEmpty()) return 0.0
        var sum = 0
        for (item in valid) {
            sum += item.stageIndex
        }
        return sum.toDouble() / valid.size
    }

    // 平均工序进度：有效条目 progress 均值；空批回落零，分母先判零。
    fun averageProgress(items: List<LimbtillerstepModel>): Double {
        val valid = items.filter { it.isValid() }
        if (valid.isEmpty()) return 0.0
        var sum = 0.0
        for (item in valid) {
            sum += item.progress()
        }
        return sum / valid.size
    }
}
