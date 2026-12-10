package io.legado.app.core.nightdim.tone

/**
 * 亮度下限保护：只夹亮度通道，色温/对比度保持原样，避免把暖色当亮度一起压掉。
 */
object ToneClamp {

    /**
     * @param t 待保护曲线。
     * @param min 亮度下限，默认 8：再低会糊成黑块，保留最低可读亮度。
     * @param max 亮度上限，默认 100：封顶防止亮度溢出纯白。
     */
    fun apply(t: ToneCurve, min: Int = 8, max: Int = 100): ToneCurve {
        // 上下限自身先归一：min 不允许低于 0，max 不允许低于 min。
        val lo = if (min < 0) 0 else if (min > 100) 100 else min
        val hi = if (max < lo) lo else if (max > 100) 100 else max

        // 亮度单独夹紧；warmth/contrast 原样透传——色温不受亮度夹紧影响。
        val brightness = when {
            t.brightness < lo -> lo
            t.brightness > hi -> hi
            else -> t.brightness
        }
        return ToneCurve(brightness, t.warmth, t.contrast)
    }
}
