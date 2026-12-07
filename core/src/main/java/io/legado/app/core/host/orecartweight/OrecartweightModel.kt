package io.legado.app.core.host.orecartweight

/**
 * 双权重方案：均衡方案体积与品位各半；品位优先方案压低体积权重、抬高品位权重。
 * 为什么两套可切：史志注记有时看开采体量，有时看矿石品位，切换权重不改排序口径只改配比。
 */
enum class WeightScheme(
    val volumeWeight: Double, // 体积段权重，与品位段权重之和为 1
    val gradeWeight: Double, // 品位段权重
    val label: String // 方案人读名，供注记页展示
) {
    BALANCED(0.5, 0.5, "均衡"),
    GRADE_FIRST(0.3, 0.7, "品位优先");

    /** 权重和自检：构造口径上保证两段权重相加为 1，便于测试复核 */
    fun weightSum(): Double = volumeWeight + gradeWeight

    /**
     * 对侧方案：在两套方案之间切换时取用，避免调用方手写枚举对照。
     */
    fun opposite(): WeightScheme = if (this == BALANCED) GRADE_FIRST else BALANCED
}

/**
 * 待排序矿段输入：段号、可采体积（立方米）、品位（0 到 1 之间的相对富度）。
 */
data class SegmentInput(
    val segmentId: String, // 段号：注记条目唯一标识，非法时由 Host 兜底为占位号
    val volume: Double, // 可采体积；非有限或为负时按 0 处理
    val grade: Double // 品位；越界截断到 [0, 1]，非有限值按 0 处理
)

/**
 * 排序后单条结果：总分、两段归一值、两段贡献占比与所用权重。
 * 贡献占比口径：体积段占比与品位段占比相加为 1，便于逐条分解高分来源。
 */
data class WeightedSegment(
    val segmentId: String, // 段号，原样回传
    val score: Double, // 加权总分，越高越靠前
    val normalizedVolume: Double, // 体积归一值：段内体积除清单最大体积
    val normalizedGrade: Double, // 品位归一值：品位本身已在 [0, 1]
    val volumeShare: Double, // 体积段对总分的贡献占比，0 到 1
    val gradeShare: Double, // 品位段对总分的贡献占比，0 到 1
    val volumeWeight: Double, // 本条所用体积权重
    val gradeWeight: Double, // 本条所用品位权重
    val rawVolume: Double, // 清洗后的原始体积，供聚合条均使用
    val rawGrade: Double // 清洗后的原始品位，供聚合条均使用
)

/**
 * 单条贡献分解：两段原始贡献值与占比分开承载，供注记页逐条说明高分来源。
 */
data class ContributionBreakdown(
    val segmentId: String, // 对应段号
    val volumeContribution: Double, // 体积段加权后的贡献值
    val gradeContribution: Double, // 品位段加权后的贡献值
    val volumeShare: Double, // 体积段占总分比例
    val gradeShare: Double // 品位段占总分比例
)

/**
 * 两套方案对照口径：各自榜首段号、榜首是否换位与对照结论。
 */
data class SchemeComparison(
    val balancedTopId: String, // 均衡方案榜首段号
    val gradeFirstTopId: String, // 品位优先方案榜首段号
    val topChanged: Boolean, // 两套方案榜首是否发生换位
    val note: String // 对照结论说明
)

/**
 * 排序总账：方案、全量排序条目、TopK 条目、错误码与说明。
 * 空清单口径：条目与 TopK 均为空清单，错误码非 0，不抛异常。
 */
data class WeightRank(
    val scheme: WeightScheme, // 本次排序所用方案
    val items: List<WeightedSegment>, // 按总分降序排列的全量条目
    val topK: List<WeightedSegment>, // 取前 K 条的结果，K 非法时为空清单
    val errorCode: Int, // 0 成功；3001 清单为空；3002 TopK 数为负
    val message: String // 人读说明
) {
    /** 排序是否有效：错误码为 0 才算通过 */
    val isOk: Boolean
        get() = errorCode == 0
}

/**
 * 权重聚合统计口径：榜首段、总分合计、条均品位与体积、条均总分、前三段号与品位主导标志。
 */
data class WeightStats(
    val total: Int, // 参与排序的条目数
    val topSegmentId: String, // 榜首段号；无有效条目时为空串
    val totalScore: Double, // 各条总分合计
    val averageGrade: Double, // 条均品位；无条目时为 0.0
    val averageVolume: Double, // 条均体积；无条目时为 0.0
    val averageScore: Double, // 条均总分；无条目时为 0.0
    val topThreeIds: List<String>, // 前三段号清单；不足三条时按实际条数返回
    val gradeDominated: Boolean // 榜首高分是否主要由品位段贡献
)
