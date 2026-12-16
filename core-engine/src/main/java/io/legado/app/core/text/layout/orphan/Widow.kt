package io.legado.app.core.text.layout.orphan

/**
 * 待裁段落：本层只认行数，不读正文。
 *
 * @property id 段落标识；裁决回执按 id 回贴，不重复解引用正文。
 * @property totalLines 段落总行数（已由上层按版心宽排好注入）。
 * @property prevPageLines 本段在上一页已排下的行数；判寡行回拉够不够时用，默认 0。
 */
data class Paragraph(
    val id: String,
    val totalLines: Int,
    val prevPageLines: Int = 0,
)

/** 段首（孤行）裁决状态。 */
enum class WidowStatus {

    /** 页尾残片够段首下限，本页放行。 */
    OK,

    /** 段首落在页尾，剩余行数凑不齐下限：残片挪走。 */
    ORPHAN,

    /** 段落本身短于段首下限：短段不拆，整段跟着走。 */
    TINY_PARA,
}

/**
 * 段首裁决结果。
 *
 * @property status 裁决状态。
 * @property linesToMove 需挪走的行数：orphan 为页尾残片行数；tinyPara 为整段行数；OK 为 0。
 */
data class WidowResult(
    val status: WidowStatus,
    val linesToMove: Int,
)

/**
 * 孤行（段首落页尾）判定。
 *
 * 〔为什么先判短段〕古籍一段常是一条完整记载，短段硬拆会把记载劈成两截；短于下限的
 * 段落不参与拆分行判定，整段顺延下一页。
 */
object Widow {

    /**
     * @param paragraph 待裁段落。
     * @param linesOnPage 段首落在本页页尾时，本页还能给本段的行数（残片槽位）。
     * @param spec 孤行寡行规格。
     */
    fun widow(paragraph: Paragraph, linesOnPage: Int, spec: OrphanSpec): WidowResult {
        val head = spec.minHeadLines
        if (paragraph.totalLines < head) {
            return WidowResult(WidowStatus.TINY_PARA, paragraph.totalLines.coerceAtLeast(0))
        }
        val slot = linesOnPage.coerceAtLeast(0)
        if (slot < head) {
            return WidowResult(WidowStatus.ORPHAN, slot)
        }
        return WidowResult(WidowStatus.OK, 0)
    }
}
