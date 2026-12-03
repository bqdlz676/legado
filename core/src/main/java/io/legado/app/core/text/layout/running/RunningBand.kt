package io.legado.app.core.text.layout.running

/**
 * 页眉页脚带规格（不可变纯数据）：两条带高、呼吸间距、书写方向、两条带开关。
 *
 * 〔为什么归 core〕占位高度裁决是纯计算，不触碰 View / Paint；上层排版层只消费钳后的
 * 有效高度，坏参数在本件内回落，不抛异常、不留空态。
 *
 * 〔钳制口径〕
 *  - [headerH] / [footerH] <0 或非有限：页带负高无法成面，判 [invalid] 钳 0。
 *  - [gutterH] 是页带与正文之间的呼吸间距，<0 等于把正文往带里拽、语义反转，钳 0 标
 *    [clamped]；呼吸只调松紧，不参与非法高度判据。
 *  - [showHeader] = false 时页眉已关，[headerH] 必须归 0 并标 [suppressedHeader]：
 *    关了还占位会让正文白掉一块；页脚同理走 [suppressedFooter]。
 *
 * 〔纯度承诺〕无 IO、无 clock、无随机；同一实例两次取有效字段必得同一结果。
 */
data class RunningBand(
    /** 有效页眉带高（px）：关页眉后恒为 0。 */
    val headerH: Float,
    /** 有效页脚带高（px）：关页脚后恒为 0。 */
    val footerH: Float,
    /** 页带与正文之间的呼吸间距（px）：上下各一段，扣除时翻倍。 */
    val gutterH: Float,
    /** 竖排标记：竖排时页眉分区由左右转为上下。 */
    val vertical: Boolean,
    /** 页眉开关：false 时页眉不占位。 */
    val showHeader: Boolean,
    /** 页脚开关：false 时页脚不占位。 */
    val showFooter: Boolean,
    /** 页眉 / 页脚带高原始值非法（<0 或非有限）。 */
    val invalid: Boolean,
    /** 页眉被开关关掉，占位已归零。 */
    val suppressedHeader: Boolean,
    /** 页脚被开关关掉，占位已归零。 */
    val suppressedFooter: Boolean,
    /** 呼吸间距被钳过。 */
    val clamped: Boolean,
) {

    /** 被关掉的页带数（0 / 1 / 2）：供统计快照回源。 */
    val suppressedBandCount: Int
        get() = (if (suppressedHeader) 1 else 0) + (if (suppressedFooter) 1 else 0)

    /** 任一条带被关掉即为 true：回执层汇总留痕用。 */
    val suppressed: Boolean
        get() = suppressedHeader || suppressedFooter

    companion object {

        /**
         * 由原始规格拼页带；高度按口径钳制，钳制与关闭留痕。
         *
         * @param headerH 页眉带高（px）；<0 或非有限判 [invalid] 钳 0。
         * @param footerH 页脚带高（px）；<0 或非有限判 [invalid] 钳 0。
         * @param gutterH 呼吸间距（px）；<0 或非有限钳 0 标 [clamped]。
         * @param vertical 竖排标记。
         * @param showHeader 页眉开关；false 时页眉高归 0 标 [suppressedHeader]。
         * @param showFooter 页脚开关；false 时页脚高归 0 标 [suppressedFooter]。
         */
        fun of(
            headerH: Float,
            footerH: Float,
            gutterH: Float,
            vertical: Boolean,
            showHeader: Boolean,
            showFooter: Boolean,
        ): RunningBand {
            val headerInvalid = !headerH.isFinite() || headerH < 0f
            val footerInvalid = !footerH.isFinite() || footerH < 0f
            val safeHeader = if (headerInvalid) 0f else headerH
            val safeFooter = if (footerInvalid) 0f else footerH

            val gutterClamped = !gutterH.isFinite() || gutterH < 0f
            val safeGutter = if (gutterClamped) 0f else gutterH

            val suppressedHeader = !showHeader
            val suppressedFooter = !showFooter
            // 关了的带不再保留任何占位，避免正文被一块看不见的白边挤走。
            val finalHeader = if (suppressedHeader) 0f else safeHeader
            val finalFooter = if (suppressedFooter) 0f else safeFooter

            return RunningBand(
                headerH = finalHeader,
                footerH = finalFooter,
                gutterH = safeGutter,
                vertical = vertical,
                showHeader = showHeader,
                showFooter = showFooter,
                invalid = headerInvalid || footerInvalid,
                suppressedHeader = suppressedHeader,
                suppressedFooter = suppressedFooter,
                clamped = gutterClamped,
            )
        }
    }
}
