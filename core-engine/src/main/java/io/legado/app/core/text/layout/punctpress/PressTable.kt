package io.legado.app.core.text.layout.punctpress

/**
 * 单字挤压后占位宽结果（不可变）。
 *
 * @param ratio 实际生效占位比；越界被钳制后写钳后值。
 * @param widthPx 实际占位宽（px）= ratio × 全角字宽。
 * @param clamped 原始占位比越界（≤0 或 >[MAX_RATIO]）被钳制的留痕；未越界为 false。
 */
data class CharWidth(
    val ratio: Double,
    val widthPx: Double,
    val clamped: Boolean,
)

/**
 * 标点挤压比表：分类 → 占位比。
 *
 * 〔注入口径〕构造时可按类覆写占位比；未覆写的类取内置缺省比，内置表也缺项时回落 1.0
 * （占满一格，不挤）。为什么缺省是 1.0：普通字符本来就占满格，宁可宽不可压没。
 *
 * 〔钳制口径〕占位比 ≤0 压不出有效宽，> [MAX_RATIO] 比全角还宽属于表配错；两路都钳到
 * 界内并标 [CharWidth.clamped]，不抛异常，坏配置留痕交上层排查。
 */
class PressTable(
    private val overrides: Map<PunctClass, Double> = emptyMap(),
) {

    /**
     * 取某类生效占位比：覆写优先 → 内置缺省 → 1.0。
     */
    fun ratioOf(cls: PunctClass): Double =
        overrides[cls] ?: DEFAULT_RATIO[cls] ?: 1.0

    /**
     * 算某类字符在给定全角字宽下的实际占位宽。
     *
     * @param cls 字符分类。@param fullWidthPx 全角字宽（px）；≤0 时宽为 0，不另钳。
     */
    fun widthOf(cls: PunctClass, fullWidthPx: Double): CharWidth {
        val raw = ratioOf(cls)
        val clamped = raw <= MIN_RATIO || raw > MAX_RATIO
        val ratio = when {
            raw <= MIN_RATIO -> MIN_RATIO
            raw > MAX_RATIO -> MAX_RATIO
            else -> raw
        }
        return CharWidth(ratio = ratio, widthPx = ratio * fullWidthPx, clamped = clamped)
    }

    companion object {

        /** 占位比上界：超过即视为表配错，钳到 1.5。 */
        const val MAX_RATIO: Double = 1.5

        /** 占位比下界：≤0 钳到 0；宽为 0 的字交排版层兜底，本层不补宽。 */
        const val MIN_RATIO: Double = 0.0

        /** 内置缺省占位比；注入表可整体覆盖，缺项再回落 1.0。 */
        val DEFAULT_RATIO: Map<PunctClass, Double> = mapOf(
            PunctClass.FULL_WIDTH to 1.0,
            PunctClass.HALF_PRESS to 0.5,
            PunctClass.FULL_PRESS to 0.4,
            PunctClass.OPEN_BRACKET to 0.5,
            PunctClass.CLOSE_BRACKET to 0.5,
            PunctClass.HANG to 0.5,
            PunctClass.PLAIN to 1.0,
        )
    }
}
