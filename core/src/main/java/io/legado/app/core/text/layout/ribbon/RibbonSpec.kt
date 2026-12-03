package io.legado.app.core.text.layout.ribbon

/**
 * 绶带标签规格（不可变纯数据）：带高、斜切角进深、燕尾进深、带长上限。
 *
 * 〔为什么归 core〕几何参数裁决是纯计算，不触碰 View / Paint / 时钟；上层标签层只消费
 * 钳后的有效尺寸，坏参数在本件内回落，不抛异常、不留空态。
 *
 * 〔钳制口径〕坏配置不抛，按最小有效档落版——标签是标题旁的装饰，坏规格不该拖垮排版链路；
 * 被钳过的原始参数在 [clamped] 留痕，回执可回源。
 *  - [heightPx] ≤0 或非有限：钳到 [DEFAULT_HEIGHT]；带高是整条绶带的芯区基准，负高无法成面。
 *  - [cutPx] <0 钳 0；> 钳后带高则钳到带高；斜切角进深超过带高会让斜边比竖边还长、角度
 *    过平甚至自交，故上界锁在带高以内。
 *  - [tailPx] <0 钳 0；燕尾是端部内凹进深，负值等于外凸，语义反转，直接归零。
 *  - [maxWidthPx] ≤0 或非有限：钳到 [DEFAULT_MAX_WIDTH]；带长上限缺失时给一个宽档兜底，
 *    避免无界拉伸把标题顶出版心。
 *
 * 〔纯度承诺〕无 IO、无 clock、无随机；同一实例两次取有效字段必得同一结果。
 */
data class RibbonSpec(
    /** 有效带高（px）：钳后值，轮廓与内缩只认本值。 */
    val heightPx: Float,
    /** 有效斜切角水平进深（px）：两端顶 / 底沿相对燕尾翼角的内退量。 */
    val cutPx: Float,
    /** 有效燕尾水平进深（px）：端部 V 凹口向带内的凹进量。 */
    val tailPx: Float,
    /** 有效带长上限（px）：文字所需宽超过本值时轮廓截到本值。 */
    val maxWidthPx: Float,
    /** 任一原始参数被钳制过即为 true；回执据此回源坏配置。 */
    val clamped: Boolean,
) {

    companion object {
        /** 带高缺省档（px）：坏高度回落到此档，保证芯区仍能排下一行小字。 */
        const val DEFAULT_HEIGHT: Float = 28f

        /** 带长上限缺省档（px）：上限缺失时的宽档兜底，留待上层按版心再压。 */
        const val DEFAULT_MAX_WIDTH: Float = 1000f

        /**
         * 由原始规格拼绶带；尺寸按口径钳制，钳制过留 [clamped] 痕。
         *
         * @param heightPx 带高（px）；≤0 或非有限钳到 [DEFAULT_HEIGHT]。
         * @param cutPx 斜切角进深（px）；<0 钳 0，>带高钳到带高。
         * @param tailPx 燕尾进深（px）；<0 钳 0。
         * @param maxWidthPx 带长上限（px）；≤0 或非有限钳到 [DEFAULT_MAX_WIDTH]。
         */
        fun of(
            heightPx: Float,
            cutPx: Float,
            tailPx: Float,
            maxWidthPx: Float,
        ): RibbonSpec {
            val heightClamped = !heightPx.isFinite() || heightPx <= 0f
            val safeHeight = if (heightClamped) DEFAULT_HEIGHT else heightPx

            val cutNegative = !cutPx.isFinite() || cutPx < 0f
            val cutTooTall = cutPx > safeHeight
            val cutClamped = cutNegative || cutTooTall
            val safeCut = when {
                cutNegative -> 0f
                cutTooTall -> safeHeight
                else -> cutPx
            }

            val tailClamped = !tailPx.isFinite() || tailPx < 0f
            val safeTail = if (tailClamped) 0f else tailPx

            val maxClamped = !maxWidthPx.isFinite() || maxWidthPx <= 0f
            val safeMax = if (maxClamped) DEFAULT_MAX_WIDTH else maxWidthPx

            return RibbonSpec(
                heightPx = safeHeight,
                cutPx = safeCut,
                tailPx = safeTail,
                maxWidthPx = safeMax,
                clamped = heightClamped || cutClamped || tailClamped || maxClamped,
            )
        }

        /** 默认规格：带高 28、无切角无燕尾、宽档上限，供上层缺省取用。 */
        fun default(): RibbonSpec = of(DEFAULT_HEIGHT, 0f, 0f, DEFAULT_MAX_WIDTH)
    }
}
