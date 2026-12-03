package io.legado.app.core.text.layout.palette

/**
 * 由一页主色派生纸底 / 墨色 / 暖金点缀 / 阴影四色；只算配色，不绘制。
 *
 * 〔避让口径〕点缀色取原色互补色相（相隔 180°），天然绕开原色 ±[hueGapDeg] 区间，
 * 避免点缀与主色在同一色相段撞成一片。
 * 〔中性口径〕原色饱和度低于 [NEUTRAL_SATURATION] 时色相不可靠，退回中性灰系，
 * 四色只沿明度 / 暖灰轴走，并标 [DerivedPalette.neutral]。
 * 〔明暗口径〕LIGHT 档纸底近亮、墨色近暗；DARK 档纸底近暗、墨色近亮，两档纸底明暗相反。
 */
object PaletteDerive {

    /** 派生避让默认宽度：点缀色相与原色相隔不得小于此角度（度）。 */
    const val DEFAULT_HUE_GAP_DEG: Double = 20.0

    /** 中性回落饱和度阈值：低于此值视为灰系，弃用原色色相。 */
    const val NEUTRAL_SATURATION: Double = 0.08

    /** 纸底 / 墨色派生档位。 */
    enum class Style { LIGHT, DARK }

    /** 暖纸底色相（绢帛暖黄轴）。 */
    private const val WARM_PAPER_HUE: Double = 38.0

    /** 墨色偏冷色相，避免与暖纸底在同一暖段。 */
    private const val INK_HUE: Double = 260.0

    /** 中性回落时点缀沿用的暖金色相。 */
    private const val WARM_GOLD_HUE: Double = 42.0

    /**
     * 派生四色。
     *
     * @param base 页面主色（来自 DominantHue）。
     * @param style LIGHT 亮纸本 / DARK 暗夜读。
     * @param hueGapDeg 避让宽度（度）；互补色相距恒为 180°，大于此宽即满足避让。
     */
    fun derive(base: Argb, style: Style, hueGapDeg: Double = DEFAULT_HUE_GAP_DEG): DerivedPalette {
        val (hue, sat, _) = Argb.hslOf(base)
        val neutral = sat < NEUTRAL_SATURATION

        val paper = when (style) {
            Style.LIGHT -> Argb.hslArgb(WARM_PAPER_HUE, 0.06, 0.94)
            Style.DARK -> Argb.hslArgb(WARM_PAPER_HUE, 0.05, 0.10)
        }
        val ink = when (style) {
            Style.LIGHT -> Argb.hslArgb(INK_HUE, 0.04, 0.12)
            Style.DARK -> Argb.hslArgb(INK_HUE, 0.03, 0.92)
        }
        val accentHue = if (neutral) WARM_GOLD_HUE else (hue + 180.0) % 360.0
        val accentLightness = if (style == Style.LIGHT) 0.55 else 0.62
        val accent = if (neutral) {
            Argb.hslArgb(WARM_GOLD_HUE, 0.10, accentLightness)
        } else {
            Argb.hslArgb(accentHue, 0.55, accentLightness)
        }
        val shadow = when (style) {
            Style.LIGHT -> Argb.hslArgb(WARM_PAPER_HUE, 0.06, 0.72)
            Style.DARK -> Argb.hslArgb(WARM_PAPER_HUE, 0.05, 0.22)
        }
        return DerivedPalette(
            paper = paper,
            ink = ink,
            accent = accent,
            shadow = shadow,
            style = style,
            neutral = neutral,
        )
    }
}

/**
 * 派生四色结果（不可变纯数据）。
 *
 * @property paper 纸底色。
 * @property ink 正文墨色。
 * @property accent 暖金点缀色。
 * @property shadow 阴影 / 投影色。
 * @property style 派生档位。
 * @property neutral 是否从低饱和原色退回中性灰系。
 */
data class DerivedPalette(
    val paper: Argb,
    val ink: Argb,
    val accent: Argb,
    val shadow: Argb,
    val style: PaletteDerive.Style,
    val neutral: Boolean,
)
