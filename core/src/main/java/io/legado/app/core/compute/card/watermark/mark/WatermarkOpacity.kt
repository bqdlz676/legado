package io.legado.app.core.compute.card.watermark.mark

/**
 * 为什么需要它：水印要压在正文与底色之上，透明度过高抢正文、过低看不见；明暗两档固定取值，
 * 本层只按传入的明暗档给值，不回头读底色或皮肤色板——底色由上层裁决，本层纯数值。
 */
enum class ToneTier {
    /** 亮底：浅绢 / 纸色面，水印取更淡的一档。 */
    LIGHT,

    /** 暗底：墨色 / 深绢面，水印取稍实的一档。 */
    DARK,
}

object WatermarkOpacity {

    /** 亮底水印不透明度：淡而不抢正文。 */
    const val LIGHT_OPACITY: Float = 0.12f

    /** 暗底水印不透明度：深底上需要稍实才看得见。 */
    const val DARK_OPACITY: Float = 0.18f

    /** 不透明度下限：钳制下界。 */
    const val MIN_OPACITY: Float = 0.0f

    /** 不透明度上限：钳制上界，水印永不做实色。 */
    const val MAX_OPACITY: Float = 1.0f

    /** 按明暗档取固定不透明度；取值本身再走一次钳制防御。 */
    fun opacity(tier: ToneTier): Float = when (tier) {
        ToneTier.LIGHT -> LIGHT_OPACITY
        ToneTier.DARK -> DARK_OPACITY
    }.coerceIn(MIN_OPACITY, MAX_OPACITY)

    /** 自定义取值钳制到 0..1；越界防御由本层统一收口。 */
    fun clamp(value: Float): Float = value.coerceIn(MIN_OPACITY, MAX_OPACITY)
}
