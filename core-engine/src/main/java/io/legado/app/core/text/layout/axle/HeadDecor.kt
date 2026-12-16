package io.legado.app.core.text.layout.axle

/**
 * 轴头装饰可用区回执：绦带 / 题签占位矩形 + 相交 / 裁边 / 不可装饰留痕。
 *
 * 〔口径〕装饰只占上轴头横带，与正文同宽、左沿对齐；本件只给可用区，不画纹样、不排字。
 *
 * 〔边界〕装饰区与正文矩形相交时判 [overlap]，把装饰高度压到不相交标 [trimmed]；
 * 轴头高低于可注入最小装饰高判 [noDecor]——宁可不做装饰，也不压到正文。
 */
data class HeadDecor(
    /** 装饰可用矩形；noDecor 时为 [AxleRect.Empty]。 */
    val rect: AxleRect,
    /** 装饰区原始下沿探进正文矩形上沿。 */
    val overlap: Boolean,
    /** 装饰高度已压到与正文不相交。 */
    val trimmed: Boolean,
    /** 轴头太矮，本轮不出装饰。 */
    val noDecor: Boolean,
) {

    companion object {
        /** 可注入最小装饰高（px）：轴头低于此档放弃装饰，不给半条压字的绦带。 */
        const val MIN_DECOR_PX: Float = 8f

        /**
         * 按轴头规格与正文矩形结算装饰可用区。
         *
         * @param spec 轴头规格。
         * @param textRect 正文可排矩形；装饰与之同宽、左沿对齐。
         * @param minDecorPx 可注入最小装饰高，缺省 [MIN_DECOR_PX]。
         */
        fun decor(
            spec: AxleSpec,
            textRect: AxleRect,
            minDecorPx: Float = MIN_DECOR_PX,
        ): HeadDecor {
            // 版心为空：装饰没有对齐参照，不做。
            if (textRect.w <= 0f || textRect.h <= 0f) {
                return HeadDecor(
                    rect = AxleRect.Empty,
                    overlap = false,
                    trimmed = false,
                    noDecor = true,
                )
            }

            // 轴头太矮：留白都不够，直接放弃装饰，不在轴头里挤一条压字的纹。
            if (spec.headPx < minDecorPx) {
                return HeadDecor(
                    rect = AxleRect.Empty,
                    overlap = false,
                    trimmed = false,
                    noDecor = true,
                )
            }

            // 装饰区初占整条上轴头；与正文 [textRect.y] 比较是否相交。
            val rawHead = spec.headPx
            val overlap = rawHead > textRect.y
            // 相交则把装饰下沿收到正文上沿之上；不相交则保留整条轴头高。
            val decorH = if (overlap) textRect.y.coerceAtLeast(0f) else rawHead
            val rect = AxleRect(x = textRect.x, y = 0f, w = textRect.w, h = decorH)

            return HeadDecor(
                rect = rect,
                overlap = overlap,
                trimmed = overlap,
                noDecor = false,
            )
        }
    }
}
