package io.legado.app.core.a2.fontuse2

/**
 * 字体回退选择结果。
 *
 * @param family 最终命中的字体名；[noFont] 时为系统默认标记
 * @param skipped 链上前被跳过的不可用个数；命中首项为 0
 * @param noFont true＝整条链全部不可用，回落系统默认
 */
data class FontChoice(val family: String, val skipped: Int, val noFont: Boolean)

/**
 * 字体回退链：按序取首个可用字体。
 *
 * 为什么命中判定只认调用方给的可用集：本层不读资产、不绑平台字体管理器，可用与否由
 * 上层测量器或包管理器回灌；本层只按顺序挑第一个在集内的名字，挑不到就回落系统默认。
 *
 * @param chain 字体名优先级链，靠前优先
 * @param available 可用字体名集合；不在集内视为不可用
 */
class Fallback(
    private val chain: List<String>,
    private val available: Set<String> = emptySet(),
) {

    val choice: FontChoice = resolve()

    private fun resolve(): FontChoice {
        chain.forEachIndexed { index, name ->
            if (name in available) return FontChoice(name, index, noFont = false)
        }
        return FontChoice(SYSTEM_DEFAULT, chain.size, noFont = true)
    }

    /** 最终字体名；等价于 choice.family，供上层直接装字体。 */
    fun chosen(): String = choice.family

    companion object {
        /** 全链缺失时的系统默认标记；真实默认字体由平台层解析。 */
        const val SYSTEM_DEFAULT = "system-default"
    }
}
