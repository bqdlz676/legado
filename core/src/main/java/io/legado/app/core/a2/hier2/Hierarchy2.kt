package io.legado.app.core.a2.hier2

/**
 * 编号层级归一内核（纯计算）。
 *
 * 职责边界：只吃 `String` / `List<String>`，不读文件、不接 IO、不持线程；
 * 混排体例（1.1 / 一、/（一）/③/IV.）映射到同一层级轴，跳级修补钳制，
 * 重复编号留痕标注。目录树建树与缩进排版归上层引擎。
 */
object Hierarchy2 {

    private val arabicDot = Regex("^(\\d+(?:\\.\\d+)+)")
    private val chineseDun = Regex("^([一二三四五六七八九十百]+)、")
    private val parenFull = Regex("^（([一二三四五六七八九十]+)）")
    private val parenHalf = Regex("^\\(([一二三四五六七八九十]+)\\)")
    private val circled = Regex("^([①-⑳])")
    private val roman = Regex("^([IVXLCDM]+)[.、]")

    private fun invalidNode(line: String): HierNode2 =
        HierNode2(line, HierKind2.NONE, 0, emptyList(), "", duplicate = false, repaired = false, mark = Mark2.INVALID)

    /**
     * 解析单行行首编号。
     *
     * @param line 单行文本
     * @return 层级节点回执；无体例行记 INVALID，level 为 0
     */
    fun parseLine(line: String): HierNode2 {
        val trimmed = line.trim()

        arabicDot.find(trimmed)?.let { m ->
            val seq = m.groupValues[1].split('.').map { it.toInt() }
            return HierNode2(
                raw = m.groupValues[1],
                kind = HierKind2.ARABIC_DOT,
                level = seq.size,
                sequence = seq,
                label = trimmed.substring(m.range.last + 1).trim(),
                duplicate = false,
                repaired = false,
                mark = Mark2.PLAIN,
            )
        }

        chineseDun.find(trimmed)?.let { m ->
            val value = NumberKind2.chineseNumeral(m.groupValues[1]) ?: return invalidNode(trimmed)
            return HierNode2(
                raw = m.groupValues[1],
                kind = HierKind2.CHINESE_DUN,
                level = 1,
                sequence = listOf(value),
                label = trimmed.substring(m.range.last + 1).trim(),
                duplicate = false,
                repaired = false,
                mark = Mark2.PLAIN,
            )
        }

        (parenFull.find(trimmed) ?: parenHalf.find(trimmed))?.let { m ->
            val value = NumberKind2.chineseNumeral(m.groupValues[1]) ?: return invalidNode(trimmed)
            return HierNode2(
                raw = m.groupValues[1],
                kind = HierKind2.PAREN_CHINESE,
                level = 2,
                sequence = listOf(value),
                label = trimmed.substring(m.range.last + 1).trim(),
                duplicate = false,
                repaired = false,
                mark = Mark2.PLAIN,
            )
        }

        circled.find(trimmed)?.let { m ->
            val value = NumberKind2.circledDigit(m.groupValues[1][0]) ?: return invalidNode(trimmed)
            return HierNode2(
                raw = m.groupValues[1],
                kind = HierKind2.CIRCLED,
                level = 3,
                sequence = listOf(value),
                label = trimmed.substring(m.range.last + 1).trim(),
                duplicate = false,
                repaired = false,
                mark = Mark2.PLAIN,
            )
        }

        roman.find(trimmed)?.let { m ->
            val value = NumberKind2.romanToInt(m.groupValues[1]) ?: return invalidNode(trimmed)
            return HierNode2(
                raw = m.groupValues[1],
                kind = HierKind2.ROMAN,
                level = 2,
                sequence = listOf(value),
                label = trimmed.substring(m.range.last + 1).trim(),
                duplicate = false,
                repaired = false,
                mark = Mark2.PLAIN,
            )
        }

        return invalidNode(trimmed)
    }

    /**
     * 批量归一：逐行解析，做跳级修补与重复编号标注。
     *
     * 跳级口径：当前层级 > 上一合法层级 +1 时，压回上一层级 +1，记 CLAMPED / repaired；
     * 重复口径：同体例同序列再次出现，记 duplicate 与 ASSUMED，不删条目。
     */
    fun normalize(lines: List<String>): List<HierNode2> {
        val seen = mutableSetOf<String>()
        var prevLevel = 0
        return lines.map { line ->
            val node = parseLine(line)
            var level = node.level
            var repaired = false
            var mark = node.mark

            if (prevLevel > 0 && node.kind != HierKind2.NONE && node.level > prevLevel + 1) {
                level = prevLevel + 1
                repaired = true
                mark = Mark2.CLAMPED
            }

            val key = node.kind.name + ":" + node.sequence.joinToString(".")
            val duplicate = seen.contains(key)
            seen.add(key)

            val finalMark = when {
                mark == Mark2.INVALID -> Mark2.INVALID
                repaired -> Mark2.CLAMPED
                duplicate -> Mark2.ASSUMED
                else -> mark
            }

            if (node.kind != HierKind2.NONE) prevLevel = level
            node.copy(level = level, duplicate = duplicate, repaired = repaired, mark = finalMark)
        }
    }
}
