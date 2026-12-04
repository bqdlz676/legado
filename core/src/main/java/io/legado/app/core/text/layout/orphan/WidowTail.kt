package io.legado.app.core.text.layout.orphan

/** 段末（寡行）裁决状态。 */
enum class TailStatus {

    /** 下一页段末残片够段末下限，放行。 */
    OK,

    /** 残片不足下限：需从上一页把本段若干行拉到下一页补足。 */
    WIDOW,

    /** 上一页本段行数不足以补足缺口：拉不动，交上层兜底（整段挪回或就地放宽）。 */
    CANNOT_PULL,
}

/**
 * 段末裁决结果。
 *
 * @property status 裁决状态。
 * @property linesToPull 需从上一页拉到下一页补足寡行的行数；WIDOW 为缺口行数，
 * CANNOT_PULL 为上一页实际可拉行数（尽力而为），OK 为 0。
 */
data class WidowTailResult(
    val status: TailStatus,
    val linesToPull: Int,
)

/**
 * 寡行（段末落下一页开头）判定。
 *
 * 〔回拉口径〕段末残片不足下限时，优先从上一页同段正文里多拖几行到下一页凑够下限；
 * 上一页本段已排行数不够缺口时标 cannotPull——本层不硬拆硬凑，把兜底上交上层。
 */
object WidowTail {

    /**
     * @param paragraph 待裁段落；[Paragraph.prevPageLines] 为本段在上一页已排行数。
     * @param linesOnNextPage 段末落到下一页的残片行数。
     * @param spec 孤行寡行规格。
     */
    fun widowTail(paragraph: Paragraph, linesOnNextPage: Int, spec: OrphanSpec): WidowTailResult {
        val tail = spec.minTailLines
        val stranded = linesOnNextPage.coerceAtLeast(0)

        // 无残片，或整段都在下一页：本页页缝没有段末被甩出去，不构成寡行。
        if (stranded == 0 || stranded >= paragraph.totalLines) {
            return WidowTailResult(TailStatus.OK, 0)
        }
        if (stranded >= tail) {
            return WidowTailResult(TailStatus.OK, 0)
        }

        val deficit = tail - stranded
        if (paragraph.prevPageLines >= deficit) {
            return WidowTailResult(TailStatus.WIDOW, deficit)
        }
        return WidowTailResult(TailStatus.CANNOT_PULL, paragraph.prevPageLines.coerceAtLeast(0))
    }
}
