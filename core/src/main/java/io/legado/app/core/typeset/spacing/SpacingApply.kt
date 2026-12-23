package io.legado.app.core.typeset.spacing

/**
 * 对一串文本算出相邻字符间距序列：序列长度 = 字符数 − 1；
 * 空串或单字返回空数组。间距先按 [SpacingRule] 取值，再过 [SpacingClamp] 保护。
 *
 * 字符按码点计（代理对一个字位）；本层只出数值序列，不做折行与渲染。
 */
object SpacingApply {

    /** 文本 → 相邻间距序列；[fontSize] / [tier] 口径交规则层与保护层。 */
    fun sequence(text: String, fontSize: Float, tier: Tier = Tier.QUARTER): FloatArray {
        val kinds = text.codePoints().toArray().map { CharKind.classify(it) }.toList()
        return sequence(kinds, fontSize, tier)
    }

    /** 已归类的类别序列 → 相邻间距序列；便于上层先归类再复用。 */
    fun sequence(kinds: List<Kind>, fontSize: Float, tier: Tier = Tier.QUARTER): FloatArray {
        if (kinds.size <= 1) return FloatArray(0)
        val out = FloatArray(kinds.size - 1)
        for (i in out.indices) {
            val raw = SpacingRule.spacing(kinds[i], kinds[i + 1], fontSize, tier)
            out[i] = SpacingClamp.apply(raw, fontSize)
        }
        return out
    }

    /** 间距序列总长，供一行留痕汇总。 */
    fun total(spacings: FloatArray): Float = spacings.sum()
}
