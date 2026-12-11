package io.legado.app.ui.book.read.ink

/**
 * 脚注锚点抽取纯 JVM 件（对账 L-2、E-1、E-7）。
 *
 * 基线树内未实现独立脚注 / 尾注模型；本件把章节正文里的脚注上标引用与脚注正文抽成
 * [FootnoteEntry] 列表，交 patch210 已交付的 [InkFootnoteCore] 登记 / 开闭环复用，
 * 不另建脚注表、不解析链接跳转。
 *
 * 抽取口径（保守匹配，不臆造条目）：
 *  - 脚注正文段：行首 `注N` / `【注N】` / `[N]` / `〔N〕` 后跟分隔符（`:` `：` `.` `、` 或括号收尾）；
 *  - 正文上标：同段前文出现 `[N]` / `〔N〕` 形式的标号；
 *  - 只产出「既有正文段、又在正文被引用」的标号；重复标号由 [InkFootnoteCore.register] 去重覆盖；
 *  - 空正文 / 无匹配 → 空列表，不出悬空脚注。
 */
object InkFootnoteAnchor {

    /** 脚注正文段标号：行首括号 / 「注」前缀包裹的数字。 */
    private val noteLineRegex = Regex(
        """^\s*(?:【注|【|注|\[|〔)\s*(\d+)\s*(?:】|】|]|〕)?\s*[:：.、]?""",
    )

    /** 正文上标引用标号：方括号 / 直角括号包裹的数字。 */
    private val refRegex = Regex(
        """[\[〔]\s*(\d+)\s*[\]〕]""",
    )

    /**
     * 从章节纯文本抽取脚注条目。
     *
     * @param chapterText 章节正文纯文本（段落按换行分隔）。
     * @return 脚注条目列表；空正文或无匹配返回空列表。
     */
    fun extract(chapterText: String): List<FootnoteEntry> {
        if (chapterText.isBlank()) return emptyList()

        val noteBodyByIndex = LinkedHashMap<String, String>()
        chapterText.lineSequence().forEach { line ->
            val match = noteLineRegex.find(line) ?: return@forEach
            val index = match.groupValues[1]
            val body = line.substring(match.range.last + 1).trim()
            if (body.isNotEmpty()) {
                noteBodyByIndex[index] = body
            }
        }
        if (noteBodyByIndex.isEmpty()) return emptyList()

        val referenced = LinkedHashSet<String>()
        refRegex.findAll(chapterText).forEach { match ->
            val index = match.groupValues[1]
            if (noteBodyByIndex.containsKey(index)) referenced.add(index)
        }
        if (referenced.isEmpty()) return emptyList()

        val entries = referenced.map { index ->
            FootnoteEntry(
                id = index,
                label = "[$index]",
                text = noteBodyByIndex.getValue(index),
            )
        }
        // 复用既有登记口径：同 id 覆盖、空 id 不入表。
        return InkFootnoteCore.register(entries).values.toList()
    }
}
