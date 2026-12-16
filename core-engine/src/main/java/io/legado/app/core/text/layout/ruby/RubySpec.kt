package io.legado.app.core.text.layout.ruby

/**
 * 注音规格：正文字身字号、注音缩放比、注音离字身抬高上限。
 *
 * 〔为什么全部注入〕字号阶、主题换肤在上层；内核只做几何与比例裁决，换一套规格不改本包，
 * 同一份注音区间可在不同字号阶下重算落位。本件不持字体、不读资产、不联网。
 *
 * @property baseCharSizePx 正文字身字号（px）：注音比例以此为基准。
 * @property rubyScale 注音字号对正文的比例；合法区间 (0,1]，越界钳到边界并由 [clamped] 留痕。
 * @property maxRubyLiftPx 注音离正文上沿的最大抬高（px）：基线抬升归落位 / 绘制层引用，本件只存值。
 */
data class RubySpec(
    val baseCharSizePx: Float,
    val rubyScale: Float,
    val maxRubyLiftPx: Float,
) {

    /** 越界比例是否被钳：原始比例 ≤0 或 >1 即 true，供统计对账与验收回源。 */
    val clamped: Boolean

    /** 注音字号（px）：钳后比例 × 正文字号；不二次四舍五入，落位层取原值参与加法。 */
    val rubySizePx: Float

    init {
        val effective = when {
            // 上界：注音不大于正文，超过压回 1。
            rubyScale > MAX_SCALE -> MAX_SCALE
            // 下界：≤0 与 NaN 一并落到可读下限，不产零字号或非字号注音。
            rubyScale.isNaN() || rubyScale <= MIN_SCALE_FLOOR -> MIN_SCALE_FLOOR
            else -> rubyScale
        }
        clamped = effective != rubyScale
        rubySizePx = baseCharSizePx * effective
    }

    companion object {

        /** 合法上界：注音字号不得超过正文。 */
        const val MAX_SCALE: Float = 1f

        /** 可读下限：比例低于此值注音糊成一线；越界下界输入也落回此值，守住最小可读字形。 */
        const val MIN_SCALE_FLOOR: Float = 1f / 3f
    }
}
