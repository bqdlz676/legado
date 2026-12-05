package io.legado.app.core.a2.fold2

/**
 * 折叠归并内核：大小写折叠、全半角归一、兼容分解简化、折叠键生成。
 *
 * 为什么显式分三步：归一键要可对账——上层要知道「同一归并结果是靠半角归一、
 * 小写化还是连字简化得来」，混在一次 lowercasing 里无法留痕。三步顺序固定：
 * 全半角 → 大小写 → 兼容简化。
 */
object Folder2 {

    /** 连字兼容分解表：码点 → 展开串。 */
    private val ligatures: Map<Int, String> = mapOf(
        0xFB00 to "ff",
        0xFB01 to "fi",
        0xFB02 to "fl",
        0xFB03 to "ffi",
        0xFB04 to "ffl",
        0xFB05 to "st",
        0xFB06 to "st",
    )

    /** 把 UTF-16 串拆成码点序列（代理对计 1 个码点）。 */
    fun codepoints(text: String): List<Int> {
        val out = ArrayList<Int>()
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            out.add(cp)
            i += Character.charCount(cp)
        }
        return out
    }

    /** 大小写折叠：ASCII 大写转小写；ß / ẞ 折成 ss；长 s ſ 折成 s。 */
    fun caseFold(text: String): String = buildString {
        for (cp in codepoints(text)) {
            when {
                cp == 0x00DF -> append("ss")
                cp == 0x1E9E -> append("ss")
                cp == 0x017F -> append('s')
                cp in 0x41..0x5A -> append((cp + 32).toChar())
                else -> append(String(Character.toChars(cp)))
            }
        }
    }

    /** 全半角归一：全角 ASCII / 符号折半角；表意空格折普通空格。 */
    fun normalizeWidth(text: String): String = buildString {
        for (cp in codepoints(text)) {
            when {
                cp == 0x3000 -> append(' ')
                cp in 0xFF01..0xFF5E -> append((cp - 0xFEE0).toChar())
                cp == 0xFFE1 -> append(0xA2.toChar())
                cp == 0xFFE3 -> append(0xA3.toChar())
                cp == 0xFFE5 -> append(0xA5.toChar())
                else -> append(String(Character.toChars(cp)))
            }
        }
    }

    /** 兼容分解简化：连字展开；不换行空白 / 软连字符 / 不换行连字符归位。 */
    fun compatSimplify(text: String): String = buildString {
        for (cp in codepoints(text)) {
            when {
                cp == 0x00A0 -> append(' ')
                cp == 0x00AD -> Unit // 软连字符直接剔除
                cp == 0x2011 -> append('-')
                ligatures.containsKey(cp) -> append(ligatures.getValue(cp))
                else -> append(String(Character.toChars(cp)))
            }
        }
    }

    /**
     * 折叠主管线：全半角 → 大小写 → 兼容简化；工序留痕；超长截断记 CLAMPED。
     */
    fun fold(text: String, maxKeyLength: Int = 64): FoldToken2 {
        if (text.isEmpty()) {
            return FoldToken2("", "", emptyList(), FoldMark2.INVALID)
        }
        val widthNormed = normalizeWidth(text)
        val widthChanged = widthNormed != text
        val cased = caseFold(widthNormed)
        val caseChanged = cased != widthNormed
        val compat = compatSimplify(cased)
        val compatChanged = compat != cased

        val steps = buildList {
            if (widthChanged) add(FoldStep2.WIDTH_NORM)
            if (caseChanged) add(FoldStep2.CASE_FOLD)
            if (compatChanged) add(FoldStep2.COMPAT_SIMPLIFY)
            if (isEmpty()) add(FoldStep2.PASSTHROUGH)
        }

        val assumed = codepoints(text).any { it in 0xE000..0xF8FF }
        var out = compat
        var clamped = false
        if (out.length > maxKeyLength) {
            out = out.substring(0, maxKeyLength)
            clamped = true
        }
        val mark = when {
            clamped -> FoldMark2.CLAMPED
            assumed -> FoldMark2.ASSUMED
            else -> FoldMark2.PLAIN
        }
        return FoldToken2(text, out, steps, mark)
    }

    /**
     * 生成归一键：折叠后把连续空白压实为单空格并去首尾空白。
     */
    fun foldKey(text: String, maxKeyLength: Int = 64): FoldKey2 {
        val token = fold(text, maxKeyLength)
        if (token.mark == FoldMark2.INVALID) {
            return FoldKey2("", emptyList(), FoldMark2.INVALID)
        }
        val collapsed = token.folded
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
            .joinToString(" ")
        return FoldKey2(collapsed, codepoints(collapsed), token.mark)
    }
}
