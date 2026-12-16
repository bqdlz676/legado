package io.legado.app.core.text.layout.duotone

/**
 * 同页多色叠加的等效色，以及印次偏移造成的双色错位补偿量。
 *
 * 〔叠加口径〕按 Porter-Duff source-over：上层（如朱点）压在下层（如墨字）之上，
 * 等效色由两层 alpha 加权合成；上层不透明时等效色即上层色。
 * 〔错位口径〕套印分两次上版，印次间存在像素级错位；补偿量由排版层注入，本件只记录与透传，
 * 不在此做实际像素位移。
 */
class InkBlend {

    /** 叠加结果：等效色 + 对位补偿量（像素）。 */
    data class BlendedInk(
        val color: Argb,
        val offsetX: Int,
        val offsetY: Int,
    )

    /** source-over 等效色：[top] 压在 [bottom] 之上。 */
    fun over(top: Argb, bottom: Argb): Argb {
        val ta = top.alpha / 255.0
        val ba = bottom.alpha / 255.0
        val outA = ta + ba * (1.0 - ta)
        if (outA <= 0.0) return Argb.BLACK
        fun channel(t: Int, b: Int): Int {
            val mixed = (t * ta + b * ba * (1.0 - ta)) / outA
            return Math.round(mixed).toInt().coerceIn(0, 255)
        }
        return Argb.pack(
            Math.round(outA * 255).toInt().coerceIn(0, 255),
            channel(top.red, bottom.red),
            channel(top.green, bottom.green),
            channel(top.blue, bottom.blue),
        )
    }

    /**
     * 合成并透传对位补偿量；补偿量为注入值，本件不改写符号与量级。
     *
     * @param offsetX 横向补偿（像素），正方向由排版层约定。
     * @param offsetY 纵向补偿（像素）。
     */
    fun compose(top: Argb, bottom: Argb, offsetX: Int, offsetY: Int): BlendedInk =
        BlendedInk(over(top, bottom), offsetX, offsetY)
}
