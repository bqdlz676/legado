package io.legado.app.core.search.suggest.mix

/**
 * 一次给几条建议：按输入长度分档 3 / 5 / 8，上限保护。
 *
 * 为什么按长度分档：短输入歧义大，少给几条避免下拉过长；输入越长意图越明确，可多铺候选。
 * 档位与硬上限钉死在本件，调用方不得再自造条数；外部传入的原始条数经 [clamp] 夹回
 * 0..[MAX]，防越界配置把下拉撑爆。长度为负按 0 处理。
 */
object SuggestBudget {

    /** 短输入档：0–2 字。 */
    const val TIER_SHORT: Int = 3

    /** 中输入档：3–5 字。 */
    const val TIER_MID: Int = 5

    /** 长输入档：6 字及以上。 */
    const val TIER_LONG: Int = 8

    /** 条数硬上限；即长档，任何路径不得超过。 */
    const val MAX: Int = TIER_LONG

    /**
     * 按输入长度定条数。
     *
     * @param inputLength 当前输入长度；负长度按 0 计
     */
    fun budget(inputLength: Int): Int {
        val len = if (inputLength < 0) 0 else inputLength
        return when {
            len <= 2 -> TIER_SHORT
            len <= 5 -> TIER_MID
            else -> TIER_LONG
        }
    }

    /** 上限保护：外部原始条数夹到 0..[MAX]；≤ 0 落 0，超 MAX 落 MAX。 */
    fun clamp(raw: Int): Int = when {
        raw <= 0 -> 0
        raw > MAX -> MAX
        else -> raw
    }
}
