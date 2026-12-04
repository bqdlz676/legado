package io.legado.app.core.text.layout.sidenote

/**
 * 一条已落槽的页边批注：纵向区间 [topPx, bottomPx)，同侧槽位互不交叠。
 *
 * @property noteId 批注编号，回查凭据。
 * @property side 落点方位（钳后）。
 * @property anchorLine 锚定正文行号。
 * @property anchorChar 锚定字位列号（钳后）。
 * @property topPx 槽位上沿 px；被同侧顺延挤离锚行时大于锚行上沿。
 * @property bottomPx 槽位下沿 px。
 * @property heightPx 槽位占高 px；至少两行高兜底。
 * @property demandWidthPx 需求宽度 px：超页边可用宽时交上层缩字号或转脚注。
 * @property spill 被同侧批注顺延挤离锚行（纵向落到页边外的情形一并在此留痕）；保留不丢，
 *   跨页续排由上层处理。
 * @property tooWide 需求宽度超页边可用宽；需求宽度原样记入 [demandWidthPx]。
 */
data class Slot(
    val noteId: String,
    val side: NoteSide,
    val anchorLine: Int,
    val anchorChar: Int,
    val topPx: Float,
    val bottomPx: Float,
    val heightPx: Float,
    val demandWidthPx: Float,
    val spill: Boolean,
    val tooWide: Boolean,
)

/**
 * 一次槽位分配结果。
 *
 * @property slots 落槽批注（按锚行升序，同锚行同侧纵向顺延）。
 * @property skippedInvalid 锚行非法被跳过的批注：原样保留留痕，不许静默丢弃。
 */
data class SlotPlan(
    val slots: List<Slot>,
    val skippedInvalid: List<Note>,
) {

    companion object {
        /** 空页边：无槽位、无跳过，避免 0 被误读成「跑过一趟但无批注」。 */
        val Empty: SlotPlan = SlotPlan(emptyList(), emptyList())
    }
}

/**
 * 页边槽位分配器：纯几何裁决，只定纵向槽位与留痕标记，不绘制、不换行、不改注文。
 *
 * 〔分配口径〕批注按锚行升序稳定排；同一方位内逐条纵向顺延，后一条上沿接住前一条下沿，
 * 同侧纵向区间不交叠。锚行非法的批注跳过并留痕；被挤离锚行的批注标 [Slot.spill] 保留，
 * 不顺延到下一页的事归上层；单条超宽标 [Slot.tooWide] 并记需求宽度。
 */
object SideSlot {

    private const val EPS: Float = 1e-6f

    /**
     * 为本页边分配槽位。
     *
     * @param notes 候选批注；允许乱序、允许夹非法条目，内部过滤并排序，不改入参。
     * @param marginWidthPx 页边可用宽 px（[Margin.widthPx]）；≤0 时所有需求宽都记超宽。
     * @param lineHeightPx 一行高 px；≤0 或非有限退回 [Note.DEFAULT_LINE_HEIGHT_PX]。
     */
    fun slots(
        notes: List<Note>,
        marginWidthPx: Float,
        lineHeightPx: Float,
    ): SlotPlan {
        if (notes.isEmpty()) return SlotPlan.Empty

        val skipped = notes.filter { it.anchorLine < 0 }
        val valid = notes.filter { it.anchorLine >= 0 }
        // sortedBy 为稳定排序：同锚行保持入参先后，避免同一批批注顺序抖来抖去。
        val ordered = valid.sortedBy { it.anchorLine }

        val safeLine = if (lineHeightPx.isFinite() && lineHeightPx > 0f) {
            lineHeightPx
        } else {
            Note.DEFAULT_LINE_HEIGHT_PX
        }
        val minHeight = Note.MIN_ROWS_PER_NOTE * safeLine

        val placed = mutableListOf<Slot>()
        // 各方位各自一条纵向游标：左右 / 订口翻口互不抢纵向空间。
        val cursors = mutableMapOf<NoteSide, Float>()

        for (note in ordered) {
            val anchorTop = note.anchorLine * safeLine
            val height = maxOf(note.textLenPx, minHeight)
            val cursor = cursors[note.side] ?: 0f
            val top = maxOf(anchorTop, cursor)
            val bottom = top + height
            val displaced = top > anchorTop + EPS
            val tooWide = note.textLenPx > marginWidthPx

            placed += Slot(
                noteId = note.noteId,
                side = note.side,
                anchorLine = note.anchorLine,
                anchorChar = note.anchorChar,
                topPx = top,
                bottomPx = bottom,
                heightPx = height,
                demandWidthPx = note.textLenPx,
                spill = displaced,
                tooWide = tooWide,
            )
            cursors[note.side] = bottom
        }

        assertNoOverlap(placed)
        return SlotPlan(slots = placed, skippedInvalid = skipped)
    }

    /** 不变量：同侧槽位纵向区间不交叠；构造已保证，这里再兜一道断言防回归。 */
    private fun assertNoOverlap(placed: List<Slot>) {
        for (side in NoteSide.entries) {
            val sameSide = placed.filter { it.side == side }
                .sortedBy { it.topPx }
            for (index in 1 until sameSide.size) {
                val prev = sameSide[index - 1]
                val cur = sameSide[index]
                check(prev.bottomPx <= cur.topPx + EPS) {
                    "同侧 ${side} 槽位纵向交叠：${prev.noteId} [${prev.topPx},${prev.bottomPx}) " +
                        "与 ${cur.noteId} [${cur.topPx},${cur.bottomPx})"
                }
            }
        }
    }
}
