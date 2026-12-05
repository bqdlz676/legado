package io.legado.app.core.a2.footnote2

/**
 * 脚注核心件：标记识别、注区起始判定、正文标记与注文配对、失配留痕。
 *
 * 配对口径：
 * - BRACKET / CIRCLED 按编号配对；STAR 按类别内出现顺序配对。
 * - 正文有标记而注区无条目 → ORPHAN_REF；注区有条目而正文无标记 → ORPHAN_ENTRY。
 * - 注区起始：先匹配标题词（注 / 注释 / 附注 / 脚注 / 注文），否则取首条可解析条目行。
 *
 * 本件为纯内存扫描：无 IO、无线程、无可变全局；同一入参两次扫描逐字相同。
 */
object FootnoteCore2 {

    /**
     * 扫描正文一行内的全部脚注标记。
     * @param line 正文行
     * @param lineNo 1 基行号
     */
    fun scanBody(line: String, lineNo: Int): List<FootRef2> {
        val refs = mutableListOf<FootRef2>()
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == FootnoteRules2.BRACKET_OPEN -> {
                    var j = i + 1
                    val digits = StringBuilder()
                    while (j < line.length && FootnoteRules2.isDigit(line[j])) {
                        digits.append(line[j])
                        j++
                    }
                    if (j < line.length && line[j] == FootnoteRules2.BRACKET_CLOSE && digits.isNotEmpty()) {
                        val id = digits.toString().toInt()
                        refs.add(
                            FootRef2(
                                id = id, kind = NoteKind2.BRACKET,
                                raw = line.substring(i, j + 1),
                                line = lineNo, at = i, mark = NoteMark2.PLAIN,
                            ),
                        )
                        i = j + 1
                    } else {
                        val end = minOf(j + 1, line.length)
                        refs.add(
                            FootRef2(
                                id = 0, kind = NoteKind2.BRACKET,
                                raw = line.substring(i, end),
                                line = lineNo, at = i, mark = NoteMark2.INVALID,
                            ),
                        )
                        i = j
                    }
                }
                FootnoteRules2.circledId(ch) != null -> {
                    val id = FootnoteRules2.circledId(ch)!!
                    refs.add(
                        FootRef2(
                            id = id, kind = NoteKind2.CIRCLED,
                            raw = ch.toString(), line = lineNo, at = i,
                            mark = NoteMark2.PLAIN,
                        ),
                    )
                    i++
                }
                FootnoteRules2.isStar(ch) -> {
                    val assumed = ch == '＊'
                    refs.add(
                        FootRef2(
                            id = 0, kind = NoteKind2.STAR,
                            raw = ch.toString(), line = lineNo, at = i,
                            mark = if (assumed) NoteMark2.ASSUMED else NoteMark2.PLAIN,
                        ),
                    )
                    i++
                }
                else -> i++
            }
        }
        return refs
    }

    /**
     * 解析注区一条目；非条目行返 null。
     * @param line 条目行
     * @param lineNo 1 基行号
     */
    fun parseEntry(line: String, lineNo: Int): NoteEntry2? {
        val trimmed = line.trim()
        if (trimmed.isEmpty()) return null

        if (trimmed.startsWith(FootnoteRules2.BRACKET_OPEN)) {
            var j = 1
            val digits = StringBuilder()
            while (j < trimmed.length && FootnoteRules2.isDigit(trimmed[j])) {
                digits.append(trimmed[j])
                j++
            }
            if (j < trimmed.length && trimmed[j] == FootnoteRules2.BRACKET_CLOSE && digits.isNotEmpty()) {
                val id = digits.toString().toInt()
                return NoteEntry2(
                    id = id, kind = NoteKind2.BRACKET,
                    text = trimmed.substring(j + 1).trim(), line = lineNo,
                    mark = NoteMark2.PLAIN,
                )
            }
            return null
        }

        val circled = FootnoteRules2.circledId(trimmed[0])
        if (circled != null) {
            return NoteEntry2(
                id = circled, kind = NoteKind2.CIRCLED,
                text = trimmed.substring(1).trim(), line = lineNo,
                mark = NoteMark2.PLAIN,
            )
        }

        if (FootnoteRules2.isStar(trimmed[0])) {
            val assumed = trimmed[0] == '＊'
            return NoteEntry2(
                id = 0, kind = NoteKind2.STAR,
                text = trimmed.substring(1).trim(), line = lineNo,
                mark = if (assumed) NoteMark2.ASSUMED else NoteMark2.PLAIN,
            )
        }

        return null
    }

    /**
     * 检出注区起始 0 基下标；先标题词后首条目行；均未命中返 -1。
     */
    fun detectAreaStart(lines: List<String>): Int {
        lines.forEachIndexed { i, line ->
            if (FootnoteRules2.isHeading(line)) return i
        }
        lines.forEachIndexed { i, line ->
            if (parseEntry(line, i + 1) != null) return i
        }
        return -1
    }

    /**
     * 整段扫描：正文标记、注区条目、配对与失配一次出账。
     */
    fun scan(lines: List<String>): FootDoc2 {
        if (lines.isEmpty()) {
            return FootDoc2(emptyList(), emptyList(), emptyList(), emptyList(), areaStart = -1)
        }

        val areaStart = detectAreaStart(lines)
        val bodyEnd = if (areaStart < 0) lines.size else areaStart
        val entryStart = if (areaStart < 0) {
            lines.size
        } else if (FootnoteRules2.isHeading(lines[areaStart])) {
            areaStart + 1
        } else {
            areaStart
        }

        val refs = mutableListOf<FootRef2>()
        for (i in 0 until bodyEnd) {
            refs.addAll(scanBody(lines[i], i + 1))
        }

        val entries = mutableListOf<NoteEntry2>()
        for (i in entryStart until lines.size) {
            parseEntry(lines[i], i + 1)?.let { entries.add(it) }
        }

        // 星号按类别内顺序编号。
        renumberStars(refs)
        renumberStars(entries)

        val pairs = mutableListOf<FootPair2>()
        val mismatches = mutableListOf<Mismatch2>()
        val used = BooleanArray(entries.size)

        // 方括号 / 圈码按编号配对。
        for (ref in refs) {
            if (ref.kind == NoteKind2.STAR) continue
            val idx = entries.indexOfFirst { !used[it] && it.kind == ref.kind && it.id == ref.id }
            if (idx >= 0) {
                used[idx] = true
                pairs.add(FootPair2(ref.line, entries[idx].line, ref.id, ref.kind))
            } else {
                mismatches.add(Mismatch2(ref.kind, ref.raw, ref.line, "正文标记无对应条目"))
            }
        }

        // 星号按顺序配对。
        val starRefs = refs.filter { it.kind == NoteKind2.STAR }
        val starEntries = entries.filter { it.kind == NoteKind2.STAR }
        starRefs.forEachIndexed { k, ref ->
            if (k < starEntries.size) {
                pairs.add(FootPair2(ref.line, starEntries[k].line, ref.id, NoteKind2.STAR))
            } else {
                mismatches.add(Mismatch2(NoteKind2.STAR, ref.raw, ref.line, "星号标记无对应条目"))
            }
        }

        // 双向失配：条目侧未被使用的。
        entries.forEachIndexed { idx, entry ->
            if (!used[idx] && entry.kind != NoteKind2.STAR) {
                mismatches.add(Mismatch2(entry.kind, "[${entry.id}]", entry.line, "条目无对应正文标记"))
            }
        }
        starEntries.forEachIndexed { k, entry ->
            if (k >= starRefs.size) {
                mismatches.add(Mismatch2(NoteKind2.STAR, "*", entry.line, "条目无对应正文标记"))
            }
        }

        return FootDoc2(refs, entries, pairs, mismatches, areaStart)
    }

    /** 星号标记按出现顺序补序号。 */
    private fun renumberStars(refs: MutableList<FootRef2>) {
        var seq = 0
        refs.forEachIndexed { idx, ref ->
            if (ref.kind == NoteKind2.STAR) {
                seq++
                refs[idx] = ref.copy(id = seq)
            }
        }
    }

    /** 星号条目按出现顺序补序号。 */
    private fun renumberStars(entries: MutableList<NoteEntry2>) {
        var seq = 0
        entries.forEachIndexed { idx, entry ->
            if (entry.kind == NoteKind2.STAR) {
                seq++
                entries[idx] = entry.copy(id = seq)
            }
        }
    }
}
