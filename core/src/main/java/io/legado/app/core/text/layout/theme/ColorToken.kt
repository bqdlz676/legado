package io.legado.app.core.text.layout.theme

/**
 * ARGB 色值对象：只打包一个 32 位整数，不绑平台 Color 类，core 可纯 JVM 复用。
 *
 * 〔为什么拆通道〕叠合与相对亮度都要按通道算；通道值从 argb 即时拆出，对象不可变，
 * 叠合结果另出一枚新色值，不在原对象上回写。
 */
data class ColorToken(val argb: Int) {

    /** 透明通道 0–255；0 全透，255 不透明。 */
    val alpha: Int get() = (argb ushr 24) and 0xFF

    /** 红通道 0–255。 */
    val red: Int get() = (argb ushr 16) and 0xFF

    /** 绿通道 0–255。 */
    val green: Int get() = (argb ushr 8) and 0xFF

    /** 蓝通道 0–255。 */
    val blue: Int get() = argb and 0xFF

    /**
     * 源 atop 背叠合：本枚作底色，[over] 作半透明层叠在其上；[alpha] 为层不透明度 [0,1]。
     *
     * 〔口径〕等效通道 = over·α + 底色·(1−α)；alpha 通道同式叠合。毛玻璃 / 暖金辉光这类
     * 半透明叠层都先折算成等效不透明色，再进对比度校验——叠层后的真实观感才是校验对象。
     */
    fun blend(over: ColorToken, alpha: Float): ColorToken {
        val a = alpha.coerceIn(0f, 1f).toDouble()
        fun channel(back: Int, front: Int): Int =
            Math.round(front * a + back * (1.0 - a)).toInt().coerceIn(0, 255)
        val outAlpha = Math.round(over.alpha * a + this.alpha * (1.0 - a)).toInt().coerceIn(0, 255)
        return packArgb(
            outAlpha,
            channel(this.red, over.red),
            channel(this.green, over.green),
            channel(this.blue, over.blue),
        )
    }

    companion object {
        /** 纯黑：对比度校验的加深端点。 */
        val BLACK: ColorToken = packArgb(255, 0, 0, 0)

        /** 纯白：对比度校验的减淡端点。 */
        val WHITE: ColorToken = packArgb(255, 255, 255, 255)

        /** 按通道打包 ARGB；通道越界先夹到 0–255，不抛平台异常。 */
        fun packArgb(alpha: Int, red: Int, green: Int, blue: Int): ColorToken {
            val a = alpha.coerceIn(0, 255)
            val r = red.coerceIn(0, 255)
            val g = green.coerceIn(0, 255)
            val b = blue.coerceIn(0, 255)
            return ColorToken((a shl 24) or (r shl 16) or (g shl 8) or b)
        }

        /** 不透明色：alpha 固定 255。 */
        fun opaque(red: Int, green: Int, blue: Int): ColorToken =
            packArgb(255, red, green, blue)
    }
}
