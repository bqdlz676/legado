package io.legado.app.core.text.layout.interline

/**
 * 双行槽位：一对夹注占一个正文行高，左右并排两个槽。
 *
 * 为什么先左后右：古籍双行小注惯例左行先读、右行续读；竖排右起列序归接线层，
 * 本件只定左右归属，不绘制像素、不判列序。
 */
enum class InterlineSlot {
    /** 左槽：每对的上行，注文先排此槽。 */
    LEFT,

    /** 右槽：每对的下行，左槽排满后续排此槽。 */
    RIGHT,
}

/**
 * 一条双行夹注：起于被注字之后，注文以小字双行合排在该正文字格高度内。
 *
 * @property text 注文原文；本层不改写、不删字、不补字，注文一字不失。
 * @property attachOrdinal 被注字在正文中的序（0 起）；同页夹注按此序落位，
 *   与字号、注号标记、嵌套层级均无关。
 * @property nested 注中注：true 时字号在普通小字基础上再缩一档，折算比例归度量层。
 */
data class InterlineSpan(
    val text: String,
    val attachOrdinal: Int,
    val nested: Boolean = false,
) {

    /** 注文实字长（去空白）；空注为 0，供槽位、分页与统计兜底判定。 */
    val contentLength: Int get() = text.count { !it.isWhitespace() }

    companion object {

        /**
         * 把注文标成双行槽序列：左槽先排满，再排右槽，成对交替。
         *
         * 为什么只标归属不切文本：槽序是稳定的版式裁决，槽内文本切分归 [InterlineSplit]；
         * 两层分开便于单测分别核对「槽序口径」与「句读换槽口径」。
         *
         * @param span 注条目；空注 / 纯空白直出空序列，不产槽。
         * @param charsPerSlot 单槽容量（字数，按单字估宽折算）；非正按 1 兜底，不除零。
         * @return 逐槽归属序列；长度等于所需槽数，左槽、右槽、左槽……交替。
         */
        fun slotOf(span: InterlineSpan, charsPerSlot: Int): List<InterlineSlot> {
            val length = span.contentLength
            if (length == 0) return emptyList()
            val capacity = charsPerSlot.coerceAtLeast(1)
            val slots = ArrayList<InterlineSlot>()
            var remaining = length
            var leftTurn = true
            while (remaining > 0) {
                slots += if (leftTurn) InterlineSlot.LEFT else InterlineSlot.RIGHT
                remaining -= capacity
                leftTurn = !leftTurn
            }
            return slots
        }
    }
}
