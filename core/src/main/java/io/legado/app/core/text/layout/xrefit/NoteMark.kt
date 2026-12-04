package io.legado.app.core.text.layout.xrefit

/**
 * 正文注号标记：一处注号锚，带归属章、章内字偏移与原始字形 marker。
 *
 * 〔口径〕本层只记账与判定，不做点击跳转；marker 原样保留，供上层在悬空 / 歧义时
 * 回显提示。注号反查脚注位置靠 [noteId]，字偏移只用于章内定位，章序由上层分页层给定。
 * 判定位在 [parse] 时压成只读快照，后续不再回改。
 */
data class NoteMark(
    val noteId: String,
    val chapterIndex: Int,
    /** 对外暴露的章内字偏移（0 起）；负数入参已钳到 0。 */
    val charOffset: Int,
    val marker: String,
    /** 无效注号：noteId 为空或原始字偏移为负；解析时整条跳过，不进连线结果。 */
    val invalid: Boolean,
    /** marker 为空：无字形的注号仍保留条目，空标记也要能按 noteId 反查，不整条丢。 */
    val blankMarker: Boolean,
    /** 原始字偏移为负已钳到 0；钳位只修坐标，不改 noteId 与 marker。 */
    val clamped: Boolean,
) {

    companion object {

        /**
         * 收一条原始注号并做口径判定。
         *
         * @param noteId 注号反查键；空白判 [invalid]，解析时跳过。
         * @param chapterIndex 归属章序号（0 起）。
         * @param charOffset 章内字偏移（0 起）；<0 钳到 0 并标 [clamped]。
         * @param marker 正文里的注号字形；空白标 [blankMarker] 但条目保留。
         */
        fun parse(noteId: String, chapterIndex: Int, charOffset: Int, marker: String): NoteMark {
            val offsetNegative = charOffset < 0
            val safeOffset = if (offsetNegative) 0 else charOffset
            val idBlank = noteId.isBlank()
            return NoteMark(
                noteId = noteId,
                chapterIndex = chapterIndex,
                charOffset = safeOffset,
                marker = marker,
                invalid = idBlank || offsetNegative,
                blankMarker = marker.isBlank(),
                clamped = offsetNegative,
            )
        }
    }
}
