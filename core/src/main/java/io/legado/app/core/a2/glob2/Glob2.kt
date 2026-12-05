package io.legado.app.core.a2.glob2

/**
 * 通配匹配内核（纯计算）。
 *
 * 职责边界：只吃 `String`，不读文件、不接 IO、不持线程、不读时钟、无可变全局。
 * 支持 `*`（段内通配，不跨分隔符）、`?`（单字符）、字符类 `[abc]` / `[a-z]` / `[!abc]`、
 * 独立成段的 `**`（跨任意路径段）、大小写敏感开关；贪心失败回退重试并留痕钳制态。
 *
 * 与上层边界：不做编码转义、不做括号转义语义、不接文件系统；分隔符只认 `/`。
 */
object Glob2 {

    private const val SEP = '/'
    private const val NUL = '\u0000'

    /**
     * 模式对文本做通配匹配。
     *
     * @param pattern 通配模式；空白判 [Glob2Mark.INVALID]
     * @param text 待匹配路径文本；含 NUL 判 [Glob2Mark.INVALID]
     * @param caseSensitive 大小写开关；默认敏感
     */
    fun match(pattern: String, text: String, caseSensitive: Boolean = true): Glob2Result {
        if (pattern.isBlank()) return Glob2Result(false, Glob2Mark.INVALID, null)
        if (text.contains(NUL)) return Glob2Result(false, Glob2Mark.INVALID, null)
        if (pattern.isEmpty()) {
            return if (text.isEmpty()) Glob2Result(true, Glob2Mark.ASSUMED, "")
            else Glob2Result(false, Glob2Mark.ASSUMED, null)
        }

        val anchoredRoot = pattern.startsWith(SEP)
        val patBody = if (anchoredRoot) pattern.substring(1) else pattern
        val parsedSegs = splitSegs(patBody).map { parseSeg(it) }
        val patSegs = parsedSegs.map { it.seg }

        val textRoot = text.startsWith(SEP)
        val textSegs = splitSegs(if (textRoot) text.substring(1) else text)

        var clamped = parsedSegs.any { it.seg.unclosedClass }
        val multiSeg = pattern.indexOf(SEP) >= 0

        if (!multiSeg) {
            // 模式不含分隔符：只在 basename（最后一段）上做段内匹配。
            val base = textSegs.lastOrNull().orEmpty()
            val (ok, back) = matchSeg(patSegs.first().toks, base, caseSensitive)
            clamped = clamped || back
            return Glob2Result(
                matched = ok,
                mark = if (clamped) Glob2Mark.CLAMPED else Glob2Mark.PLAIN,
                matchedText = if (ok) base else null,
            )
        }

        // 含分隔符：全段对齐；锚定根要求文本同为绝对路径。
        if (anchoredRoot && !textRoot) {
            return Glob2Result(false, Glob2Mark.PLAIN, null)
        }

        val matched = matchSegs(patSegs, textSegs, 0, 0, caseSensitive) { back ->
            clamped = clamped || back
        }
        return Glob2Result(
            matched = matched,
            mark = if (clamped) Glob2Mark.CLAMPED else Glob2Mark.PLAIN,
            matchedText = if (matched) text else null,
        )
    }

    /** 段序列对齐递归；`**` 段伸缩零到多段。 */
    private fun matchSegs(
        pat: List<Glob2Seg>,
        textSegs: List<String>,
        pi: Int,
        ti: Int,
        ignoreCase: Boolean,
        onBacktrack: (Boolean) -> Unit,
    ): Boolean {
        if (pi == pat.size) return ti == textSegs.size
        val seg = pat[pi]
        if (seg.starStar) {
            // 零段匹配，或吞掉当前一段继续伸缩。
            if (matchSegs(pat, textSegs, pi + 1, ti, ignoreCase, onBacktrack)) return true
            return ti < textSegs.size && matchSegs(pat, textSegs, pi, ti + 1, ignoreCase, onBacktrack)
        }
        if (ti == textSegs.size) return false
        val (ok, back) = matchSeg(seg.toks, textSegs[ti], ignoreCase)
        onBacktrack(back)
        return ok && matchSegs(pat, textSegs, pi + 1, ti + 1, ignoreCase, onBacktrack)
    }

