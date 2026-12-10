package io.legado.app.core.a2.gloss2

/**
 * 注释与译注解析内核：括注 / 脚注标记识别、注文与正文分离、注号回填、悬空注号标注。
 *
 * 为什么先拆括注再摘注号：括注本身也是成对括号，若先摘注号会把「（注：…）」误当引用吃掉；
 * 两类括号在同一次扫描里按内容性质分流——纯数字走引用，注类关键字走括注，其余原样保留。
 *
 * 纯计算：不读文件、不碰线程、不持全局可变状态。
 */
object GlossParser {

    /** 注类关键字；长词在前，避免「译注」被「注」抢先匹配。 */
    private val NOTE_KEYWORDS = listOf("译注", "注", "按", "案", "译", "笺", "疏", "校", "评", "补", "考")

    /** 上标数字 → 普通数字。 */
    private val SUPERSCRIPT = mapOf(
        '⁰' to '0', '¹' to '1', '²' to '2', '³' to '3', '⁴' to '4',
        '⁵' to '5', '⁶' to '6', '⁷' to '7', '⁸' to '8', '⁹' to '9',
    )

    /** 圈码 ①..⑳ → 数字串。 */
    private val CIRCLED: Map<Char, String> = buildMap {
        val codes = "①②③④⑤⑥⑦⑧⑨⑩⑪⑫⑬⑭⑮⑯⑰⑱⑲⑳"
        codes.forEachIndexed { index, ch -> put(ch, (index + 1).toString()) }
    }

    /**
     * 解析一段正文：剥离行内括注与注号引用，产出净正文与两份清单。
     */
    fun parseInline(text: String): GlossReport2 {
        if (text.isBlank()) {
            return GlossReport2(
                body = "",
                inlineNotes = emptyList(),
                refs = emptyList(),
                mark = GlossMark2.INVALID,
                invalid = true,
            )
        }

        val body = StringBuilder(text.length)
        val notes = mutableListOf<InlineNote2>()
        val refs = mutableListOf<GlossRef2>()
        var i = 0
        var assumed = false

        while (i < text.length) {
            val c = text[i]

            // 圆 / 全角圆括号：先判纯数字引用，再判注类括注，都不是则原样保留。
            if (c == '(' || c == '（') {
                val close = if (c == '(') ')' else '）'
                val end = text.indexOf(close, i + 1)
                if (end == -1) {
                    body.append(c)
                    i++
                    continue
                }
                val content = text.substring(i + 1, end).trim()
                when {
                    content.isNotEmpty() && content.all { it.isDigit() } -> {
                        refs += GlossRef2(id = content, bodyIndex = i, raw = text.substring(i, end + 1))
                        assumed = true
                    }
                    matchNoteKeyword(content) != null -> {
                        val keyword = matchNoteKeyword(content)!!
                        notes += InlineNote2(
                            keyword = keyword,
                            text = stripKeywordAndColon(content, keyword),
                            start = i,
                            end = end + 1,
                        )
                    }
                    else -> body.append(c).append(content).append(close)
                }
                i = end + 1
                continue
            }

            // 方括号注号 [1] / ［2］。
            if (c == '[' || c == '［') {
                val close = if (c == '[') ']' else '］'
                val end = text.indexOf(close, i + 1)
                if (end != -1) {
                    val id = text.substring(i + 1, end).trim()
                    if (id.isNotEmpty() && id.all { it.isDigit() }) {
                        refs += GlossRef2(id = id, bodyIndex = i, raw = text.substring(i, end + 1))
                        i = end + 1
                        continue
                    }
                }
                body.append(c)
                i++
                continue
            }

            // 圈码注号。
            val circled = CIRCLED[c]
            if (circled != null) {
                refs += GlossRef2(id = circled, bodyIndex = i, raw = c.toString())
                assumed = true
                i++
                continue
            }

            // 连续上标数字串。
            if (c in SUPERSCRIPT) {
                var j = i
                val digits = StringBuilder()
                while (j < text.length && text[j] in SUPERSCRIPT) {
                    digits.append(SUPERSCRIPT[text[j]])
                    j++
                }
                refs += GlossRef2(id = digits.toString(), bodyIndex = i, raw = text.substring(i, j))
                assumed = true
                i = j
                continue
            }

            body.append(c)
            i++
        }

        val mark = when {
            assumed -> GlossMark2.ASSUMED
            refs.isEmpty() && notes.isEmpty() -> GlossMark2.PLAIN
            else -> GlossMark2.PLAIN
        }
        return GlossReport2(
            body = body.toString(),
            inlineNotes = notes,
            refs = refs,
            mark = mark,
            invalid = false,
        )
    }

    /**
     * 解析一条注文条目行：`[1] 注文` / `1：注文` / `① 注文` 等形式。
     *
     * @return 注文条目；行空白或不像条目时返回 null。
     */
    fun parseEntryLine(line: String, sourceLine: Int? = null): GlossEntry2? {
        if (line.isBlank()) return null
        var rest = line.trim()

        // 方 / 圆括号包注号：`[1] 注文`、`［2］注文`、`(3) 注文`。
        val bracket = Regex("^[\\[（(](\\d+)[\\]）)]\\s*(.*)$").matchEntire(rest)
        if (bracket != null) {
            return GlossEntry2(bracket.groupValues[1], bracket.groupValues[2].trim(), sourceLine)
        }

        // 圈码开头：`① 注文`。
        val circled = CIRCLED[rest.firstOrNull()]
        if (circled != null) {
            return GlossEntry2(circled, rest.substring(1).trim(), sourceLine)
        }

        // 数字开头：`1：注文`、`1. 注文`、`1) 注文`。
        val numbered = Regex("^(\\d+)[\\s.:：)]+(.*)$").matchEntire(rest)
        if (numbered != null) {
            return GlossEntry2(numbered.groupValues[1], numbered.groupValues[2].trim(), sourceLine)
        }

        return null
    }

    /**
     * 注号回填：把正文引用与注文条目配对，分别标注悬空引用与孤儿条目。
     */
    fun bind(refs: List<GlossRef2>, entries: List<GlossEntry2>): GlossBind2 {
        val refIds = refs.map { it.id }.distinct()
        val entryIds = entries.map { it.id }.distinct()
        val entryById = entries.associate { it.id to it.text }

        val matched = refIds.filter { it in entryById }.associateWith { entryById.getValue(it) }
        val danglingRefs = refIds.filterNot { it in entryById }
        val orphanEntries = entryIds.filterNot { it in refIds }
        return GlossBind2(matched = matched, danglingRefs = danglingRefs, orphanEntries = orphanEntries)
    }

    /** 命中注类关键字则回传关键字本身；未命中返回 null。 */
    private fun matchNoteKeyword(content: String): String? =
        NOTE_KEYWORDS.firstOrNull { kw -> content.startsWith(kw) }

    /** 去掉关键字与紧随的冒号 / 空白，回留注文残文。 */
    private fun stripKeywordAndColon(content: String, keyword: String): String {
        var tail = content.removePrefix(keyword)
        tail = tail.trimStart(' ', '：', ':')
        return tail.trim()
    }
}
