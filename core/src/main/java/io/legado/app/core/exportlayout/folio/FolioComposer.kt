package io.legado.app.core.exportlayout.folio

/**
 * 页眉页脚合成器：按规格逐页落占位，首页可免页眉，奇偶页分别对齐（纯 JVM 纯函数）。
 *
 * 为什么页码只出纯文本占位：本层不耦合字体与排版引擎，页码位先给字符串与对齐口径，
 * 真实字形由渲染层注入；本层不读系统钟。
 */
object FolioComposer {

    /**
     * 合成整册页眉页脚占位。
     *
     * @param spec 版面规格（总页数、免页眉、奇偶对齐）。
     * @param title 页眉占位文本；免页眉页不取用。
     * @param nowMs 调用方带入时间戳（毫秒）；本件不读系统钟。
     */
    fun compose(spec: FolioSpec, title: String, nowMs: Long): FolioSheet {
        // 防御性判非法：规格 init 已拦负数，此处再兜一层，保证回执恒走 sealed 分支。
        if (spec.totalPages < 0) {
            return FolioSheet(
                marks = emptyList(),
                traces = listOf(FolioTrace.InvalidParameter("总页数不能为负")),
                invalid = true,
                recordedAtMs = nowMs,
            )
        }
        // 空文档基线：0 页不出占位，留 EmptyDocument，不冒充空白页。
        if (spec.totalPages == 0) {
            return FolioSheet(
                marks = emptyList(),
                traces = listOf(FolioTrace.EmptyDocument),
                invalid = false,
                recordedAtMs = nowMs,
            )
        }

        val marks = mutableListOf<FolioMark>()
        val traces = mutableListOf<FolioTrace>()

        for (no in 1..spec.totalPages) {
            val first = no == 1
            // 侧别口径：首页单独标记；其余按奇偶分，供外侧对齐规则取用。
            val side = when {
                first -> FolioSide.First
                no % 2 == 1 -> FolioSide.Odd
                else -> FolioSide.Even
            }
            val align = if (side == FolioSide.Even) spec.evenAlign else spec.oddAlign
            val suppressed = first && spec.firstPageNoHeader
            val header = if (spec.showHeader && !suppressed) title else null
            if (suppressed) traces += FolioTrace.HeaderSuppressedFirst(no)
            marks += FolioMark(
                pageNo = no,
                side = side,
                header = header,
                footer = no.toString(),
                align = align,
            )
        }

        traces += FolioTrace.AlignmentApplied(spec.oddAlign, spec.evenAlign)
        return FolioSheet(
            marks = marks,
            traces = traces,
            invalid = false,
            recordedAtMs = nowMs,
        )
    }
}
