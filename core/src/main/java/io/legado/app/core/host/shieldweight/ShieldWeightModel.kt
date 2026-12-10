package io.legado.app.core.host.shieldweight

/**
 * shieldweight 包的数据契约：装备条目、双权重方案、排序结果与统计板。
 * 口径只做武备注记统计，不涉任何现实用途；两套权重可切，混合权重权重比可配。
 */

/** 权重方案：片数权重、重量权重、混合权重；混合权重按比例折两套占比。 */
enum class WeightScheme(val label: String) {
    /** 片数权重：只按片数占比排序。 */
    COUNT("片数权重"),

    /** 重量权重：只按重量占比排序。 */
    MASS("重量权重"),

    /** 混合权重：片数占比与重量占比按权重比折加。 */
    BLEND("混合权重")
}

/** 装备条目：编号 + 片数 + 重量；只做载体，校验归 Host。 */
data class WeightItem(
    /** 条目编号，用于排序平局时的确定性次序。 */
    val id: String,

    /** 片数，非负有限数。 */
    val count: Double,

    /** 重量，非负有限数。 */
    val mass: Double
)

/** 排序结果单条：总分与两套占比贡献分解；占比为贡献分解的原始分量。 */
data class WeightRanked(
    /** 条目编号。 */
    val id: String,

    /** 按当前方案算出的总分，落在 [0,1]。 */
    val score: Double,

    /** 片数占比：本条片数占总片数之比。 */
    val countShare: Double,

    /** 重量占比：本条重量占总重量之比。 */
    val massShare: Double,

    /** 片数分量对总分的贡献额；COUNT 方案等于片数占比，MASS 方案为零。 */
    val countPart: Double,

    /** 重量分量对总分的贡献额；MASS 方案等于重量占比，COUNT 方案为零。 */
    val massPart: Double,

    /** 名次，一起。 */
    val rank: Int
)

/** 排序板：挂方案、总量、排序全表、被拒条目与混合权重比。 */
data class WeightBoard(
    /** 本次排序采用的方案。 */
    val scheme: WeightScheme,

    /** 合格条目片数总和；全拒时为零。 */
    val totalCount: Double,

    /** 合格条目重量总和；全拒时为零。 */
    val totalMass: Double,

    /** 按总分降序排好的全表；平局按编号升序兜底，保证次序确定。 */
    val ranked: List<WeightRanked>,

    /** 未通过校验被剔除的条目及原因；不参与求和与排序。 */
    val rejected: List<RejectedEntry>,

    /** 混合方案片数权重；非混合方案记零点五占位。 */
    val blendCountWeight: Double,

    /** 混合方案重量权重；与片数权重归一后合计为一。 */
    val blendMassWeight: Double
)

/** 拒绝原因：区分 NaN/非有限与负值，便于批次归集。 */
enum class RejectReason {
    /** 片数或重量为 NaN/无穷：非有限值不参与占比除法。 */
    NON_FINITE,

    /** 片数或重量为负：记记量不允许为负。 */
    NEGATIVE
}

/** 被拒条目留痕：原条目加拒绝原因，不吞现场。 */
data class RejectedEntry(
    val item: WeightItem,
    val reason: RejectReason
)

/** 批次统计板：汇总接受/拒绝计数、榜首、均分极值、离散度与两套占比闭合值。 */
data class WeightStatsBoard(
    val total: Int,
    val accepted: Int,
    val rejected: Int,
    val topId: String?,
    val avgScore: Double,
    val maxScore: Double,
    /** 最高分与最低分之差；空板为 NaN。 */
    val scoreSpread: Double,
    /** 中位总分；样本为偶时取上中位，口径与 helmetstep 中位数一致。 */
    val medianScore: Double,
    /** 榜首总分占合格表总分之比；空板为零。 */
    val topScoreShare: Double,
    val countShareSum: Double,
    val massShareSum: Double,
    val rejectByReason: Map<RejectReason, Int>
)
