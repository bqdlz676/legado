package io.legado.app.core.text.layout.colophon

/** 印章矩形：左上角坐标 + 边长（px，方形印面）。 */
data class SealRect(val x: Int, val y: Int, val sizePx: Int)

/**
 * 印章贴位回执：落位矩形、越框向内钳标记、与落款重叠向下让位标记、原始候选越界标记（统计用）。
 *
 * @property clamped 候选位越出版框、已向内钳回。
 * @property shifted 贴位与落款矩形相交、已下移到落款块下沿让位。
 * @property outOfBounds 原始候选位是否越框；与 [clamped] 分开记账，供统计层单列印章越界次数。
 */
data class SealAnchorResult(
    val rect: SealRect,
    val clamped: Boolean,
    val shifted: Boolean,
    val outOfBounds: Boolean,
)

/**
 * 钤印贴位：印章左上角贴落款末字右下；越出版框向内钳回；与落款矩形重叠则下移到落款块
 * 下沿让位。本件只算贴位坐标，不画朱印、不做章面内排字。
 */
object SealAnchor {

    /**
     * 推印章贴位。
     *
     * @param block 落款块回执；末字取字格序列读序最后一格。
     * @param spec 排版规格；印宽取规格钳定值。
     * @param pageW 版心宽（px）。
     * @param pageH 版心高（px）。
     */
    fun anchor(
        block: SignatureBlockResult,
        spec: ColophonSpec,
        pageW: Int,
        pageH: Int,
    ): SealAnchorResult {
        val seal = spec.sealSizePx
        val last = block.cells.lastOrNull()
        val idealX = last?.let { it.x + it.widthPx } ?: (block.blockX + block.blockWidthPx)
        val idealY = last?.let { it.y + it.heightPx } ?: (block.blockY + block.blockHeightPx)

        val outOfBounds = idealX < 0 || idealY < 0 ||
            (seal > 0 && (idealX + seal > pageW || idealY + seal > pageH))

        var x = idealX
        var y = idealY
        var clamped = false

        if (x < 0) {
            x = 0
            clamped = true
        }
        if (y < 0) {
            y = 0
            clamped = true
        }
        if (pageW > 0 && x + seal > pageW) {
            x = pageW - seal
            clamped = true
        }
        if (pageH > 0 && y + seal > pageH) {
            y = pageH - seal
            clamped = true
        }
        // 印面比版心还大时钳回沿仍为负：兜到 0，越界事实已记 [outOfBounds]，交上层降档印宽。
        if (x < 0) x = 0
        if (y < 0) y = 0

        var shifted = false
        if (intersects(block, x, y, seal)) {
            // 重叠只向下让位：落到落款块下沿，不向左/右挤字；让位后仍越框再向内钳。
            y = block.blockY + block.blockHeightPx
            shifted = true
            if (pageH > 0 && y + seal > pageH) {
                y = pageH - seal
                clamped = true
            }
            if (y < 0) y = 0
        }

        return SealAnchorResult(
            rect = SealRect(x = x, y = y, sizePx = seal),
            clamped = clamped,
            shifted = shifted,
            outOfBounds = outOfBounds,
        )
    }

    /** 半开区间相交：含左/上沿、不含右/下沿，角相贴不算重叠。 */
    private fun intersects(block: SignatureBlockResult, x: Int, y: Int, seal: Int): Boolean {
        if (block.blockWidthPx <= 0 || block.blockHeightPx <= 0) return false
        val overlapX = x < block.blockX + block.blockWidthPx && x + seal > block.blockX
        val overlapY = y < block.blockY + block.blockHeightPx && y + seal > block.blockY
        return overlapX && overlapY
    }
}
