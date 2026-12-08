package io.legado.app.core.host.colorfastweight

/**
 * 绢花花品双权重排序注记——数据模型与口径常量（纯 JVM，无平台依赖、不做 IO）。
 *
 * 工艺背景：花品按“仿真度”与“耗绸量”双维权衡排序。仿真度越高越好，
 * 耗绸量越低越好；两套权重方案（均衡 / 省绸优先）可切，输出 TopK 与逐条贡献分解。
 * 口径只记绢花选品排序，与刺绣、织锦、缫丝诸包不交叉。
 */

/**
 * 双权重方案。
 * @param label 方案中文名
 * @param fidelityWeight 仿真段权重，与耗绸段权重之和恒为 1
 * @param economyWeight 耗绸段权重，越低绸越省，得分越高
 */
enum class WeightScheme(
    val label: String,
    val fidelityWeight: Double,
    val economyWeight: Double,
) {
    /** 均衡：两段各半，仿真与省绸并重。 */
    BALANCED("均衡", 0.5, 0.5),

    /** 省绸优先：耗绸段权重更大，偏向省绸花品。 */
    ECONOMY_FIRST("省绸优先", 0.35, 0.65);

    /** 权重和自检：构造后应恒为 1，便于单测守住口径。 */
    fun weightSum(): Double = fidelityWeight + economyWeight
}

/**
 * 待选花品候选。
 * @param id 唯一编号，平局时按 id 升序兜底，保证排序稳定
 * @param name 花品名注记
 * @param fidelity 仿真度 0–100，越高越逼真
 * @param consumption 单件耗绸量（口径同形制包），越低越省绸
 */
data class BloomCandidate(
    val id: String,
    val name: String,
    val fidelity: Double,
    val consumption: Double,
)

/**
 * 逐条打分条目。
 * @param rank 名次，从 1 起
 * @param candidate 原始候选
 * @param totalScore 综合得分 0–1
 * @param fidelityShare 仿真段贡献占比 0–1
 * @param economyShare 耗绸段贡献占比 0–1，与仿真段占比之和为 1
 * @param scheme 本次打分所用方案
 */
data class ScoredEntry(
    val rank: Int,
    val candidate: BloomCandidate,
    val totalScore: Double,
    val fidelityShare: Double,
    val economyShare: Double,
    val scheme: WeightScheme,
)

/**
 * 排序报告。
 * @param entries TopK 条目；K 非法或候选为空时为空表，不返 null
 * @param scheme 所用方案
 * @param topK 请求的条数
 * @param evaluated 参与打分的有效候选数
 * @param skipped 因入参非法被跳过的候选数
 */
data class WeightReport(
    val entries: List<ScoredEntry>,
    val scheme: WeightScheme,
    val topK: Int,
    val evaluated: Int,
    val skipped: Int,
) {
    /** 首位花品；空报告返空串，调用方判空串即可，不返 null。 */
    val topId: String
        get() = entries.firstOrNull()?.candidate?.id ?: ""
}

/** 打分口径常量集中处。 */
object WeightSpec {

    /** 仿真度满分：与 0–100 口径对应，归一化时作分母。 */
    const val FIDELITY_MAX = 100.0

    /** 高仿真门槛：仿真度不低于此值入主推清单。 */
    const val FIDELITY_HIGH = 80.0

    /** 得分下限：两段加权后理论最小值。 */
    const val SCORE_MIN = 0.0

    /** 得分上限：两段加权后理论最大值。 */
    const val SCORE_MAX = 1.0

    /** 候选是否可参与打分：两段数值都须有限且非负；NaN、负值一律跳过。 */
    fun isEvaluable(c: BloomCandidate): Boolean =
        c.fidelity.isFinite() && c.consumption.isFinite() &&
            c.fidelity >= 0.0 && c.consumption >= 0.0
}

/**
 * 得分档位：综合分落档，供选品会分层展示与备货区分。
 * @param label 档位中文名
 * @param lower 档下限（含），上不封顶
 */
enum class ScoreBand(val label: String, val lower: Double) {
    /** 上品：综合分 ≥0.75，可作主推。 */
    UPPER("上品", 0.75),

    /** 中品：0.5–0.75，可作搭配。 */
    MIDDLE("中品", 0.5),

    /** 次品：低于 0.5，不建议入选。 */
    LOWER("次品", 0.0);

    companion object {
        /** 分数落档；非有限值按下品兜底，不抛异常。 */
        fun of(score: Double): ScoreBand = when {
            !score.isFinite() -> LOWER
            score >= UPPER.lower -> UPPER
            score >= MIDDLE.lower -> MIDDLE
            else -> LOWER
        }
    }
}

/**
 * 方案权重对照行：两套方案并排，便于看权重取向差异。
 * @param scheme 方案
 * @param fidelityWeight 仿真段权重
 * @param economyWeight 耗绸段权重
 */
data class SchemeRow(
    val scheme: WeightScheme,
    val fidelityWeight: Double,
    val economyWeight: Double,
)

/** 候选校验不通过原因；NONE 表示可入列。 */
enum class InvalidReason {
    NONE,
    NAN_FIDELITY,
    NEG_FIDELITY,
    NAN_CONSUMPTION,
    NEG_CONSUMPTION,
}

/**
 * 校验明细：候选能否入列及具体原因，供录入侧逐条提示。
 * @param candidate 原始候选
 * @param valid 是否可参与打分
 * @param reason 不通过原因，可入列为 NONE
 */
data class Validity(
    val candidate: BloomCandidate,
    val valid: Boolean,
    val reason: InvalidReason,
)

/** 排序口径默认值：TopK 缺省条数，避免各处各写一个裸数。 */
object WeightDefaults {
    const val DEFAULT_TOP_K = 5
    const val MIN_TOP_K = 1
}
