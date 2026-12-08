package io.legado.app.core.host.waterrunweight

/**
 * 双权重排序（瓦作—下料排程）的数据模型。
 *
 * 排序依据两条线：覆瓦面积与施工工时。每条屋面按各自占总量的份额，
 * 乘以可切换的两套权重方案，合成综合得分，再输出 TopK 与贡献分解。
 */

/** 排序口径常量。 */
object WaterrunConst {
    /** 未指定 K 时默认取前 10 条，覆盖常规排程面板首屏。 */
    const val DEFAULT_TOP_K: Int = 10

    /** 份额小于该值视为可忽略，避免界面上出现长尾零头。 */
    const val REPORT_EPSILON: Double = 1e-9

    /** 头部名次条数：排程面板优先展示前三。 */
    const val HEAD_SIZE: Int = 3

    /** 尾部名次条数：末三位单独标注，便于盯收尾屋面。 */
    const val TAIL_SIZE: Int = 3
}

/**
 * 权重方案。
 * @param areaWeight 覆瓦面积权重
 * @param hourWeight 工时权重
 * 两套权重之和恒为 1，保证得分落在份额加权后的可比区间内。
 */
enum class WeightScheme(val label: String, val areaWeight: Double, val hourWeight: Double) {
    /** 均衡方案：面积与工时各占一半，适合常规排程。 */
    BALANCED("均衡", 0.5, 0.5),

    /** 面积优先：面积占七成、工时占三成，适合先赶大面积屋面的抢工场景。 */
    AREA_FIRST("面积优先", 0.7, 0.3)
}

/**
 * 待排序屋面条目。
 * @param id 屋面标识，用于回链与同分排序
 * @param areaM2 覆瓦面积（平方米）
 * @param workHours 预估工时（小时）
 */
data class WaterrunItem(
    val id: String,
    val areaM2: Double,
    val workHours: Double
)

/**
 * 单条得分与贡献分解。
 * @param areaShare 面积段占比：本条面积 / 有效条面积总和
 * @param hourShare 工时段占比：本条工时 / 有效条工时总和
 * @param areaContrib 面积段加权贡献 = 面积权重 × 面积占比
 * @param hourContrib 工时段加权贡献 = 工时权重 × 工时占比
 * @param score 综合得分 = 两段贡献之和
 * @param areaMixRatio 面积贡献占自身得分的比例，用于看本条靠面积还是靠工时上榜
 * @param hourMixRatio 工时贡献占自身得分的比例，与面积配比互补
 * @param rank 名次，1 起；同分时按 id 升序兜底，保证结果幂等
 * @param reportable 份额是否达到可上报阈值；长尾零头条目标记为不可上报
 */
data class WaterrunScore(
    val id: String,
    val areaShare: Double,
    val hourShare: Double,
    val areaContrib: Double,
    val hourContrib: Double,
    val score: Double,
    val areaMixRatio: Double,
    val hourMixRatio: Double,
    val rank: Int,
    val reportable: Boolean
)

/**
 * 排序结果。
 * @param scheme 本次使用的权重方案
 * @param scores 全量有效条得分（按名次排好）
 * @param topK 前 K 条切片
 * @param validCount 参与排序的有效条数
 * @param invalidCount 被剔除的坏条目数
 * @param invalidIds 被剔除条目的标识，供表单回查是哪几条录错
 * @param reportableCount 达到上报阈值的条数
 * @param reportableIds 达到上报阈值的条目标识，保持名次顺序
 */
data class WaterrunRankResult(
    val scheme: WeightScheme,
    val scores: List<WaterrunScore>,
    val topK: List<WaterrunScore>,
    val validCount: Int,
    val invalidCount: Int,
    val invalidIds: List<String>,
    val reportableCount: Int,
    val reportableIds: List<String>
) {
    val isEmpty: Boolean
        get() = scores.isEmpty()
}

/** 条目有效性与份额计算工具，Host 与测试共用。 */
object WaterrunGuard {

    /**
     * 有效条目：id 非空、面积与工时都为有限值且不为负。
     * 为什么允许 0：新换的屋面可能尚未估面积，0 参与排序不炸；
     * 负数与非有限值才是录入错误，必须剔除并计数。
     */
    fun isValid(item: WaterrunItem): Boolean =
        item.id.isNotBlank() &&
            item.areaM2.isFinite() && item.workHours.isFinite() &&
            item.areaM2 >= 0.0 && item.workHours >= 0.0

    /** 面积总和；空批为 0，Host 据此把占比兜底为 0，避免除零。 */
    fun sumArea(items: List<WaterrunItem>): Double =
        items.filter { isValid(it) }.sumOf { it.areaM2 }

    /** 工时总和，口径同面积。 */
    fun sumHours(items: List<WaterrunItem>): Double =
        items.filter { isValid(it) }.sumOf { it.workHours }

    /** 占比计算：总量为 0 时份额记 0，不产生无穷大或 NaN。 */
    fun share(part: Double, total: Double): Double =
        if (total <= 0.0) 0.0 else part / total

    /** 贡献内部配比：得分为 0 时两段配比各记 0.5，避免除零且保持对称。 */
    fun mixRatio(contrib: Double, score: Double): Double =
        if (score <= WaterrunConst.REPORT_EPSILON) 0.5 else contrib / score

    /**
     * 可上报判定：任一份额超过阈值即上榜面；两条线都贴零的长尾条目不展示，
     * 避免面板被一批几乎不占量的条目占满。
     */
    fun isReportable(areaShare: Double, hourShare: Double): Boolean =
        areaShare > WaterrunConst.REPORT_EPSILON || hourShare > WaterrunConst.REPORT_EPSILON

    /** 名次是否落在头部；名次从 1 起，小于等于头部条数即头部。 */
    fun isHead(rank: Int): Boolean = rank in 1..WaterrunConst.HEAD_SIZE

    /** 名次是否落在尾部；空表或不足尾部条数时不判尾部。 */
    fun isTail(rank: Int, total: Int): Boolean =
        total > WaterrunConst.TAIL_SIZE && rank > total - WaterrunConst.TAIL_SIZE

    /**
     * 得分档位标签：头部优先、中段常规、长尾待跟。
     * 阈值取份额量级的经验分界，只用于界面分组，不改变排序结果。
     */
    fun scoreTier(score: Double): String = when {
        score >= 0.35 -> "优先"
        score >= 0.15 -> "常规"
        else -> "长尾"
    }
}
