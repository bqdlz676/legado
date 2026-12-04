package io.legado.app.core.text.layout.sidenote

/**
 * 页边批注层只读统计快照：批注数、四方位各自数、八类收口标记次数、平均 / 最大槽高、
 * 总溢出高度、被顺延批注数。
 *
 * 〔记账口径〕快照由一批批注 + 一次页边宽裁决 + 一次槽位分配 + 一次溢出裁决汇总而成；
 * 只累加计数与占高，占高取均值与最大；空序列记 [Empty]，不除零。快照只读，不回写排布裁决。
 *
 * @property noteCount 入参批注总数（含锚行非法被跳过者，供回源对账）。
 * @property leftCount 落左页边批注数。
 * @property rightCount 落右页边批注数。
 * @property innerCount 落订口内边批注数。
 * @property outerCount 落翻口外边批注数。
 * @property invalidCount 判非法次数（锚行 / 尺寸 / 方位任一非法）。
 * @property assumedCount 按兜底口径回落次数（方位归位 / 尺寸回落 / 页边上限回落）。
 * @property clampedCount 锚定字位被钳 0 次数。
 * @property tooNarrowCount 页边可用宽 ≤0 次数（0 / 1，整页一次裁决）。
 * @property spillCount 被顺延挤离锚行的槽位数。
 * @property tooWideCount 需求宽度超页边可用宽的槽位数。
 * @property fitsCount 本页边容得下的裁决次数（0 / 1）。
 * @property heavyCount 总溢出超页高一半的版式超载次数（0 / 1）。
 * @property averageSlotHeightPx 平均槽高 px；无槽位记 0。
 * @property maxSlotHeightPx 最大槽高 px；无槽位记 0。
 * @property totalOverflowHeightPx 越出页高的总高度 px。
 * @property displacedCount 被顺延批注数：与 [spillCount] 同口径，单列供分页层续排回查。
 */
data class SideNoteStats(
    val noteCount: Int,
    val leftCount: Int,
    val rightCount: Int,
    val innerCount: Int,
    val outerCount: Int,
    val invalidCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val tooNarrowCount: Int,
    val spillCount: Int,
    val tooWideCount: Int,
    val fitsCount: Int,
    val heavyCount: Int,
    val averageSlotHeightPx: Float,
    val maxSlotHeightPx: Float,
    val totalOverflowHeightPx: Float,
    val displacedCount: Int,
) {

    companion object {

        /** 空统计：全零，避免 0 被误读成「跑过一趟但无批注」。 */
        val Empty: SideNoteStats = SideNoteStats(
            noteCount = 0,
            leftCount = 0,
            rightCount = 0,
            innerCount = 0,
            outerCount = 0,
            invalidCount = 0,
            assumedCount = 0,
            clampedCount = 0,
            tooNarrowCount = 0,
            spillCount = 0,
            tooWideCount = 0,
            fitsCount = 0,
            heavyCount = 0,
            averageSlotHeightPx = 0f,
            maxSlotHeightPx = 0f,
            totalOverflowHeightPx = 0f,
            displacedCount = 0,
        )

        /**
         * 单次快照：汇总批注、页边宽、槽位、溢出四路结果；不改写入参。
         */
        fun of(
            notes: List<Note>,
            margin: Margin,
            plan: SlotPlan,
            overflow: OverflowResult,
        ): SideNoteStats {
            val slots = plan.slots
            val slotCount = slots.size
            val avgHeight = if (slotCount == 0) {
                0f
            } else {
                slots.sumOf { it.heightPx.toDouble() }.toFloat() / slotCount
            }
            val maxHeight = slots.maxOfOrNull { it.heightPx } ?: 0f
            val spill = slots.count { it.spill }

            return SideNoteStats(
                noteCount = notes.size,
                leftCount = notes.count { it.side == NoteSide.LEFT },
                rightCount = notes.count { it.side == NoteSide.RIGHT },
                innerCount = notes.count { it.side == NoteSide.INNER },
                outerCount = notes.count { it.side == NoteSide.OUTER },
                invalidCount = notes.count { it.invalid },
                assumedCount = notes.count { it.assumed },
                clampedCount = notes.count { it.clamped },
                tooNarrowCount = if (margin.tooNarrow) 1 else 0,
                spillCount = spill,
                tooWideCount = slots.count { it.tooWide },
                fitsCount = if (overflow.fits) 1 else 0,
                heavyCount = if (overflow.heavy) 1 else 0,
                averageSlotHeightPx = avgHeight,
                maxSlotHeightPx = maxHeight,
                totalOverflowHeightPx = overflow.totalOverflowHeightPx,
                displacedCount = spill,
            )
        }
    }
}
