package io.legado.app.core.bookidentity.norm

/**
 * 作者名归一化：剔除著译尾缀与国籍标注，多作者排序后拼接，保证同人不同写法可比。
 */
object AuthorNormalizer {

    // 著译类尾缀：位于作者名末尾，属于职务标注而非名字本身。
    private val SUFFIXES = listOf("编著", "译著", "口述", "整理", "著", "编", "译")

    /** 去国籍方括号：如 [英] 乔治·奥威尔，方括号内为国籍，不参与作者比较。 */
    private fun stripNationality(input: String): String {
        val sb = StringBuilder(input.length)
        var inBracket = false
        for (ch in input) {
            when (ch) {
                '[', '【' -> inBracket = true
                ']', '】' -> inBracket = false
                else -> if (!inBracket) sb.append(ch)
            }
        }
        return sb.toString()
    }

    /** 去除尾部著译标注：反复剥离直到稳定，避免"编著"被先按"著"截断。 */
    private fun stripRoleSuffix(input: String): String {
        var current = input.trim()
        var changed = true
        while (changed) {
            changed = false
            for (suffix in SUFFIXES.sortedByDescending { it.length }) {
                if (current.endsWith(suffix)) {
                    current = current.removeSuffix(suffix).trim()
                    changed = true
                    break
                }
            }
        }
        return current
    }

    /** 多作者切分：分隔符可能是顿号/逗号/斜杠/分号，统一切开后逐人归一。 */
    private fun splitAuthors(input: String): List<String> {
        val parts = input.split('、', '，', ',', '/', '／', ';', '；')
        return parts.map { it.trim() }.filter { it.isNotEmpty() }
    }

    /**
     * 归一入口：去国籍括号 → 多人切分 → 逐人去尾缀 → 排序后顿号拼接。
     * 排序保证"A、B"与"B、A"两种写法归一成同一串。
     */
    fun of(raw: String): String {
        if (raw.isBlank()) return ""
        val noNation = stripNationality(raw)
        val authors = splitAuthors(noNation)
            .map { stripRoleSuffix(it) }
            .filter { it.isNotEmpty() }
        return authors.sorted().joinToString("、")
    }
}
