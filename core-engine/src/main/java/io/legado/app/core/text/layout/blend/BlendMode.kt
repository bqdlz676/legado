package io.legado.app.core.text.layout.blend

/**
 * 通道混合模式：绢帛底纹上叠墨迹、暖金辉光叠磨砂玻璃、印章压字，先按模式混通道再走 alpha。
 *
 * 〔口径〕每条 [blend] 只吃 0..255 整数通道，输出钳 0..255；全程整数运算，不引入浮点
 * 除零：底色 0 / 255 端点由分支兜底，不得出 NaN 或抛异常。
 */
enum class BlendMode {

    /** 直接取上层，不做底色作用。 */
    NORMAL,

    /** 正片叠底：两通道相乘除 255；白底色 (255) 不改变上层，黑底色 (0) 压成黑。 */
    MULTIPLY,

    /** 滤色：两反相相乘再反相；黑底色 (0) 不改变上层，亮部透出。 */
    SCREEN,

    /** 叠加：暗底走叠底、亮底走滤色，按底色明暗分流。 */
    OVERLAY,

    /** 柔光：整数近似，上层暗压暗、上层亮提亮；端点由外层钳制兜底。 */
    SOFT_LIGHT;

    /** 单通道混合：[base] 底色通道、[top] 上层通道，返回钳后 0..255。 */
    fun blend(base: Int, top: Int): Int {
        val b = base.coerceIn(0, 255)
        val t = top.coerceIn(0, 255)
        val out = when (this) {
            NORMAL -> t
            MULTIPLY -> b * t / 255
            SCREEN -> 255 - (255 - b) * (255 - t) / 255
            OVERLAY -> overlay(b, t)
            SOFT_LIGHT -> softLight(b, t)
        }
        return out.coerceIn(0, 255)
    }

    /** 叠加分流：暗底 (b ≤ 127) 走叠底项，亮底走滤色项；两端点都有定义不除零。 */
    private fun overlay(b: Int, t: Int): Int =
        if (b <= 127) {
            // b=0 时整项为 0，无分母可除；乘式不产生越界。
            2 * b * t / 255
        } else {
            // b=255 时余项 (255−b)=0，整项落 255，分支天然兜底。
            255 - 2 * (255 - b) * (255 - t) / 255
        }

    /** 柔光整数近似：上层暗 (t ≤ 127) 按 2t/255 压暗；上层亮则在底色上提一档。 */
    private fun softLight(b: Int, t: Int): Int =
        if (t <= 127) {
            // b=0 落 0；b=255 落 2t ≤ 254，不越界。
            b * (2 * t) / 255
        } else {
            // 提亮项与底色加权相加；越界值由 [blend] 外层钳制兜底。
            b * (510 - 2 * t) / 255 + 2 * (t - 127)
        }

    companion object {

        /** 名称解码结果：命中模式 + 未命中回落标记，供统计脏模式名规模。 */
        data class Decoded(val mode: BlendMode, val invalid: Boolean)

        /**
         * 按名称解码；空名 / 未知名回落 [NORMAL] 并标 [Decoded.invalid]，
         * 不在此处抛异常，调用方按标记回源排查。
         */
        fun decode(name: String?): Decoded {
            if (name == null) return Decoded(NORMAL, invalid = true)
            val key = name.trim().uppercase()
            val hit = entries.firstOrNull { it.name == key }
            return if (hit == null) Decoded(NORMAL, invalid = true) else Decoded(hit, invalid = false)
        }
    }
}
