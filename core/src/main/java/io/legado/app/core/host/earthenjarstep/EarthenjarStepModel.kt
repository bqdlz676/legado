package io.legado.app.core.host.earthenjarstep

/**
 * earthenjarstep 包：酒度五阶注记（醴 / 浆 / 酤 / 醇 / 酎）。
 * 仅做度数分档与器物注记，不构成饮用建议；非法度数走错误码，不抛异常。
 */

/** 五阶名分；INVALID 表示度数非法（负值或非有限数），不参与阶序对照。 */
enum class EarthenjarStepTier(val label: String, val order: Int) {
    /** 醴：淡甜醪酒，最低阶。 */
    LI("醴", 1),

    /** 浆：发酵谷浆，二阶。 */
    JIANG("浆", 2),

    /** 酤：常酿市酒，三阶。 */
    GU("酤", 3),

    /** 醇：醇厚烈酒，四阶。 */
    CHUN("醇", 4),

    /** 酎：重酿陈酒，最高阶。 */
    ZHOU("酎", 5),

    /** 非法度数占位：阶序 0，不与任何正阶比较强弱。 */
    INVALID("不入阶", 0)
}

/** 分档错误码。 */
enum class EarthenjarStepErrorCode {
    /** 度数非有限（NaN 或无穷）。 */
    NOT_FINITE,

    /** 度数为负：酒度不可能为负，按非法处理。 */
    NEGATIVE,

    /** 校验通过，落入五阶之一。 */
    OK
}

/** 酒度标本：保留原度数、落阶结论与错误码，便于回源追溯。 */
data class EarthenjarStepModel(
    /** 酒度（体积百分比，度）。 */
    val degree: Double,

    /** 落阶结论；非法时为 [EarthenjarStepTier.INVALID]。 */
    val tier: EarthenjarStepTier,

    /** 命中的错误码；OK 时落阶有效。 */
    val errorCode: EarthenjarStepErrorCode
) {
    companion object {
        // 四档阶边界（度）：左闭右开，边界值归入高一阶。
        // 4.0 归浆、10.0 归酤、18.0 归醇、28.0 归酎；0.0 归醴。
        const val BOUND_LI_JIANG: Double = 4.0
        const val BOUND_JIANG_GU: Double = 10.0
        const val BOUND_GU_CHUN: Double = 18.0
        const val BOUND_CHUN_ZHOU: Double = 28.0

        // 有效度数下限：酒度不可能为负，0.0 为醴阶下界。
        const val MIN_DEGREE: Double = 0.0

        /** 构造一个落阶标本。 */
        fun of(degree: Double, tier: EarthenjarStepTier, errorCode: EarthenjarStepErrorCode): EarthenjarStepModel =
            EarthenjarStepModel(degree, tier, errorCode)
    }
}

/** 阶名注记：每阶一句器物口径说明，仅作注记，不构成饮用建议。 */
val EarthenjarStepTier.note: String
    get() = when (this) {
        EarthenjarStepTier.LI -> "淡甜醪酒，酿期短、酒味薄"
        EarthenjarStepTier.JIANG -> "发酵谷浆，米汁尚存，烈度温和"
        EarthenjarStepTier.GU -> "常酿市酒，度数居中，通行饮酿"
        EarthenjarStepTier.CHUN -> "醇厚浓郁，馏酿感强"
        EarthenjarStepTier.ZHOU -> "重酿陈贮，度数最高"
        EarthenjarStepTier.INVALID -> "度数非法，不入阶序"
    }
