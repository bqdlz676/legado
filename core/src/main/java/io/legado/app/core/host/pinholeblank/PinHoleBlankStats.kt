package io.legado.app.core.host.pinholeblank

/**
 * 兜底批量统计：汇总六种兜底档的命中分布与回退覆盖率。
 *
 * 为什么按固定档序铺键：料单排查要逐档清点残缺来源，
 * 空档也显示 0，避免误以为该档从未出现。
 * 适用条件：入参列表可为空；空列表返回零值统计，不抛异常。
 */
data class PinHoleBlankStats(
    val totalCount: Int,            // 条目总数
    val recoveredCount: Int,        // 命中兜底的条数
    val validCount: Int,            // 未兜底的有效条数
    val totalRecoveredVolume: Double, // 回退形制估算腔容积合计
    val averageRecoveredDepth: Double, // 兜底条目平均回退腹深
    val caseTally: Map<Int, Int>    // 档位码 → 命中条数，按六档固定次序
) {
    /** 兜底覆盖率：0–1；无条目时为 0，避免除零。 */
    val recoveryRatio: Double
        get() = if (totalCount == 0) 0.0 else recoveredCount.toDouble() / totalCount
}

/**
 * 统计装配器：一次遍历完成计数与分档分布。
 */
object PinHoleBlankStatsBuilder {

    /**
     * 汇总一批兜底注记。
     * 有效条目不计入任何兜底档，只进 validCount，保证档位合计与兜底数相等。
     */
    fun build(items: List<PinHoleBlankModel>): PinHoleBlankStats {
        var recovered = 0
        var valid = 0
        var sumVolume = 0.0
        var sumDepth = 0.0
        val tally = LinkedHashMap<Int, Int>()

        // 六档先铺零值键，分布顺序与 Host.blankCases 保持一致。
        for (code in PinHoleBlankHost.blankCases()) {
            tally[code] = 0
        }

        for (item in items) {
            if (item.isRecovered) {
                recovered += 1
                sumVolume += item.recoveredVolume
                sumDepth += item.recoveredDepth
                tally[item.caseCode] = (tally[item.caseCode] ?: 0) + 1
            } else {
                valid += 1
            }
        }

        val averageDepth = if (recovered == 0) 0.0 else sumDepth / recovered
        return PinHoleBlankStats(
            totalCount = items.size,
            recoveredCount = recovered,
            validCount = valid,
            totalRecoveredVolume = sumVolume,
            averageRecoveredDepth = averageDepth,
            caseTally = tally
        )
    }

    /** 某档位命中条数；档位未知返回 0。 */
    fun countOf(stats: PinHoleBlankStats, caseCode: Int): Int =
        stats.caseTally[caseCode] ?: 0

    /** 回退口径合计：用于核对兜底排产共用了多少中性釜身。 */
    fun totalRecoveredMouth(items: List<PinHoleBlankModel>): Double =
        items.sumOf { it.recoveredMouth }

    /** 非有限原始条目数：与全 NaN 档计数对照，排查抄录缺值比例。 */
    fun countNonFinite(items: List<PinHoleBlankModel>): Int =
        items.count { !it.originalFinite }

    /** 含零尺寸条目数：空身与零口径档合计，供缺值料单排查。 */
    fun countZeroDimension(items: List<PinHoleBlankModel>): Int =
        items.count { it.hasZeroDimension }

    /** 整段默认回退条目数：全部取中性釜身的件数，供优先排产对照。 */
    fun countDefaultRecovered(items: List<PinHoleBlankModel>): Int =
        items.count { PinHoleBlankHost.isDefaultRecovered(it) }
}
