package io.legado.app.core.exportlayout.folio

/**
 * 页眉页脚留痕封闭族：首页免页眉、对齐落位、非法入参、空文档分别留结论。
 *
 * 为什么首页免页眉单独留痕：免页眉是版式惯例而不是缺数据；回查时要能区分
 * 「按惯例压制」与「页眉内容为空」。
 */
sealed interface FolioTrace {

    /** 首页免页眉生效；[pageNo] 为首页页码。 */
    data class HeaderSuppressedFirst(val pageNo: Int) : FolioTrace

    /** 对齐口径落位完成；[oddAlign]/[evenAlign] 为本轮采用方向。 */
    data class AlignmentApplied(val oddAlign: FolioAlign, val evenAlign: FolioAlign) : FolioTrace

    /** 入参非法（总页数为负等）；不出占位结果。 */
    data class InvalidParameter(val reason: String) : FolioTrace

    /** 空文档：总页数为 0，无占位可排。 */
    object EmptyDocument : FolioTrace
}
