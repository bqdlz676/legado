package io.legado.app.core.host.tortoiseblank

/**
 * 容错空态（blank）的数据模型：六类异常输入各有确定兜底对象。
 * 为什么把兜底类型枚举出来：空态处理必须可审计，每一类坏输入对应哪条迂回路径
 * 都要落到枚举码上，不能散落在 if 分支里口头交代。
 * 适用条件：入参可为空值、零、负值、NaN、极巨、极微；出参恒非空。
 */

/** 六类异常输入加正常态，分类标签用于统计与报告。 */
enum class BlankKind {
    /** 空蓍策：根数缺失或空集合。 */
    EMPTY_STALKS,

    /** 零变数：变次为零的空结果。 */
    ZERO_CHANGES,

    /** 负根数：录入为负的策数。 */
    NEGATIVE_STALKS,

    /** 全 NaN：数值为非数。 */
    ALL_NAN,

    /** 极巨：数值超过极大阈值。 */
    EXTREME_HUGE,

    /** 极微：非零但小于极小阈值。 */
    EXTREME_TINY,

    /** 正常态：无需兜底。 */
    NORMAL
}

/** 兜底动作码：标明该条输入被哪条迂回路径接住。 */
enum class BlankFallback(val code: Int) {
    /** 正常通过，未做替换。 */
    OK(0),

    /** 空蓍策补零默认值。 */
    EMPTY_DEFAULT(1),

    /** 零变数保留零值。 */
    ZERO_DEFAULT(2),

    /** 负根数钳到零。 */
    CLAMP_NEGATIVE(3),

    /** NaN 替换为零。 */
    NAN_REPLACED(4),

    /** 极巨钳到极大阈值。 */
    CLAMP_HUGE(5),

    /** 极微钳到零。 */
    CLAMP_TINY(6)
}

/** 单条容错记录：原始标签、原始文本、归一后的值、兜底动作与说明。 */
data class BlankRecord(
    /** 输入分类。 */
    val kind: BlankKind,

    /** 原始值的文本留痕，便于回查录入。 */
    val rawText: String,

    /** 归一后的确定值，恒为有限数。 */
    val normalized: Double,

    /** 兜底动作。 */
    val fallback: BlankFallback,

    /** 迂回路径说明：为什么这样兜底、适用条件。 */
    val note: String
)

/** 容错口径常量：阈值与兜底码集中放置，跨批次核对同一口径。 */
object BlankConvention {
    /** 极巨阈值上限。 */
    const val HUGE_LIMIT = 1e15

    /** 极微阈值下限。 */
    const val TINY_LIMIT = 1e-9

    /** 归一后的默认补零值。 */
    const val FALLBACK_ZERO = 0.0
}

/** 单类输入汇总行：类别、条数、兜底动作码，供报告分类列出。 */
data class BlankKindRow(
    /** 输入类别。 */
    val kind: BlankKind,

    /** 该类条数。 */
    val count: Int,

    /** 对应兜底动作码。 */
    val fallbackCode: Int
)

/** 批量容错出参：逐条记录、已接住条数、是否全程无崩溃。 */
data class BlankOutcome(
    /** 逐条容错记录。 */
    val records: List<BlankRecord>,

    /** 经兜底接住的条数。 */
    val recoveredCount: Int,

    /** 构造期恒为真：表示整条链路未抛异常、未返回空。 */
    val crashFree: Boolean
)
