package io.legado.app.core.text.layout.sidenote

/**
 * 页边槽位溢出裁决结果（不可变纯数据）。
 *
 * 〔口径〕逐条算槽位下沿越出页高的高度：溢出条目数、总溢出高度、最大单条溢出。
 * 溢出为 0 标 [fits]；总溢出超页高一倍一半标 [heavy]——半页都塞不下说明该改版式，
 * 不是微调字号能救。pageH ≤0 判 [invalid]，返全溢出（每条都算越界），不留空态。
 *
 * @property overflowCount 越出页高的槽位条数。
 * @property totalOverflowHeightPx 越出页高的总高度 px。
 * @property maxSingleOverflowPx 最大单条越出高度 px。
 * @property fits 溢出为 0：本页边容得下。
 * @property heavy 总溢出高度 > 页高一半：版式级超载，交上层重排。
 * @property invalid 页高非法（≤0 或非有限）；此时计数按全溢出兜底。
 */
data class OverflowResult(
    val overflowCount: Int,
    val totalOverflowHeightPx: Float,
    val maxSingleOverflowPx: Float,
    val fits: Boolean,
    val heavy: Boolean,
    val invalid: Boolean,
) {

    companion object {

        /** 无槽位：容得下、无溢出，避免空页被误判超载。 */
        val Empty: OverflowResult = OverflowResult(0, 0f, 0f, fits = true, heavy = false, invalid = false)

        /**
         * 算槽位溢出量。
         *
         * @param slots [SideSlot] 落槽结果；空列表返 [Empty]。
         * @param pageH 页高 px；≤0 或非有限判 [invalid]，全部槽位按越界兜底。
         */
        fun overflow(slots: List<Slot>, pageH: Float): OverflowResult {
            if (slots.isEmpty()) return Empty

            if (!pageH.isFinite() || pageH <= 0f) {
                // 页高未知无法比较：整条按越界计，交上层补页高后重裁，不许静默当 fits。
                val total = slots.sumOf { it.heightPx.toDouble() }.toFloat()
                val maxSingle = slots.maxOf { it.heightPx }
                return OverflowResult(
                    overflowCount = slots.size,
                    totalOverflowHeightPx = total,
                    maxSingleOverflowPx = maxSingle,
                    fits = false,
                    heavy = false,
                    invalid = true,
                )
            }

            var count = 0
            var total = 0f
            var maxSingle = 0f
            for (slot in slots) {
                val over = slot.bottomPx - pageH
                if (over > 0f) {
                    count += 1
                    total += over
                    if (over > maxSingle) maxSingle = over
                }
            }

            val fits = count == 0
            val heavy = total > pageH / 2f
            return OverflowResult(
                overflowCount = count,
                totalOverflowHeightPx = total,
                maxSingleOverflowPx = maxSingle,
                fits = fits,
                heavy = heavy,
                invalid = false,
            )
        }
    }
}
