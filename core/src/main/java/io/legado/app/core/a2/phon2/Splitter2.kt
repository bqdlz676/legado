package io.legado.app.core.a2.phon2

/**
 * 拼音音节切分内核。
 *
 * 职责边界：本层只做音节边界切分、隔音符识别、元音归一与无效串标注；不做汉字到拼音
 * 反查、不判声调正误（声调归 tone2）、不做排序打分。切分采用最长前缀匹配：先吃最长
 * 合法音节，隔音符 `'` 强制前界；匹配不上的字符逐字落 INVALID 占位，不猜读音兜底。
 */
object Splitter2 {

    /** 单个音节可携带的最大字母体长度；超长片段钳到边界并标 CLAMPED。 */
    private const val MAX_BODY = 6

    /**
     * 切分整串拼音。
     *
     * @param raw 拼音串，可含隔音符、尾调数字、大小写与 v 代 ü
     * @return 逐音节回执列表与统计口径；空串返空结果，不抛异常
     */
    fun split(raw: String): SplitResult2 {
        val input = raw.trim().lowercase()
        if (input.isEmpty()) {
            return SplitResult2(emptyList(), 0, 0, 0, 0)
        }

        val syllables = mutableListOf<Syllable2>()
        var invalid = 0
        var apostrophes = 0
        var inferred = 0
        var afterApostrophe = false
        var i = 0

        while (i < input.length) {
            val c = input[i]
            if (c == '\'') {
                apostrophes++
                afterApostrophe = true
                i++
                continue
            }
            if (c.isWhitespace()) {
                // 空白是音节分隔符，跳过不占片段位；首尾空白已在 trim 口径内。
                i++
                continue
            }
            if (!isSyllableChar(c)) {
                syllables += invalidPiece(c, i, afterApostrophe, "非拼音字符")
                invalid++
                i++
                afterApostrophe = false
                continue
            }

            val tokenStart = i
            var j = i
            while (j < input.length && isSyllableChar(input[j])) j++
            var token = input.substring(tokenStart, j)

            var digit = ""
            val last = token.lastOrNull()
            if (last != null && last.isDigit()) {
                digit = last.toString()
                token = token.dropLast(1)
            }

            if (token.isEmpty()) {
                // 只有尾调数字、没有字母体：数字占位并钳制，不凭空造音节。
                syllables += Syllable2(
                    raw = digit, normalized = "", onset = "", final = "",
                    start = tokenStart, end = j, afterApostrophe = afterApostrophe,
                    vowelInferred = false, mark = PhonMark2.CLAMPED,
                    note = "缺字母体，声调数字占位钳制",
                )
                i = j
                afterApostrophe = false
                continue
            }

            val norm = Normalizer2.normalize(token)
            val matchLen = longestValidPrefix(norm.normalized)
            if (matchLen == 0) {
                syllables += invalidPiece(input[tokenStart], tokenStart, afterApostrophe, "无法切分为合法音节")
                invalid++
                i = tokenStart + 1
                afterApostrophe = false
                continue
            }

            val matched = norm.normalized.substring(0, matchLen)
            val (onset, finalPart) = Normalizer2.decompose(matched)
            val clamped = token.length > MAX_BODY
            val body = if (clamped) matched.take(MAX_BODY) else matched
            val mark = when {
                clamped -> PhonMark2.CLAMPED
                norm.inferredUmlaut > 0 -> PhonMark2.ASSUMED
                else -> PhonMark2.PLAIN
            }
            if (norm.inferredUmlaut > 0) inferred++

            syllables += Syllable2(
                raw = token + digit,
                normalized = body,
                onset = onset,
                final = finalPart,
                start = tokenStart,
                end = j,
                afterApostrophe = afterApostrophe,
                vowelInferred = norm.inferredUmlaut > 0,
                mark = mark,
                note = if (norm.inferredUmlaut > 0) "u 按 j/q/x/y 后读 ü 推定归一" else "最长前缀命中",
            )
            i = tokenStart + matchLen
            afterApostrophe = false
        }

        return SplitResult2(
            syllables = syllables,
            segmentCount = syllables.size,
            invalidCount = invalid,
            apostropheCount = apostrophes,
            inferredCount = inferred,
        )
    }

    /** 是否为音节内字符：字母、ü、v 代写、尾调数字。 */
    private fun isSyllableChar(c: Char): Boolean =
        c.isLetter() || c == 'v' || c == 'ü' || c.isDigit()

    /** 取规范体最长合法前缀长度；无命中返 0。 */
    private fun longestValidPrefix(normalized: String): Int {
        for (len in normalized.length downTo 1) {
            if (normalized.substring(0, len) in PhonTables2.CANONICAL) return len
        }
        return 0
    }

    private fun invalidPiece(c: Char, index: Int, afterApostrophe: Boolean, note: String): Syllable2 =
        Syllable2(
            raw = c.toString(), normalized = "", onset = "", final = "",
            start = index, end = index + 1, afterApostrophe = afterApostrophe,
            vowelInferred = false, mark = PhonMark2.INVALID, note = note,
        )
}
