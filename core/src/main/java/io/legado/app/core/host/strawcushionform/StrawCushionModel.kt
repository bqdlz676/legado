package io.legado.app.core.host.strawcushionform

/**
 * 蒲团形制输入：直径 / 厚度 / 草绳径，单位均为厘米。
 * 为什么用裸 Double 而不包可空类型：本模块约定非法值由 Host 校验后落到错误码，
 * 模型层只承载数值，不做拦截；这样校验口径集中在 Host，避免重复判空。
 */
data class StrawCushionFormInput(
    val diameterCm: Double,
    val thicknessCm: Double,
    val ropeDiameterCm: Double
)

/**
 * 蒲团形制计算结果。
 * 非法入参时 [valid] 为 false，三个几何量退化为 0.0，错误码见 [errorCode]，
 * 调用方靠 errorCode 分支处理，不依赖抛异常。
 */
data class StrawCushionFormResult(
    val valid: Boolean,
    val errorCode: Int,
    val errorMessage: String,
    val ropeLengthCm: Double,
    val coilTurns: Double,
    val seatAreaCm2: Double,
    val diameterCm: Double,
    val thicknessCm: Double,
    val ropeDiameterCm: Double
) {
    companion object {
        // 错误码口径：0 正常；1~3 非有限值；4~6 越界（6 单独对应绳径≤0，防除零）。
        const val CODE_OK = 0
        const val CODE_DIAMETER_NAN = 1
        const val CODE_THICKNESS_NAN = 2
        const val CODE_ROPE_NAN = 3
        const val CODE_DIAMETER_RANGE = 4
        const val CODE_THICKNESS_RANGE = 5
        const val CODE_ROPE_RANGE = 6

        // 形制合理区间（厘米）：低于下限做不出紧实蒲团，高于上限超出常规手作尺寸。
        const val DIAMETER_MIN = 1.0
        const val DIAMETER_MAX = 200.0
        const val THICKNESS_MIN = 0.5
        const val THICKNESS_MAX = 30.0
        const val ROPE_MIN = 0.05
        const val ROPE_MAX = 3.0
    }
}
