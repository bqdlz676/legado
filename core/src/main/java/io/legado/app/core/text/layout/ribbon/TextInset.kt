package io.legado.app.core.text.layout.ribbon

/**
 * 文字内框内缩结果：两端对称内缩量、方向标记与芯边余量。
 *
 * 〔方向口径〕横排内缩左右，[lead] 为左、[trail] 为右；[vertical] 为 true 时带子横过来，
 * 内缩改上下，[lead] 为上、[trail] 为下。两端对称，故 [lead] 恒等于 [trail]。
 *
 * @property lead 起始向内缩进（px）：横排左 / 竖排上。
 * @property trail 收尾向内缩进（px）：横排右 / 竖排下。
 * @property vertical 内缩是否已改为上下方向。
 * @property availableSpanPx 芯边余量（px）：以带高为基准，扣掉两端内缩后的最小可见边；
 *   带长方向的文字余量由 [RibbonFit] 按可用宽另扣，本件不重复算带长。
 * @property collapsed 芯边余量 ≤0、装饰已把芯区挤死时为 true。
 */
data class TextInset(
    val lead: Float,
    val trail: Float,
    val vertical: Boolean,
    val availableSpanPx: Float,
    val collapsed: Boolean,
) {

    /** 单侧内缩量：两端对称，取任一端即可。 */
    val insetPx: Float get() = lead

    companion object {
        /**
         * 文字内框核算：内缩取斜切角与燕尾进深中较大者——切角与燕尾任一边吃掉的端部空间，
         * 文字都不得越出，故内宽须按两者最大值让位，而不是两者之和叠加。
         */

        /**
         * 算内缩。
         *
         * @param spec 已钳制规格。
         * @param vertical true 时内缩改上下方向。
         */
        fun inset(spec: RibbonSpec, vertical: Boolean = false): TextInset {
            val m = maxOf(spec.cutPx, spec.tailPx)
            val available = spec.heightPx - 2f * m
            return TextInset(
                lead = m,
                trail = m,
                vertical = vertical,
                availableSpanPx = available,
                collapsed = available <= 0f,
            )
        }
    }
}

