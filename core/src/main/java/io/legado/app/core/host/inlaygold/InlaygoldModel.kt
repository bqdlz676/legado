package io.legado.app.core.host.inlaygold

/**
 * 六种兜底场景的数据模型：坏胎体输入回落为确定对象，禁止 null、禁止抛异常。
 *
 * 口径：漆器工艺注记，兜底值只用于让批量流程继续往下走，不代表真实测量。
 * 设计取舍：每种坏输入都有独立状态码，上层可按码提示补测；兜底数值在 Host 内写死。
 */

/** 兜底状态码，覆盖约定的六种坏输入加正常态。 */
enum class InlaygoldStatus(
    val label: String,
    val ruleNote: String
) {
    /** 胎体缺失：调用方未交胎体，记空胎体。 */
    EMPTY_BLANK("空胎体", "胎体未交，全部回落零值"),

    /** 面积为 0：没有可涂刷表面。 */
    ZERO_AREA("零面积", "面积为 0，按零值兜底"),

    /** 曲面率为负：测量方向反向，曲率兜底夹到 0。 */
    NEGATIVE_CURVATURE("负曲面率", "曲率反向，夹到 0，其余字段保留"),

    /** 关键参数全为 NaN：测量值缺失，全部回落确定零值。 */
    ALL_NAN("全缺测", "参数含 NaN / 无穷，全部回落零值"),

    /** 面积超上限：单件过大，面积夹到工艺上限。 */
    OVERSIZED("超上限", "面积夹到工艺上限，建议拆件"),

    /** 面积低于下限：微噪声件，面积夹到工艺下限。 */
    UNDERSCALED("低于下限", "面积夹到工艺下限，微件复核"),

    /** 入参正常，直接采用。 */
    OK("正常", "入参合法，原值直通");

    /** 是否属于约定的六种兜底之一。 */
    val isFallback: Boolean
        get() = this != OK
}

/**
 * 待诊断入参。
 *
 * @param present 胎体是否存在；false 即空胎体，其余数值忽略。
 * @param areaCm2 胎体面积，cm²。
 * @param curvature 曲面率，约定 [0,1]。
 * @param cornerCount 边角数。
 * @param volumeMl 参考耗漆量，ml。
 */
data class InlaygoldBlankInput(
    val present: Boolean,
    val areaCm2: Double,
    val curvature: Double,
    val cornerCount: Int,
    val volumeMl: Double
)

/**
 * 兜底处置规则描述：把每种状态的夹取口径写成可读条目，供清单与回查使用。
 *
 * @param status 状态码。
 * @param areaClamp 面积处置方式文字。
 * @param curvatureClamp 曲率处置方式文字。
 */
data class InlaygoldRule(
    val status: InlaygoldStatus,
    val areaClamp: String,
    val curvatureClamp: String
)

/**
 * 兜底产出：状态码 + 夹取后的确定数值 + 说明。
 *
 * @param status 诊断状态。
 * @param fallbackAreaCm2 兜底面积；非法时为夹取值或 0.0，绝不为 NaN。
 * @param fallbackCurvature 兜底曲率；非法时夹到 [0,1]。
 * @param fallbackCorners 兜底边角数；非法时回落 0。
 * @param fallbackVolumeMl 兜底耗漆量；非法时回落 0.0。
 * @param message 处置说明。
 * @param recovered 是否做过兜底替换；OK 时为 false。
 */
data class InlaygoldRescueResult(
    val status: InlaygoldStatus,
    val fallbackAreaCm2: Double,
    val fallbackCurvature: Double,
    val fallbackCorners: Int,
    val fallbackVolumeMl: Double,
    val message: String,
    val recovered: Boolean
) {
    /** 产出数值是否全部有限：兜底对象不允许再带 NaN / Infinity。 */
    val valuesFinite: Boolean
        get() = fallbackAreaCm2.isFinite() &&
            fallbackCurvature.isFinite() &&
            fallbackVolumeMl.isFinite() &&
            fallbackCorners >= 0

    companion object {
        /** 单件面积上限，cm²，与胎体估算口径一致。 */
        const val AREA_UPPER_LIMIT: Double = 100000.0

        /** 单件面积下限，cm²。 */
        const val AREA_LOWER_LIMIT: Double = 0.01
    }
}
