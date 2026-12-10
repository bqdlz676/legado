package io.legado.app.core.host.quiverblank

/**
 * quiverblank 包的数据契约：空态/退化入参的分档、清洗后对象与统计板。
 * 口径只做武备注记统计，不涉任何现实用途；六类输入各返确定对象，不返 null、不崩。
 */

/** 空态分档：空甲片/零厚度/负叠量/全 NaN/极巨/极微，外加正常档兜底。 */
enum class BlankBucket(val label: String, val order: Int) {
    /** 空甲片：条目列表本身为空，无单条可检。 */
    EMPTY("空甲片", 0),

    /** 零厚度：厚度为零，甲片无叠厚。 */
    ZERO_THICKNESS("零厚度", 1),

    /** 负叠量：叠量为负，清洗时夹回零。 */
    NEGATIVE_OVERLAP("负叠量", 2),

    /** 全 NaN：四项入参均为 NaN，清洗时回落默认零值。 */
    ALL_NAN("全NaN", 3),

    /** 极巨：任一几何量越过上限，清洗时夹紧到上限。 */
    EXTREME_MAX("极巨", 4),

    /** 极微：任一非零几何量低于下限，清洗时抬到下限。 */
    EXTREME_MIN("极微", 5),

    /** 正常：六类空态均不命中，原值放行。 */
    OK("正常", 6)
}

/** 单条甲片几何入参；只做载体，清洗与分档归 Host。 */
data class BlankCase(
    val length: Double,
    val width: Double,
    val thickness: Double,
    val overlap: Double
)

/** 分档结果：挂桶位、原始快照、清洗后确定对象、是否经清洗回收与记记文案；纯数据，无副作用。 */
data class BlankOutcome(
    /** 命中的空态桶位。 */
    val bucket: BlankBucket,

    /** 原始入参快照，保留现场便于留痕；不参与后续计算。 */
    val original: BlankCase,

    /** 清洗后的确定对象；任一空态都给出非空默认值，不保留 NaN。 */
    val sanitized: BlankCase,

    /** 是否经清洗回收：非 OK 且清洗后对象可用即记真。 */
    val recovered: Boolean,

    /** 确定性记记文案，说明命中原因；不含随机量。 */
    val message: String
)

/** 批次统计板：汇总桶位计数、正常数、回收数与异常条目数；空批次返回全零板。 */
data class BlankStatsBoard(
    val total: Int,
    val okCount: Int,
    val recoveredCount: Int,
    /** 非 OK 条目总数；与回收数区分，EMPTY 条目不计入回收。 */
    val abnormalCount: Int,
    val byBucket: Map<BlankBucket, Int>
)
