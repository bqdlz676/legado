package io.legado.app.core.bookendsheet.endnote

/** 守护结果：kept 为保留条目，dropped 为被丢弃条目 id，reasonBySection 记录每条丢弃原因。 */
data class GuardResult(
    val kept: List<EndNoteSection>,
    val dropped: List<String>,
    val reasonBySection: Map<String, String>
)

object EndNoteBlankGuard {

    /**
     * 按最小行数门槛筛除空注释条目。minLines 默认 1：没有任何有效行的条目视为空附页。
     * 被丢弃条目只在 dropped / reasonBySection 中留痕，不改动原始条目对象。
     */
    fun guard(sections: List<EndNoteSection>, minLines: Int = 1): GuardResult {
        val kept = mutableListOf<EndNoteSection>()
        val dropped = mutableListOf<String>()
        val reasons = mutableMapOf<String, String>()
        for (section in sections) {
            val nonBlank = section.lines.count { it.isNotBlank() }
            if (nonBlank >= minLines) {
                kept += section
            } else {
                dropped += section.id
                reasons[section.id] = "有效注释行 $nonBlank 少于门槛 $minLines" // 原因落盘便于排查空附页来源
            }
        }
        return GuardResult(kept, dropped, reasons)
    }
}
