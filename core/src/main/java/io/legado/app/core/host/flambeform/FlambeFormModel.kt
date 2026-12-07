package io.legado.app.core.host.flambeform

// 釉层形制（form）：输入釉厚、着色剂含量、窑位温差，推算呈色深度、流釉风险、色差范围。
// 为什么错误码随模型返回而不是抛异常：窑业测算走纯函数批量链路，异常会打断整批求值，
// 越界样本还需要被分拣归档，因此越界一律返回确定对象并带错误码，调用方按码处置。
// 适用条件：只做形制层面的静态推算，不接窑炉实时数据；单位固定为 mm、%、℃。

/** 釉层形制输入。三项均为原始量纲，校验与归一化由 Host 完成，模型只承载数据。 */
data class FlambeFormInput(
    val glazeThicknessMm: Double,
    val colorantPercent: Double,
    val kilnTempSpreadC: Double
)

/**
 * 釉层形制输出。
 * colorDepth 呈色深度 0–100；dripRisk 流釉风险 0–100；colorDiffRange 色差范围（ΔE 估计）。
 * errorCode 为 OK 时三项数值才参与排序与展示；非 OK 时数值为兜底钳制值，仅供留档。
 */
data class FlambeFormOutput(
    val colorDepth: Double,
    val dripRisk: Double,
    val colorDiffRange: Double,
    val errorCode: FlambeFormError
)

/** 错误码：逐条对应越界项，便于上层按码分拣统计；ALL_NAN 表示三项里存在非数值。 */
enum class FlambeFormError {
    OK,
    THICKNESS_INVALID,
    COLORANT_INVALID,
    SPREAD_INVALID,
    ALL_NAN
}

/** 呈色深度分档：浅 / 中 / 深 / 重色；阈值闭区间，落档规则与 Stats 分档保持一致。 */
enum class FlambeDepthBand(val label: String, val lowerBound: Double) {
    PALE("浅", 0.0),
    MID("中", 33.0),
    DEEP("深", 66.0),
    RICH("重色", 85.0)
}

/** 流釉风险分档：低 / 中 / 高 / 极高；高档以上需薄施釉复测，阈值按窑工盯火经验划分。 */
enum class FlambeDripBand(val label: String, val lowerBound: Double) {
    LOW("低", 0.0),
    MEDIUM("中", 40.0),
    HIGH("高", 60.0),
    SEVERE("极高", 80.0)
}

/**
 * 形制判定结论：在原始三项指标之外附分档标签与一句画像文本，供报表直接展示。
 * 为什么单独成层：Host 负责算指标，分档与文案是展示层派生结论，拆开后改文案不动公式。
 */
data class FlambeFormVerdict(
    val output: FlambeFormOutput,
    val depthBand: FlambeDepthBand,
    val dripBand: FlambeDripBand,
    val profileText: String
)

/** 两块釉样对比结论：逐项标记谁更深、谁淌釉风险更高、谁色差更宽；平票两侧均为 false。 */
data class FlambeFormComparison(
    val firstDeeper: Boolean,
    val firstRiskier: Boolean,
    val firstDiffWider: Boolean,
    val bothValid: Boolean
)

/**
 * 形制边界常量集中在此。
 * 为什么集中：改口径只动一处，Host 校验、Host 计算、Stats 分档、测试断言都引用同一组值，
 * 避免各处抄一份数字而漂移。单位见注释，越界判定以闭区间为准。
 */
object FlambeFormBounds {
    /** 釉厚下限 mm：低于此值视为挂釉不足，按越界处理。 */
    const val THICKNESS_MIN_MM = 0.1
    /** 釉厚上限 mm：高于此值熔融重力过大，流釉风险不再线性可信。 */
    const val THICKNESS_MAX_MM = 5.0
    /** 着色剂占比下限 %：配方零添加为合法下界。 */
    const val COLORANT_MIN_PERCENT = 0.0
    /** 着色剂占比上限 %：超过则发色团聚，深度推算公式失真。 */
    const val COLORANT_MAX_PERCENT = 25.0
    /** 窑位温差下限 ℃：同温区为合法下界。 */
    const val SPREAD_MIN_C = 0.0
    /** 窑位温差上限 ℃：上下温差超过此值属窑况失控，不参与正常推算。 */
    const val SPREAD_MAX_C = 120.0
}
