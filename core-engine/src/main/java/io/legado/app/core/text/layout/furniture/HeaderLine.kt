package io.legado.app.core.text.layout.furniture

/**
 * 书眉线：与版心等宽，距版心上缘偏移可注入；天头不足时线压到正文第一行上，
 * 标 [tightFit] 并给出当前天头能让出的最小偏移 [minOffset]。
 *
 * 〔口径〕
 *  - 线宽恒等于版心宽，左沿与版心左沿对齐，不随书眉文字长短伸缩。
 *  - 期望偏移装不下书眉文字带 + 间隙 + 线粗时，偏移回收到最小可用值；线贴到
 *    版心上缘即视为压到第一行正文，[tightFit] 记 `true`。
 *  - [minOffset] 是天头高度扣掉文字带 / 间隙 / 线粗后的剩余量，钳到 0；上层可据此
 *    反推是否要缩书眉字号或再压天头。
 */
data class HeaderLine(
    val rect: FurnitureRect,
    val tightFit: Boolean,
    val minOffset: Float,
) {

    companion object {

        /**
         * 求解书眉线落位。
         *
         * @param core 版心矩形；线宽恒取 `core.width`，左沿取 `core.x`。
         * @param requestedOffset 期望线距版心上缘的偏移（线的上沿到版心上缘）。
         * @param thickness 线粗。
         * @param headerBandHeight 天头可用高：页面顶到版心上缘。
         * @param headerTextHeight 天头内书眉文字带高；没有书眉文字传 0。
         * @param gap 文字带下沿与线之间的空隙。
         */
        fun solve(
            core: FurnitureRect,
            requestedOffset: Float,
            thickness: Float,
            headerBandHeight: Float,
            headerTextHeight: Float = 0f,
            gap: Float = 0f,
        ): HeaderLine {
            val minOffset = (headerBandHeight - headerTextHeight - gap - thickness)
                .coerceAtLeast(0f)
            val tightFit = requestedOffset > minOffset
            val offset = minOf(requestedOffset, minOffset).coerceAtLeast(0f)
            val rect = FurnitureRect(
                x = core.x,
                y = core.y - offset - thickness,
                width = core.width,
                height = thickness,
            )
            return HeaderLine(rect = rect, tightFit = tightFit, minOffset = minOffset)
        }
    }
}
