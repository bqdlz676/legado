package io.legado.app.core.host.winecupform

/**
 * winecupform 包：酒器形制注记（器高 / 口径 / 腹径 → 容积 / 注口流速 / 倾倒角）。
 * 口径仅做饮食器物的几何估算，不涉及任何饮酒劝导；越界一律走错误码，不抛异常。
 */

/** 形制校验错误码：每一项对应一条可回源的越界原因，Host 校验时按顺序命中第一个。 */
enum class WinecupFormErrorCode {
    /** 入参非有限数（NaN 或 ±Infinite），几何公式无法承接。 */
    NOT_FINITE,

    /** 器高越界：必须落在 (HEIGHT_MIN, HEIGHT_MAX] 区间。 */
    INVALID_HEIGHT,

    /** 口径越界：必须落在 (MOUTH_MIN, MOUTH_MAX] 区间。 */
    INVALID_MOUTH,

    /** 腹径越界：必须落在 (BELLY_MIN, BELLY_MAX] 区间。 */
    INVALID_BELLY,

    /** 腹径小于口径：鼓腹器腹径应至少与口径齐平，反序说明数据录反或器型不成立。 */
    BELLY_LT_MOUTH,

    /** 校验通过，无错误。 */
    OK
}

/** 形制原始输入与校验结论的承载对象；字段全为可空安全的原始 Double，非法时保留原值便于追溯。 */
data class WinecupFormModel(
    /** 器高，单位厘米。 */
    val heightCm: Double,

    /** 口径（口沿直径），单位厘米。 */
    val mouthDiameterCm: Double,

    /** 腹径（腹部最宽处直径），单位厘米。 */
    val bellyDiameterCm: Double,

    /** 校验是否通过；true 时 [errorCode] 必为 [WinecupFormErrorCode.OK]。 */
    val isValid: Boolean,

    /** 命中的错误码；通过时为 [WinecupFormErrorCode.OK]。 */
    val errorCode: WinecupFormErrorCode
) {
    companion object {
        // 器高上限：日常酒盏到大型樽量的估算边界，超过视为录入异常而非真有巨器。
        const val HEIGHT_MIN: Double = 0.0
        const val HEIGHT_MAX: Double = 100.0

        // 口径上限：口径不会超过腹径量级，50cm 已覆盖大型酒器。
        const val MOUTH_MIN: Double = 0.0
        const val MOUTH_MAX: Double = 50.0

        // 腹径上限：100cm 为估算兜底边界，超出按越界处理。
        const val BELLY_MIN: Double = 0.0
        const val BELLY_MAX: Double = 100.0

        /** 重力加速度，取 981 cm/s²，用于托里拆利出流速率估算。 */
        const val GRAVITY_CM_S2: Double = 981.0

        // 鼓腹判定阈值：腹径 / 口径 ≥ 1.05 才算鼓腹，5% 以内视为直口，
        // 避免手工测量误差被放大成器型差异。
        const val BELLY_ROUND_RATIO: Double = 1.05

        /** 构造一个校验通过的标本，Host 内部复用，测试也可直接取作基准。 */
        fun valid(heightCm: Double, mouthDiameterCm: Double, bellyDiameterCm: Double): WinecupFormModel =
            WinecupFormModel(heightCm, mouthDiameterCm, bellyDiameterCm, true, WinecupFormErrorCode.OK)

        /** 构造一个命中指定错误码的标本；原始入参原样保留，便于 Stats 归类与测试断言。 */
        fun invalid(
            heightCm: Double,
            mouthDiameterCm: Double,
            bellyDiameterCm: Double,
            errorCode: WinecupFormErrorCode
        ): WinecupFormModel =
            WinecupFormModel(heightCm, mouthDiameterCm, bellyDiameterCm, false, errorCode)
    }
}

/** 口腹形态：按腹径与口径的相对关系归类，仅作器型注记，不涉及工艺断代。 */
enum class WinecupFormShape(val label: String) {
    /** 鼓腹敛口：腹径明显大于口径，器身中段外鼓。 */
    BELLY_ROUND("鼓腹敛口"),

    /** 直口：腹径与口径接近，器身近直筒。 */
    STRAIGHT_MOUTH("直口"),

    /** 敞口：口径大于腹径；校验阶段已判器型不成立，此处仅作占位枚举。 */
    FLARED_MOUTH("敞口")
}

/** 截面量：口径面与腹径面的半径、截面积，供 Host 复算与 Stats 对照复用。 */
data class WinecupFormSection(
    val mouthRadiusCm: Double,
    val bellyRadiusCm: Double,
    val mouthAreaCm2: Double,
    val bellyAreaCm2: Double
)
