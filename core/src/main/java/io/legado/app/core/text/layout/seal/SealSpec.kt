package io.legado.app.core.text.layout.seal

/**
 * 印面刻法：朱文（阳刻）字面沾朱、地留白；白文（阴刻）剔字留底，二者填墨关系互为反相。
 */
enum class SealStyle {
    ZHU_WEN,
    BAI_WEN,
}

/**
 * 印面规格（不可变纯数据）：外沿边长、边框粗细、刻法与内空边长。
 *
 * 〔钳制口径〕坏配置不抛异常，按最小有效档落版——印面是荣誉 / 门派这类收尾装饰，
 * 坏规格不该拖垮上层链路；被钳过的原始参数在 [clamped] 留痕，回执可回源。
 *  - [sizePx] ≤0 钳到 [DEFAULT_SIZE]；
 *  - [borderPx] <0 钳到 0；≥ ⌊size/3⌋ 钳到上界内最近整数；边框占比过宽会挤压印文，
 *    故上界锁在边长三分之一以内。
 *
 * 〔内空口径〕[innerPx] = size − 2×border，是排字可用的方形芯区；内空 ≤0 判 [invalid]，
 * 属边框把印文挤死的塌陷态，上层见到 invalid 应降档边框 / 放大印面，不在塌陷芯区硬排字。
 */
data class SealSpec(
    val sizePx: Int,
    val borderPx: Int,
    val style: SealStyle,
    val innerPx: Int,
    val clamped: Boolean,
    val invalid: Boolean,
) {

    companion object {

        /** 印面边长缺省档（px）：尺寸坏配置回落到此档，保证芯区仍能排字。 */
        const val DEFAULT_SIZE: Int = 64

        /**
         * 由原始规格拼印面；尺寸与边框按口径钳制，内空塌陷标 invalid。
         *
         * @param sizePx 印面外沿边长（px）；≤0 钳到 [DEFAULT_SIZE]。
         * @param borderPx 边框粗细（px）；负值钳到 0，过宽钳到边长三分之一以内。
         * @param style 刻法：朱文阳刻 / 白文阴刻。
         */
        fun of(sizePx: Int, borderPx: Int, style: SealStyle): SealSpec {
            val sizeClamped = sizePx <= 0
            val safeSize = if (sizeClamped) DEFAULT_SIZE else sizePx

            val maxBorder = safeSize / 3
            val negative = borderPx < 0
            val tooWide = maxBorder > 0 && borderPx >= maxBorder
            val borderClamped = negative || tooWide
            val safeBorder = when {
                negative -> 0
                tooWide -> (maxBorder - 1).coerceAtLeast(0)
                else -> borderPx
            }

            val innerPx = safeSize - 2 * safeBorder
            val invalid = innerPx <= 0
            return SealSpec(
                sizePx = safeSize,
                borderPx = safeBorder,
                style = style,
                innerPx = innerPx,
                clamped = sizeClamped || borderClamped,
                invalid = invalid,
            )
        }
    }
}
