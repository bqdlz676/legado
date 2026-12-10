package io.legado.app.core.a2.font2

/**
 * 字体回退链（纯 JVM 内核，零平台依赖）。
 * 为什么回退判定不自带字形表：字形覆盖查询绑平台字体集，内核只做「按链顺序找第一支
 * 能覆盖的笔」，覆盖谓词由接线层注入；链走完仍无覆盖时出豆腐标记，绝不留空白字形。
 */
object Fallback {

    /** 豆腐标记：链空或全部缺字形时的占位符；空白渲染会让读者以为脱字，占位方块可被发现。 */
    const val TOFU: String = "□"

    /**
     * 回退回执（不可变纯数据）。
     * @param glyph 最终字形；命中为原字符，穷尽为 [TOFU]，永不为空串。
     * @param font 命中字体名；穷尽为 null。
     * @param chainIndex 命中字体在链中的下标；穷尽为 -1。
     * @param exhausted 链空或全链均不覆盖；true 时 [glyph] 必为 [TOFU]。
     */
    data class Resolution(
        val glyph: String,
        val font: String?,
        val chainIndex: Int,
        val exhausted: Boolean,
    )

    /**
     * 按链顺序解析一个字符。
     * @param ch 待覆盖字符。
     * @param chain 字体名回退链；首项为主字体，其后为逐级候补。
     * @param supports 覆盖谓词：接线层注入，回答「某字体是否含该字符字形」。
     */
    fun resolve(ch: Char, chain: List<String>, supports: (String, Char) -> Boolean): Resolution {
        if (chain.isEmpty()) {
            return Resolution(glyph = TOFU, font = null, chainIndex = -1, exhausted = true)
        }

        for ((index, font) in chain.withIndex()) {
            if (supports(font, ch)) {
                return Resolution(
                    glyph = ch.toString(),
                    font = font,
                    chainIndex = index,
                    exhausted = false,
                )
            }
        }

        return Resolution(glyph = TOFU, font = null, chainIndex = -1, exhausted = true)
    }
}
