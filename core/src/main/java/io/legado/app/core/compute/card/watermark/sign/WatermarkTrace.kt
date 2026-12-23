package io.legado.app.core.compute.card.watermark.sign

import io.legado.app.core.compute.card.watermark.mark.WatermarkKind

/**
 * 为什么需要它：一次水印计算要留下不可变留痕——类型、平铺格数、剔除格数、是否需要降档；
 * 供导出预算与验收核对，不留可变计数器。
 */
data class WatermarkTrace(
    val kind: WatermarkKind,
    val totalCells: Int,
    val skippedCells: Int,
    /** 是否需要降档（缩字号 / 减格 / 降不透明度）。 */
    val downgradeNeeded: Boolean,
) {
    companion object {
        /** 空留痕：角标档、零格、无需降档。 */
        val EMPTY: WatermarkTrace = WatermarkTrace(WatermarkKind.CornerStamp, 0, 0, downgradeNeeded = false)

        /** 汇总一次计算留痕；格数负数值钳 0。 */
        fun of(
            kind: WatermarkKind,
            totalCells: Int,
            skippedCells: Int,
            downgradeNeeded: Boolean,
        ): WatermarkTrace = WatermarkTrace(
            kind = kind,
            totalCells = totalCells.coerceAtLeast(0),
            skippedCells = skippedCells.coerceAtLeast(0),
            downgradeNeeded = downgradeNeeded,
        )
    }
}
