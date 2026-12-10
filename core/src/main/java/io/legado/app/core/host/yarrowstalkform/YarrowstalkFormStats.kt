package io.legado.app.core.host.yarrowstalkform

/**
 * 蓍策成卦（form）的统计层：把 Host 产出的明细汇总成可比的比率与分布。
 * 为什么比率在统计层算：Host 只负责逐条校验与归类，跨条目的占比属于二次汇总，
 * 分开后 Host 可单测归类正确性，Stats 可单测比率口径，互不耦合。
 * 适用条件：入参为任意 FormOutcome；错误态也能汇总出全零结果，不抛异常。
 */
class YarrowstalkFormStats {

    /** 汇总结果：四类爻象计数、老阳老阴比率与得数分布。 */
    data class FormStats(
        /** 变次总数，即归奇记录条数。 */
        val totalChanges: Int,

        /** 老阳爻数。 */
        val oldYang: Int,

        /** 老阴爻数。 */
        val oldYin: Int,

        /** 少阳爻数。 */
        val youngYang: Int,

        /** 少阴爻数。 */
        val youngYin: Int,

        /** 无法归入六七八九的爻数。 */
        val unknown: Int,

        /** 老阳占全部爻的比率，无爻时为零。 */
        val oldYangRatio: Double,

        /** 老阴占全部爻的比率，无爻时为零。 */
        val oldYinRatio: Double,

        /** 少阳占全部爻的比率，无爻时为零。 */
        val youngYangRatio: Double,

        /** 少阴占全部爻的比率，无爻时为零。 */
        val youngYinRatio: Double,

        /** 逐变归奇余数的平均值，无变次时为零。 */
        val averageRemainder: Double,

        /** 逐变归奇余数的最大值，无变次时为零。 */
        val maxRemainder: Int,

        /** 逐变归奇余数的最小值，无变次时为零。 */
        val minRemainder: Int,

        /** 得数到爻数的分布表。 */
        val distributionSummary: Map<Int, Int>
    )

    /** 由 Host 出参汇总；错误态下明细为空，各项归零，比率分母按零处理。 */
    fun summarize(outcome: FormOutcome): FormStats {
        val yaoList = outcome.yaoList
        val totalYao = yaoList.size
        val oldYang = yaoList.count { it.kind == YaoKind.OLD_YANG }
        val oldYin = yaoList.count { it.kind == YaoKind.OLD_YIN }
        val youngYang = yaoList.count { it.kind == YaoKind.YOUNG_YANG }
        val youngYin = yaoList.count { it.kind == YaoKind.YOUNG_YIN }
        val unknown = yaoList.count { it.kind == YaoKind.UNKNOWN }

        val remainders = outcome.perChangeRemainders

        return FormStats(
            totalChanges = remainders.size,
            oldYang = oldYang,
            oldYin = oldYin,
            youngYang = youngYang,
            youngYin = youngYin,
            unknown = unknown,
            oldYangRatio = ratio(oldYang, totalYao),
            oldYinRatio = ratio(oldYin, totalYao),
            youngYangRatio = ratio(youngYang, totalYao),
            youngYinRatio = ratio(youngYin, totalYao),
            averageRemainder = if (remainders.isEmpty()) 0.0 else remainders.average(),
            maxRemainder = remainders.maxOrNull() ?: 0,
            minRemainder = remainders.minOrNull() ?: 0,
            distributionSummary = outcome.yaoDistribution
        )
    }

    /**
     * 老阴老阳合计占比是否过半：仅作古籍文本分布观察，不引申为占断结论。
     * 适用条件：统计已有爻明细；无爻时返回 false，避免空样本下误判。
     */
    fun isOldYaoDominant(stats: FormStats): Boolean {
        val total = stats.oldYang + stats.oldYin + stats.youngYang + stats.youngYin + stats.unknown
        if (total == 0) return false
        return (stats.oldYang + stats.oldYin) * 2 >= total
    }

    /** 校验汇总口径自洽：四类加未知必须等于爻总数，不等说明归类有漏。 */
    fun isCountConsistent(stats: FormStats): Boolean {
        val sum = stats.oldYang + stats.oldYin + stats.youngYang + stats.youngYin + stats.unknown
        val distributed = stats.distributionSummary.values.sum()
        return sum == distributed
    }

    /** 归奇余数跨度：最大减最小，无变次时为零，用于观察变次离散程度。 */
    fun remainderSpread(stats: FormStats): Int {
        if (stats.totalChanges == 0) return 0
        return stats.maxRemainder - stats.minRemainder
    }

    /** 四类爻象加未知的总数校验：与分布表互为印证，任一不一致即归类有漏。 */
    fun detailedKindList(stats: FormStats): List<Pair<YaoKind, Int>> {
        return listOf(
            YaoKind.OLD_YANG to stats.oldYang,
            YaoKind.OLD_YIN to stats.oldYin,
            YaoKind.YOUNG_YANG to stats.youngYang,
            YaoKind.YOUNG_YIN to stats.youngYin,
            YaoKind.UNKNOWN to stats.unknown
        )
    }

    /** 安全比率：分母为零时返回零，防止除零崩溃，空样本按零口径交代。 */
    private fun ratio(part: Int, whole: Int): Double {
        if (whole <= 0) return 0.0
        return part.toDouble() / whole
    }
}
