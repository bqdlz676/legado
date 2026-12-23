package io.legado.app.ui.book.read.ink

/**
 * 脚注锚点抽取纯 JVM 件（对账 L-2、E-1、E-7；A6 上标扩面 / A7 尾注块聚合）。
 *
 * 基线树内未实现独立脚注 / 尾注模型；本件把章节正文里的脚注上标引用与脚注正文抽成
 * [FootnoteEntry] 列表，交 [InkFootnoteCore] 登记 / 开闭环复用，不另建脚注表、不解析链接跳转。
 *
 * 抽取口径（保守匹配，不臆造条目；A6/A7 只增不破）：
 *  - 脚注正文段：行首 `注N` / `【注N】` / `【N】` / `[N]` / `〔N〕`，标号位扩面圈码 /
 *    上标数字串 / 符号 `*`/`†`/`‡`；
 *  - 正文上标：既有 `[N]` / `〔N〕`，扩面圈码 `①…⑳`、上标数字 `¹…⁰`、符号 `*`/`†`/`‡`；
 *  - 尾注块：「注 / 注释 / 尾注」标题下连续无标号段落，按顺序与未被显式注文命中的引用配对；
 *  - 只产出「既有正文段、又在正文被引用」的标号；重复标号由 [InkFootnoteCore.register] 去重覆盖；
 *  - 空正文 / 无匹配 → 空列表，不出悬空脚注。
 *
 * 正则与归一函数的单一出处在 [InkFootnoteSpanProbe]，与 [InkFootnoteJumpCore] 同源。
 */
object InkFootnoteAnchor {

    /**
     * 从章节纯文本抽取脚注条目。
     *
     * @param chapterText 章节正文纯文本（段落按换行分隔）。
     * @return 脚注条目列表；空正文或无匹配返回空列表。
     */
    fun extract(chapterText: String): List<FootnoteEntry> {
        if (chapterText.isBlank()) return emptyList()
        val lines = chapterText.split('\n')

        // 显式行首标号注文段：归一后的标号 → 注文正文（同标号后出现者覆盖先出现者）。
        val noteBodyByIndex = LinkedHashMap<String, String>()
        lines.forEach { line ->
            val match = InkFootnoteSpanProbe.noteLineRegex.find(line) ?: return@forEach
            val index = InkFootnoteSpanProbe.matchedId(match) ?: return@forEach
            val body = line.substring(match.range.last + 1).trim()
            if (body.isNotEmpty()) {
                noteBodyByIndex[index] = body
            }
        }

        // 尾注块候选段落：标题下无行首标号的连续段落（文档序）。
        val looseParagraphs = ArrayList<String>()
        InkFootnoteSpanProbe.tailNoteBlocks(lines).forEach { block ->
            looseParagraphs.addAll(block.paragraphs)
        }

        val referenced = LinkedHashSet<String>()
        val looseRefs = ArrayList<String>()
        InkFootnoteSpanProbe.refRegex.findAll(InkFootnoteSpanProbe.maskEmphasis(chapterText)).forEach { match ->
            val index = InkFootnoteSpanProbe.matchedId(match) ?: return@forEach
            if (noteBodyByIndex.containsKey(index)) {
                referenced.add(index)
            } else {
                looseRefs.add(index)
            }
        }
        if (referenced.isEmpty() && looseRefs.isEmpty()) return emptyList()

        val entries = ArrayList<FootnoteEntry>()
        referenced.forEach { index ->
            entries.add(
                FootnoteEntry(
                    id = index,
                    label = "[$index]",
                    text = noteBodyByIndex.getValue(index),
                ),
            )
        }

        // 无显式注文位的引用：按出现顺序与尾注块候选段落配对；段落不够则不臆造。
        val paired = HashSet<String>()
        var looseIndex = 0
        looseRefs.forEach { index ->
            if (paired.contains(index)) return@forEach
            val body = looseParagraphs.getOrNull(looseIndex) ?: return@forEach
            entries.add(FootnoteEntry(id = index, label = "[$index]", text = body))
            paired.add(index)
            looseIndex++
        }

        // 复用既有登记口径：同 id 覆盖、空 id 不入表。
        return InkFootnoteCore.register(entries).values.toList()
    }
}
