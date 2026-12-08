package io.legado.app.core.host.peaktierweight

/**
 * 架笔量·双权重排序注记（weight 包）。
 * 按"可架笔数"与"工时"双权重给架品排序，输出 TopK 与逐条贡献分解（笔位段占比、工时段占比）。
 * 两套权重方案可切：均衡 / 笔位优先。适用条件：归一化除零全部兜底，NaN 入参置零分，不抛异常。
 */

/** 权重方案：枚举内固化两套权重，切换只取枚举，不在调用方散写系数。 */
enum class PeaktierweightScheme(
    /** 笔位权重：可架笔数在总分中的占比。 */
    val capacityWeight: Double,
    /** 工时权重：工时效率在总分中的占比。 */
    val hourWeight: Double,
) {
    /** 均衡方案：笔位与工时各占一半，两因素同等看待。 */
    BALANCED(0.5, 0.5),

    /** 笔位优先方案：笔位占七成，工时占三成，优先挑能多架笔的架品。 */
    CAPACITY_FIRST(0.7, 0.3);

    /** 方案中文名：便于报告落档与日志回源。 */
    fun label(): String = when (this) {
        BALANCED -> "均衡"
        CAPACITY_FIRST -> "笔位优先"
    }
}

/** 待排序架品条目：编号、可架笔数、工时（小时）。 */
data class PeaktierweightItem(
    val id: String,
    val capacity: Int,
    val hours: Double,
)

/** 排序结果条目：归一化得分、两段贡献占比、总分与名次。 */
data class PeaktierweightEntry(
    val id: String,
    val capacity: Int,
    val hours: Double,
    val capacityScore: Double,
    val hourScore: Double,
    val capacityShare: Double,
    val hourShare: Double,
    val score: Double,
    val rank: Int,
)

/** 排序报告：所用方案、权重、TopK 条目与全量条目。 */
data class PeaktierweightReport(
    val scheme: PeaktierweightScheme,
    val schemeLabel: String,
    val capacityWeight: Double,
    val hourWeight: Double,
    val topK: Int,
    val entries: List<PeaktierweightEntry>,
)

/**
 * 排序纯计算集合：归一化、加权、排名口径集中一处。
 */
object PeaktierweightCalc {

    /**
     * 笔位归一化：条目笔数 / 最大笔数。
     * 防除零：最大笔数为 0（全空架）时所有条目笔位分置 0.0，不做除法。
     * NaN 兜底：笔数为负或 NaN 时按 0 计，避免脏数据拉高归一化基准。
     */
    fun capacityScore(item: PeaktierweightItem, maxCapacity: Int): Double {
        if (maxCapacity <= 0) {
            return 0.0
        }
        val safeCapacity = if (item.capacity >= 0) item.capacity else 0
        return safeCapacity.toDouble() / maxCapacity
    }

    /**
     * 工时归一化：工时越短越优，效率分 = 1 - 工时 / 最大工时。
     * 防除零：最大工时为 0（全零工时）时效率分置 0.0；负工时按 0 工时处理。
     */
    fun hourScore(item: PeaktierweightItem, maxHours: Double): Double {
        if (maxHours <= 0.0 || !maxHours.isFinite()) {
            return 0.0
        }
        val safeHours = if (item.hours >= 0.0 && item.hours.isFinite()) item.hours else 0.0
        return 1.0 - safeHours / maxHours
    }

    /**
     * 加权总分：笔位段贡献 + 工时段贡献。
     * 两段占比即各自权重乘归一化分，相加必等于总分，便于逐条分解核对。
     */
    fun compose(
        item: PeaktierweightItem,
        scheme: PeaktierweightScheme,
        maxCapacity: Int,
        maxHours: Double,
    ): PeaktierweightEntry {
        val cScore = capacityScore(item, maxCapacity)
        val hScore = hourScore(item, maxHours)
        // 笔位段占比：笔位权重 × 笔位归一化分。
        val cShare = scheme.capacityWeight * cScore
        // 工时段占比：工时权重 × 工时归一化分。
        val hShare = scheme.hourWeight * hScore
        // 总分：两段贡献之和。
        val score = cShare + hShare
        return PeaktierweightEntry(
            id = item.id,
            capacity = item.capacity,
            hours = item.hours,
            capacityScore = cScore,
            hourScore = hScore,
            capacityShare = cShare,
            hourShare = hShare,
            score = score,
            rank = 0,
        )
    }

    /**
     * 排名比较器：总分降序；同分按编号升序，保证同分时结果稳定可复现。
     * 为什么加编号次序：纯分数排序在并列时次序不定，复核时前后两条会来回跳。
     */
    fun compare(a: PeaktierweightEntry, b: PeaktierweightEntry): Int {
        val byScore = b.score.compareTo(a.score)
        return if (byScore != 0) byScore else a.id.compareTo(b.id)
    }

    /** 笔位安全值：负笔位按 0 计，脏数据不抬高归一化基准。 */
    fun safeCapacity(item: PeaktierweightItem): Int {
        return if (item.capacity >= 0) item.capacity else 0
    }

    /** 工时安全值：负工时、NaN 或无穷按 0 工时计，不污染工时归一化。 */
    fun safeHours(item: PeaktierweightItem): Double {
        return if (item.hours >= 0.0 && item.hours.isFinite()) item.hours else 0.0
    }

    /** 权重和校验：两套方案笔位权重与工时权重之和都应为 1.0，便于自检系数配平。 */
    fun weightsBalanced(scheme: PeaktierweightScheme): Boolean {
        val sum = scheme.capacityWeight + scheme.hourWeight
        return kotlin.math.abs(sum - 1.0) <= 1e-9
    }

    /** 条目笔位段占比口径文字：保留三位小数，供分解说明落档。 */
    fun shareText(share: Double): String {
        return "%.3f".format(share)
    }

    /** 名次换算：列表下标从 0 起，名次从 1 起；下标为负时回退 0。 */
    fun rankOf(index: Int): Int {
        return if (index >= 0) index + 1 else 0
    }

    /** TopK 是否有效：K 落在 0 与条目数之间；越界值由 Host 钳制，此处只做判定。 */
    fun isTopKValid(topK: Int, itemSize: Int): Boolean {
        return topK in 0..itemSize
    }

    /** 方案权重文字：笔位权重与工时权重拼成一行，供方案开关展示。 */
    fun weightText(scheme: PeaktierweightScheme): String {
        return "笔位${scheme.capacityWeight} / 工时${scheme.hourWeight}"
    }

    /** 是否为空条目：笔位与工时都为零，归一化时按全零基准兜底。 */
    fun isZeroItem(item: PeaktierweightItem): Boolean {
        return safeCapacity(item) == 0 && safeHours(item) == 0.0
    }

    /** 总分档位文字：按总分高低给简短标签，供榜单着色与分组，不参与排序。 */
    fun scoreRankLabel(score: Double): String = when {
        score >= 0.75 -> "上乘"
        score >= 0.5 -> "中上"
        score >= 0.25 -> "中等"
        else -> "待打磨"
    }
}
