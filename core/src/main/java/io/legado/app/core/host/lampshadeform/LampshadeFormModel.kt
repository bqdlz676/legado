package io.legado.app.core.host.lampshadeform

/**
 * 灯罩几何量模型：把高 / 径 / 孔三项原始尺寸与算出的遮光角、衰减率、均匀度收口在同一个不可变对象里。
 * 为什么用 data class：纯数值快照，Host 只做计算、Stats 只做聚合，三者之间靠该对象传递，不共享可变状态。
 * 适用条件：所有尺寸单位统一为毫米；非法输入也落本对象，靠 errorCode 区分，绝不返回 null。
 */
data class LampshadeFormModel(
    val heightMm: Double,
    val diameterMm: Double,
    val apertureMm: Double,
    val shieldingAngleDeg: Double,
    val attenuationRate: Double,
    val uniformity: Double,
    val errorCode: Int,
    val errorMessage: String
) {

    /** 成功判读：errorCode 为 0 才算合法，下游 Stats 与测试都走这个口径，不另写判断。 */
    val isValid: Boolean
        get() = errorCode == 0

    /** 开放比：孔半径占罩口半径的比例，供 Host 与测试回源核对几何口径。 */
    val apertureRatio: Double
        get() = if (diameterMm <= 0.0) Double.NaN else apertureMm / diameterMm

    /** 口径是否盖住开孔：合法几何下恒为真，非法快照供调用方快速预检。 */
    val apertureWithinRim: Boolean
        get() = apertureMm <= diameterMm && diameterMm > 0.0

    /** 罩口与开孔的半径退避量（毫米）；非法快照返回 NaN，供 Host 与测试回源几何口径。 */
    val backOffMm: Double
        get() = if (isValid) (diameterMm - apertureMm) / 2.0 else Double.NaN

    /** 是否直筒：孔与口同径时侧壁无退避，遮光角为零。 */
    val isOpenTube: Boolean
        get() = isValid && apertureMm == diameterMm

    /** 开放比钳制到 0..1，防止浮点误差让比值越界。 */
    val clampedRatio: Double
        get() = apertureRatio.coerceIn(0.0, 1.0)

    /** 是否小孔：开放比低于小孔上限，出光集中，供小灯位分组提示。 */
    val isTinyAperture: Boolean
        get() = isValid && clampedRatio < TINY_APERTURE_RATIO_MAX

    /** 截光补充：1 - 衰减率，即实际透出的光通量占比，供照度展示直接取用。 */
    val transmittedRate: Double
        get() = if (isValid) 1.0 - attenuationRate else Double.NaN

    companion object {
        /** 入参含 NaN 或无穷，无法参与三角运算。 */
        const val ERR_NAN = 1

        /** 高或径或孔为负，几何上无意义。 */
        const val ERR_NEGATIVE = 2

        /** 口径为零，半径分母不可用。 */
        const val ERR_ZERO_DIAMETER = 3

        /** 孔径大于口径，开孔不可能超出罩面。 */
        const val ERR_APERTURE_OVER = 4

        /** 高度为零，遮光角成为除零不定式。 */
        const val ERR_ZERO_HEIGHT = 5

        /** 尺寸超出量程，防止极巨值污染下游统计。 */
        const val ERR_OUT_OF_RANGE = 6

        /** 量程上限：毫米计，超过视为异常输入，避免平方与反正切把极值放大成 Inf。 */
        const val MAX_DIM_MM = 1.0e6

        /** 量程下限：小于此值钳到下限后再参与除法，防止除零与下溢。 */
        const val MIN_DIM_MM = 1.0e-9

        /** 小孔开放比上限：低于此值判小孔，出光集中。 */
        const val TINY_APERTURE_RATIO_MAX = 0.25

        /** 非法快照工厂：几何输出位填 NaN，调用方必须先看 isValid 再取数值。 */
        fun invalid(
            heightMm: Double,
            diameterMm: Double,
            apertureMm: Double,
            code: Int,
            message: String
        ): LampshadeFormModel = LampshadeFormModel(
            heightMm = heightMm,
            diameterMm = diameterMm,
            apertureMm = apertureMm,
            shieldingAngleDeg = Double.NaN,
            attenuationRate = Double.NaN,
            uniformity = Double.NaN,
            errorCode = code,
            errorMessage = message
        )
    }
}
