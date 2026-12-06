package io.legado.app.core.emptystate.skeleton.shape

/**
 * 骨架块数对账：块数不足以填满可用高时补行，超出时裁掉末尾整块；两种口径都只按整块出入，
 * 绝不留下半截块。
 *
 * 为什么补行与裁尾放在同一处：布局层只按期望行数落位，容量由可用高决定；若各页面自己数块，
 * 会出现一边补半行、一边切半块的参差。收口在此后，补行接续行序与固定比例序列，裁尾只取前 N
 * 整块，几何不重算。
 */
object BoneFit {

    /**
     * 按可用高与字号档算出能整块容纳的行数；高度不足一行兜底 1 行，不返 0 行骨架。
     */
    fun rowsThatFit(availableHeight: Int, tier: BoneTextTier): Int {
        val slot = (tier.lineHeight + tier.rowGap).coerceAtLeast(1)
        val height = availableHeight.coerceAtLeast(0)
        return (height / slot).coerceAtLeast(1)
    }

    /**
     * 把既有块组对账到容量：
     * - 超出：裁掉末尾整块，只保留前 [capacity] 块，不切出半块；
     * - 不足：按行序接续补 [BoneKind.BodyLine] 整行，宽走固定比例序列；
     * - 相等：原样返回。
     *
     * @param blocks 已落位的骨架块，按行序排列。
     * @param capacity 整块容量，由 [rowsThatFit] 得出；≤0 兜底为 1。
     * @param availableWidth 补行块的可用宽，比例换算用。
     * @param tier 字号档，补行块的行高与行距取此档。
     */
    fun fit(
        blocks: List<BoneBlock>,
        capacity: Int,
        availableWidth: Int,
        tier: BoneTextTier,
    ): List<BoneBlock> {
        val cap = capacity.coerceAtLeast(1)

        // 超出：裁尾整块，末尾不画半块。
        if (blocks.size > cap) return blocks.take(cap)
        if (blocks.size == cap) return blocks

        // 不足：接续补整行；行序从既有块数起，宽沿固定比例序列循环。
        val width = availableWidth.coerceAtLeast(BoneLayout.MIN_BLOCK_WIDTH)
        val slot = tier.lineHeight + tier.rowGap
        return buildList {
            addAll(blocks)
            var row = blocks.size
            while (size < cap) {
                val ratio = BoneLayout.BODY_RATIOS[row % BoneLayout.BODY_RATIOS.size]
                val blockWidth = (width * ratio).toInt()
                    .coerceIn(BoneLayout.MIN_BLOCK_WIDTH, width)
                add(
                    BoneBlock(
                        kind = BoneKind.BodyLine,
                        row = row,
                        x = 0,
                        y = row * slot,
                        width = blockWidth,
                        height = tier.lineHeight,
                    ),
                )
                row++
            }
        }
    }
}