    /** 段内匹配：贪心 + 最近 Star 回溯；回执 (是否命中, 是否发生过回退)。 */
    private fun matchSeg(
        toks: List<Glob2Tok>,
        seg: String,
        ignoreCase: Boolean,
    ): Pair<Boolean, Boolean> {
        var ti = 0
        var tokIdx = 0
        var starTok = -1
        var starText = 0
        var backtracked = false

        while (ti < seg.length || tokIdx < toks.size) {
            // token 序列耗尽：剩余文本只能由末尾 Star 吸收；末尾不是 Star 即失败。
            if (tokIdx >= toks.size) {
                val tailIsStar = toks.lastOrNull() is Glob2Tok.Star
                return tailIsStar to backtracked
            }
            run {
                when (val t = toks[tokIdx]) {
                    Glob2Tok.Star -> {
                        starTok = tokIdx
                        starText = ti
                        tokIdx++
                        continue
                    }
                    Glob2Tok.QMark -> {
                        if (ti < seg.length) {
                            ti++
                            tokIdx++
                            continue
                        }
                    }
                    is Glob2Tok.Literal -> {
                        if (ti < seg.length && charEq(t.ch, seg[ti], ignoreCase)) {
                            ti++
                            tokIdx++
                            continue
                        }
                    }
                    is Glob2Tok.CharClass -> {
                        if (ti < seg.length && inClass(t, seg[ti], ignoreCase)) {
                            ti++
                            tokIdx++
                            continue
                        }
                    }
                }
            }
            // 当前 token 推进失败：回退到最近一个 Star，让它再吞一个字符。
            if (starTok >= 0) {
                backtracked = true
                tokIdx = starTok + 1
                starText++
                ti = starText
            } else {
                return false to backtracked
            }
        }
        return true to backtracked
    }

    /** 切分路径段；保留空段给上层判义。 */
    private fun splitSegs(body: String): List<String> =
        if (body.isEmpty()) emptyList() else body.split(SEP)

    /** 解析单段为 token 序列；`**` 单独成段记 starStar，段内连续 `*` 收成 Star。 */
    private fun parseSeg(raw: String): SegParsed {
        if (raw == "**") return SegParsed(Glob2Seg(emptyList(), starStar = true))
        val toks = ArrayList<Glob2Tok>()
        var unclosed = false
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            when (c) {
                '*' -> {
                    var j = i
                    while (j < raw.length && raw[j] == '*') j++
                    toks.add(Glob2Tok.Star)
                    i = j
                }
                '?' -> {
                    toks.add(Glob2Tok.QMark)
                    i++
                }
                '[' -> {
                    val parsed = parseClass(raw, i)
                    if (parsed.cls == null) {
                        // 未闭合：`[` 按字面量保留，不吞后续字符。
                        unclosed = true
                        toks.add(Glob2Tok.Literal('['))
                        i = parsed.next
                    } else {
                        toks.add(parsed.cls)
                        i = parsed.next
                    }
                }
                else -> {
                    toks.add(Glob2Tok.Literal(c))
                    i++
                }
            }
        }
        return SegParsed(Glob2Seg(toks, starStar = false, unclosedClass = unclosed))
    }

    private data class SegParsed(val seg: Glob2Seg)

    /**
     * 解析字符类；未闭合按字面量 `[` 收口（钳制态由调用方汇总）。
     * @return cls 字符类；未闭合为 null；next 下一个待解析下标
     */
    private fun parseClass(raw: String, start: Int): ClassParsed {
        val close = raw.indexOf(']', start + 1)
        if (close < 0) return ClassParsed(null, start + 1)
        var i = start + 1
        var negated = false
        if (i < close && (raw[i] == '!' || raw[i] == '^')) {
            negated = true
            i++
        }
        val literals = HashSet<Char>()
        val ranges = ArrayList<Pair<Char, Char>>()
        while (i < close) {
            val c = raw[i]
            if (i + 2 < close && raw[i + 1] == '-' && raw[i + 2] != ']') {
                ranges.add(c to raw[i + 2])
                i += 3
            } else {
                literals.add(c)
                i++
            }
        }
        return ClassParsed(Glob2Tok.CharClass(literals, ranges, negated), close + 1)
    }

    private data class ClassParsed(val cls: Glob2Tok.CharClass?, val next: Int)

    /** 字符类命中判定（含否定取反）。 */
    private fun inClass(cls: Glob2Tok.CharClass, c: Char, ignoreCase: Boolean): Boolean {
        var hit = cls.literals.any { charEq(it, c, ignoreCase) } ||
            cls.ranges.any { (lo, hi) ->
                val l = lo.lowercaseChar()
                val h = hi.lowercaseChar()
                val x = c.lowercaseChar()
                x in l..h
            }
        if (cls.negated) hit = !hit
        return hit
    }

    /** 字符比较；忽略大小写时按 ASCII 小写归一。 */
    private fun charEq(a: Char, b: Char, ignoreCase: Boolean): Boolean =
        if (ignoreCase) a.lowercaseChar() == b.lowercaseChar() else a == b
}
