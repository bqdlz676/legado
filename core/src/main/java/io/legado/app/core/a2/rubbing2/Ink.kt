package io.legado.app.core.a2.rubbing2

/** 拓印两型：湿拓着墨快而晕，干拓着墨慢而浅。 */
enum class InkType {
    /** 湿拓：墨色易淤积，每压一次明度损耗更大。 */
    WET,

    /** 干拓：墨沁入慢，损耗更小，石花更易留住。 */
    DRY,
}

/**
 * 单次落墨结果快照。
 *
 * @param type 拓印型制
 * @param impressions 有效压印次数；非法输入归 0
 * @param lightness 拓面明度 0..1，过墨时钳到最小明度
 * @param overInked 明度跌破最小明度阈值，墨已糊住石花字口
 * @param invalid 压印次数为负，输入不可用
 */
data class InkResult(
    val type: InkType,
    val impressions: Int,
    val lightness: Double,
    val overInked: Boolean,
    val invalid: Boolean,
)

/** 拓片墨色折算器：墨色深浅随压印次数累积，过墨留痕并保底。 */
object Ink {

    /** 明度下限：低于此值视为墨色淤积，石花与字口都读不出来。 */
    const val MIN_LIGHTNESS: Double = 0.08

    /** 湿拓每压一次的明度损耗（湿墨易晕，损耗更大）。 */
    private const val WET_STEP: Double = 0.06

    /** 干拓每压一次的明度损耗（干墨沁入慢，损耗更小）。 */
    private const val DRY_STEP: Double = 0.04

    /**
     * 折算一次拓印的墨色。
     *
     * 压印次数 <0 判 invalid 归 0；合法件明度从满白 1.0 起按型制逐级减暗，
     * 跌破最小明度标 overInked 并钳到 MIN_LIGHTNESS，避免下游拿到糊成一团的黑块。
     */
    fun apply(type: InkType, impressions: Int): InkResult {
        val invalid = impressions < 0
        val safeImpressions = if (invalid) 0 else impressions
        val step = if (type == InkType.WET) WET_STEP else DRY_STEP
        val raw = 1.0 - step * safeImpressions
        // 比较带 1e-12 浮点容差：恰为最小明度的边界值不被浮点误差误判为跌破。
        val overInked = !invalid && raw < MIN_LIGHTNESS - 1e-12
        val lightness = raw.coerceIn(MIN_LIGHTNESS, 1.0)
        return InkResult(
            type = type,
            impressions = safeImpressions,
            lightness = lightness,
            overInked = overInked,
            invalid = invalid,
        )
    }
}
