package io.legado.app.core.host.potplanterform

/**
 * 盆身形制模型（potplanterform）。
 * 口径、底径、高三者描述一个圆台形花盆；本文件只承载数据结构，不做计算。
 * 单位统一按厘米（cm），口径指盆外沿最大直径，底径指盆底着地直径。
 */

/** 形制输入：口径 mouthDia、底径 baseDia、盆高 height。 */
data class PotplanterFormInput(
    val mouthDia: Double,
    val baseDia: Double,
    val height: Double
)

/**
 * 形制测算结果。
 * volume 为盆腔容积，rimCircumference 为口沿周长，wallArea 为盆壁用泥面积，
 * slantHeight 为盆壁母线（斜高），供后续放样与用料复核使用。
 */
data class PotplanterFormMeasure(
    val volume: Double,
    val rimCircumference: Double,
    val wallArea: Double,
    val slantHeight: Double
)

/**
 * 越界错误码。
 * 为什么用枚举而不是抛异常：形制测算会被批量喂入候选盆样，单个坏样不应中断整批，
 * 上层按错误码分流即可；枚举同时把失效原因固定成可回源的标签。
 */
enum class PotplanterFormErr {
    OK,               // 测算有效，measure 内为真实几何值
    INFINITE_INPUT,   // 出现无穷大，几何公式无有限意义
    NEGATIVE_INPUT,   // 出现负尺寸，长度不可为负
    ZERO_MOUTH,       // 口径为 0，盆腔退化为线，周长口径项失效
    ZERO_BASE,        // 底径为 0，圆台退化为圆锥，需单独标注
    ZERO_HEIGHT,      // 高为 0，盆腔退化为面，容积为零
    MOUTH_LT_BASE,    // 口径小于底径，倒圆台不成立通盆形制
    OVER_MAX,         // 任一尺寸超工艺上限
    UNDER_MIN         // 任一尺寸低于工艺下限
}

/**
 * 形制比例画像。
 * 由三向尺寸派生若干比例量，供造型评审一眼看出盆型偏深、偏阔还是偏瘦。
 */
data class PotplanterFormProfile(
    val deepRatio: Double,
    val mouthBaseDiff: Double,
    val meanDia: Double,
    val wallSlope: Double,
    val volumePerHeight: Double
)

/** 盆型尺寸档：按口径划分的四档归类标签。 */
enum class PotplanterFormSizeClass {
    SMALL,   // 小盆：口径小于 8 cm
    MEDIUM,  // 中盆：口径 8 到 16 cm
    LARGE,   // 大盆：口径 16 到 30 cm
    XLARGE   // 特大盆：口径 30 cm 以上
}

/** 造型评审结论：尺寸档、深径比、是否稳当与一句话评语。 */
data class PotplanterFormReview(
    val sizeClass: PotplanterFormSizeClass,
    val deepRatio: Double,
    val stable: Boolean,
    val note: String
)

/**
 * 出参：错误码与测算结果捆绑。
 * 失败时 measure 给零值对象而不是 null，调用方读字段不会触发空指针；
 * 是否有效统一看 isValid，避免到处判空。
 */
data class PotplanterFormOutcome(
    val err: PotplanterFormErr,
    val measure: PotplanterFormMeasure
) {
    /** 仅当错误码为 OK 时视为有效。 */
    val isValid: Boolean get() = err == PotplanterFormErr.OK

    companion object {
        /** 失败兜底：错误码明确，几何值全部归零。 */
        fun fail(err: PotplanterFormErr): PotplanterFormOutcome =
            PotplanterFormOutcome(err, PotplanterFormMeasure(0.0, 0.0, 0.0, 0.0))

        /** 成功出参：携带真实测算值。 */
        fun ok(measure: PotplanterFormMeasure): PotplanterFormOutcome =
            PotplanterFormOutcome(PotplanterFormErr.OK, measure)
    }
}
