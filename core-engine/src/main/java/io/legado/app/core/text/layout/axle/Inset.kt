package io.legado.app.core.text.layout.axle

/**
 * 可排正文矩形：左上 (x, y)、宽 w、高 h，纯几何，不读资产、不做绘制。
 *
 * @property x 左沿 x（不含卷边占位）。
 * @property y 上沿 y（不含上轴头与上留白）。
 * @property w 可排宽（px）。
 * @property h 可排高（px）。
 */
data class AxleRect(
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
) {
    /** 右沿 x 坐标（不含）。 */
    val right: Float get() = x + w

    /** 底沿 y 坐标（不含）。 */
    val bottom: Float get() = y + h

    /** 可排面积（px²）：宽高钳后相乘，供统计均值回源。 */
    val area: Float get() = w * h

    companion object {
        /** 空矩形：宽高恒 0，非法输入回落用，不被误读成「跑过一趟但版心为 0」。 */
        val Empty: AxleRect = AxleRect(0f, 0f, 0f, 0f)
    }
}

/**
 * 版心扣除回执：扣掉上下轴头、卷边与两处留白后的可排矩形 + 收口留痕。
 *
 * 〔口径〕竖向 = 页高 − 上轴头 − 下轴头 − 2·[AxleSpec.headGapPx]（上下各一段留白）；
 * 横向按卷边侧扣除卷边宽 + 一段 [AxleSpec.rollGapPx]；[AxleSide.NONE] 两侧都不扣横向。
 *
 * 〔边界〕页宽 / 页高 ≤0 判 [invalid] 返空矩形；扣除后可排宽或高 ≤0 判 [exhausted]，
 * 按比例把轴头 / 卷边缩到「刚好留一行」标 [shrunk]，返回尺寸恒为非负，绝不返负尺寸。
 */
data class AxleInset(
    /** 扣除后的可排矩形；invalid 时为 [AxleRect.Empty]。 */
    val rect: AxleRect,
    /** 页宽 / 页高缺失或非法，可排矩形不可信。 */
    val invalid: Boolean,
    /** 原始扣除后可排宽或高 ≤0，版心被轴 / 卷吃光。 */
    val exhausted: Boolean,
    /** 轴头 / 卷边已按比例缩到刚好留一行。 */
    val shrunk: Boolean,
) {

    companion object {
        /** 保一行缺省行高（px）：挤瘦后可排高 / 宽至少留一行方块字。 */
        const val DEFAULT_LINE_PX: Float = 20f

        /**
         * 按轴头规格与页尺寸结算可排矩形。
         *
         * @param spec 已钳制的轴头规格。
         * @param pageWidthPx 页宽（px）；≤0 或非有限判 [invalid] 返空矩形。
         * @param pageHeightPx 页高（px）；≤0 或非有限判 [invalid] 返空矩形。
         * @param lineHeightPx 保一行行高（px），缺省 [DEFAULT_LINE_PX]；挤瘦后可排面不低于此。
         */
        fun inset(
            spec: AxleSpec,
            pageWidthPx: Float,
            pageHeightPx: Float,
            lineHeightPx: Float = DEFAULT_LINE_PX,
        ): AxleInset {
            // 页体缺失：无法扣版心，判 invalid 返空矩形，不参与 exhausted 判定。
            if (!pageWidthPx.isFinite() || pageWidthPx <= 0f ||
                !pageHeightPx.isFinite() || pageHeightPx <= 0f
            ) {
                return AxleInset(
                    rect = AxleRect.Empty,
                    invalid = true,
                    exhausted = false,
                    shrunk = false,
                )
            }

            val line = lineHeightPx.coerceAtLeast(0f)

            var head = spec.headPx
            var tail = spec.tailPx
            var roll = spec.rollPx

            // 竖向：上轴头 + 上留白 + 下轴头 + 下留白。
            var availH = pageHeightPx - head - tail - 2f * spec.headGapPx

            // 横向：卷边侧扣卷边 + 横向留白；NONE 两侧都不扣。
            var availW = pageWidthPx
            when (spec.side) {
                AxleSide.RIGHT -> availW = pageWidthPx - roll - spec.rollGapPx
                AxleSide.LEFT -> availW = pageWidthPx - roll - spec.rollGapPx
                AxleSide.NONE -> Unit
            }

            val exhausted = availW <= 0f || availH <= 0f
            var shrunk = false

            if (exhausted) {
                // 挤瘦：竖向把上下轴头按同一比例缩到刚好留一行；上下比例保持不变形。
                if (availH <= 0f) {
                    val targetH = line.coerceAtMost(pageHeightPx)
                    val gapUsed = 2f * spec.headGapPx
                    val occupant = head + tail
                    val room = (pageHeightPx - gapUsed - targetH).coerceAtLeast(0f)
                    if (occupant > 0f) {
                        val ratio = (room / occupant).coerceIn(0f, 1f)
                        head *= ratio
                        tail *= ratio
                    } else {
                        head = 0f
                        tail = 0f
                    }
                    availH = pageHeightPx - head - tail - gapUsed
                    shrunk = true
                }
                // 横向：卷边按比例缩到刚好留一行宽。
                if (availW <= 0f) {
                    val targetW = line.coerceAtMost(pageWidthPx)
                    val room = (pageWidthPx - spec.rollGapPx - targetW).coerceAtLeast(0f)
                    if (roll > 0f) {
                        val ratio = (room / roll).coerceIn(0f, 1f)
                        roll *= ratio
                    } else {
                        roll = 0f
                    }
                    availW = pageWidthPx - roll - spec.rollGapPx
                    shrunk = true
                }
            }

            // 兜底：任何残留负宽 / 高压到 0，可排面绝不返负尺寸。
            availW = availW.coerceAtLeast(0f)
            availH = availH.coerceAtLeast(0f)

            val x = if (spec.side == AxleSide.LEFT) roll + spec.rollGapPx else 0f
            val y = head + spec.headGapPx
            val rect = AxleRect(x = x, y = y, w = availW, h = availH)

            return AxleInset(
                rect = rect,
                invalid = false,
                exhausted = exhausted,
                shrunk = shrunk,
            )
        }
    }
}
