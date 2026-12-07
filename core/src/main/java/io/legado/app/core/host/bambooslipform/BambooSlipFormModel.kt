package io.legado.app.core.host.bambooslipform

/**
 * 简形载字模型：把一枚竹简的几何尺寸换算成可书行数、每行字数与总载字量。
 *
 * 口径来源：简长、简宽、字径均以厘米计；载字量只做纯几何估算，
 * 不掺入字体肥瘦、编绳占用等主观因素，保证同一尺寸反复计算结果一致。
 */

/** 错误码约定：0 为成形；其余分支各自独立，便于上层按码分流而不靠抛异常。 */
object SlipFormCode {
    /** 计算成形，结果可直接使用。 */
    const val OK = 0

    /** 输入出现 NaN 或无穷大，无法参与几何取整。 */
    const val NOT_A_NUMBER = 1

    /** 简长非正：零长或负长都不构成可书之简。 */
    const val LENGTH_NON_POSITIVE = 2

    /** 简宽非正：宽为零则无横向书字空间。 */
    const val WIDTH_NON_POSITIVE = 3

    /** 字径非正：字径是所有行距字距的基准，非正不能推。 */
    const val DIAMETER_NON_POSITIVE = 4

    /** 字径已宽于简宽，横向上排不下一个字。 */
    const val DIAMETER_TOO_WIDE = 5

    /** 字径已长于简长，纵向上排不下一行字。 */
    const val DIAMETER_TOO_LONG = 6

    /** 尺寸落入极巨档：超过实物竹简量级，按越界拒算。 */
    const val OVERSIZED = 7

    /** 尺寸落入极微档：小于可辨识字径量级，按越界拒算。 */
    const val UNDERSIZED = 8

    /** 错误码到人话标签的反查表，集中一处避免文案散落在各分支。 */
    fun labelOf(code: Int): String {
        return when (code) {
            OK -> "成形"
            NOT_A_NUMBER -> "非数"
            LENGTH_NON_POSITIVE -> "简长非正"
            WIDTH_NON_POSITIVE -> "简宽非正"
            DIAMETER_NON_POSITIVE -> "字径非正"
            DIAMETER_TOO_WIDE -> "字径过宽"
            DIAMETER_TOO_LONG -> "字径过长"
            OVERSIZED -> "极巨"
            UNDERSIZED -> "极微"
            else -> "未知"
        }
    }
}

/** 输入三元组：简长、简宽、字径，均为厘米。 */
data class SlipFormInput(
    val lengthCm: Double,
    val widthCm: Double,
    val charDiameterCm: Double
)

/** 几何中间量：边距、可书面、行 pitch 一次算出，供估算与复核共用。 */
data class SlipFormGeometry(
    val sideMarginCm: Double,
    val topMarginCm: Double,
    val usableWidthCm: Double,
    val usableLengthCm: Double,
    val rowPitchCm: Double
)

/**
 * 单简载字结果。
 *
 * 越界时行数、字数回落为 0，错误码与说明文案随对象一起返回；
 * 上层判 isValid 即可，不需要 try/catch。
 */
data class SlipFormResult(
    val rowsPerSlip: Int,
    val charsPerRow: Int,
    val totalChars: Int,
    val errorCode: Int,
    val message: String
) {
    /** 成形判据：错误码为 0 才允许把载字量并入汇总。 */
    val isValid: Boolean
        get() = errorCode == SlipFormCode.OK

    /** 错误码标签：直接带出人话归类，不必上层再查反查表。 */
    val errorLabel: String
        get() = SlipFormCode.labelOf(errorCode)
}

/** 几何常量集中在此，避免散落在算式里被随手改出两套口径。 */
object SlipFormMetric {
    /** 左右边距各取字径的一成半，留出编绳与契口空间。 */
    const val SIDE_MARGIN_RATIO = 0.15

    /** 上下边距同样取字径一成半，与左右保持对称。 */
    const val TOP_MARGIN_RATIO = 0.15

    /** 行距系数：字径外再留三成空隙，防止上下行墨色相浸。 */
    const val LINE_SPACING_RATIO = 1.3

    /** 简长/简宽超过此值按极巨处理（百米级，远超实物）。 */
    const val MAX_CM = 100000.0

    /** 字径小于此值按极微处理（微米级，已不可辨识）。 */
    const val MIN_CM = 1.0E-6

    /** 越界兜底行数：拒算时占位用，不参与真实载字汇总。 */
    const val FALLBACK_ROWS = 0

    /** 越界兜底每行字数。 */
    const val FALLBACK_PER_ROW = 0
}
