package io.legado.app.core.host.patinaweight

/**
 * 排序权重方案。
 * 为什么两套写死成枚举：保存优先看重反射率（现状完好），年代优先看重年份（历史价值）；
 * 权重比集中在枚举里，切换方案只换枚举，不在调用方散写 0.7/0.3。
 */
enum class WeightScheme(val schemeName: String, val refWeight: Double, val eraWeight: Double) {
    PRESERVE_FIRST("保存优先", 0.7, 0.3),
    ERA_FIRST("年代优先", 0.3, 0.7);

    /** 权重和应为 1.0：归一化后总分才落在 0..1，这里留校验入口。 */
    fun weightSum(): Double = refWeight + eraWeight
}

/** 分数档：按总分切高/中/低三档，供批次分层展示；阈值与排序权重解耦。 */
enum class ScoreBand(val label: String, val lowerBound: Double) {
    HIGH("高档", 0.6),
    MID("中档", 0.3),
    LOW("低档", 0.0);

    companion object {
        /** 按总分落档：>=0.6 高档，>=0.3 中档，其余低档；非法零分自然落低档。 */
        fun of(score: Double): ScoreBand {
            if (score >= HIGH.lowerBound) return HIGH
            if (score >= MID.lowerBound) return MID
            return LOW
        }
    }
}

/** 样例合法性错误码：非法样给零分并排在合法样之后，不抛异常。 */
enum class WeightCode(val code: Int, val reason: String) {
    OK(0, "参与排序"),
    NAN_REFLECTANCE(1, "反射率为 NaN"),
    REFLECTANCE_OUT_OF_RANGE(2, "反射率不在 0..1"),
    NAN_AGE(3, "年代为 NaN"),
    NEGATIVE_AGE(4, "年代为负");

    fun isAcceptable(): Boolean = this == OK
}

/** 镜样原始入参：id 为样例标识，reflectance 为 0..1 反射率，ageYears 为距今年数。 */
data class SampleWeightInput(
    val id: String,
    val reflectance: Double,
    val ageYears: Double
)

/**
 * 排序结果模型。
 * 为什么带回两份贡献分量：总分可分解为反射贡献与年代贡献，
 * 上层能看出某样排前主要靠完好还是靠年代，避免一个黑盒分数。
 */
data class SampleWeightModel(
    val id: String,
    val reflectance: Double,
    val ageYears: Double,
    val schemeName: String,
    val refWeight: Double,
    val eraWeight: Double,
    val normReflectance: Double,
    val normAge: Double,
    val refContrib: Double,
    val eraContrib: Double,
    val refShare: Double,
    val eraShare: Double,
    val totalScore: Double,
    val band: String,
    val rank: Int,
    val code: WeightCode
) {
    val isValid: Boolean
        get() = code.isAcceptable()

    /** 贡献分解校验用：两分量之和与总分差值，容差外说明分解口径被改坏。 */
    val contributionGap: Double
        get() = (refContrib + eraContrib) - totalScore
}

/** 取值边界与归一化常量：Host 与测试共用，避免阈值两处不一致。 */
object WeightBounds {
    /** 反射率下界。 */
    const val MIN_REFLECTANCE: Double = 0.0
    /** 反射率上界。 */
    const val MAX_REFLECTANCE: Double = 1.0
    /** 年代下界：距今年数不能为负。 */
    const val MIN_AGE_YEARS: Double = 0.0
    /** 年代同值时的中性归一化分：批次年龄无差异时不给谁额外加分。 */
    const val NEUTRAL_AGE_SCORE: Double = 0.5
}

/** 模型工厂：非法样统一置零分量与分数，保留原始入参与错误码留痕。 */
object SampleWeightFactory {
    /** 构造非法排序结果：rank 先置 0，Host 排序后再回填名次。 */
    fun invalid(input: SampleWeightInput, scheme: WeightScheme, code: WeightCode): SampleWeightModel {
        return SampleWeightModel(
            id = input.id,
            reflectance = input.reflectance,
            ageYears = input.ageYears,
            schemeName = scheme.schemeName,
            refWeight = scheme.refWeight,
            eraWeight = scheme.eraWeight,
            normReflectance = 0.0,
            normAge = 0.0,
            refContrib = 0.0,
            eraContrib = 0.0,
            refShare = 0.0,
            eraShare = 0.0,
            totalScore = 0.0,
            band = ScoreBand.LOW.label,
            rank = 0,
            code = code
        )
    }
}
