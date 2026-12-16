package io.legado.app.core.text.layout.sidenote

/**
 * 页边可用宽裁决结果（不可变纯数据）。
 *
 * 〔口径〕可用宽 = min(maxMarginPx, pageW/2 − bodyInsetPx)；版心两侧各留一半页宽，再扣正文内边。
 * 可用宽 ≤0 标 [tooNarrow] 返 0：页边挤没了就别放批注，交上层缩小正文或换页，本层不硬塞。
 *
 * @property widthPx 页边可用宽 px；[tooNarrow] 或页宽非法时返 0。
 * @property invalid 页宽 ≤0 判非法；或 maxMarginPx ≤0 被兜底救回（输入本身非法）。
 * @property assumed maxMarginPx ≤0 回落 pageW/4，按兜底口径取值。
 * @property tooNarrow 可用宽 ≤0：页边无槽位，上层不得再按非零宽排批注。
 */
data class Margin(
    val widthPx: Float,
    val invalid: Boolean,
    val assumed: Boolean,
    val tooNarrow: Boolean,
) {

    companion object {

        /**
         * 算单侧页边可用宽。
         *
         * @param pageW 页宽 px；≤0 或非有限判 [invalid] 返 0。
         * @param bodyInsetPx 正文内边距 px；≤0 或非有限按 0 兜（内边缺失视同无内边）。
         * @param maxMarginPx 页边宽上限 px；≤0 或非有限判 [invalid]、回落 pageW/4 标 [assumed]。
         */
        fun margin(pageW: Float, bodyInsetPx: Float, maxMarginPx: Float): Margin {
            if (!pageW.isFinite() || pageW <= 0f) {
                return Margin(
                    widthPx = 0f,
                    invalid = true,
                    assumed = false,
                    tooNarrow = false,
                )
            }

            val inset = if (bodyInsetPx.isFinite() && bodyInsetPx > 0f) bodyInsetPx else 0f
            val maxInvalid = !maxMarginPx.isFinite() || maxMarginPx <= 0f
            val maxSafe = if (maxInvalid) pageW / 4f else maxMarginPx

            val room = pageW / 2f - inset
            val available = minOf(maxSafe, room)
            val tooNarrow = available <= 0f
            val width = if (tooNarrow) 0f else available

            return Margin(
                widthPx = width,
                invalid = maxInvalid,
                assumed = maxInvalid,
                tooNarrow = tooNarrow,
            )
        }
    }
}
