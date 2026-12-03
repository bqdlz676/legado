package io.legado.app.core.text.layout.verse

import kotlin.math.floor

/** 诗两句一行之间的间隔：全角空，承接对仗两句的视觉气口。 */
private const val POEM_SEPARATOR = "　"

/**
 * 排版规格：版心宽、行高、单字估宽、片间气口、题下气口。尺寸全部由调用方注入，
 * 本件不读资产、不测量字形；真实字宽测量归渲染接线层。
 *
 * @property availableWidth 版心可用宽（px），居中与折行的总盘子。
 * @property lineHeight 单行行高（px）；折行多行按行数叠乘。
 * @property charWidth 单字估宽（px）：题宽与容量字数估算用。
 * @property stanzaGap 片间气口（px）：词上下片之间空一行的高度。
 * @property titleGap 题下气口（px）：题与正文首行之间的距离。
 */
data class VerseSpec(
    val availableWidth: Int,
    val lineHeight: Int = 20,
    val charWidth: Int = 10,
    val stanzaGap: Int = 20,
    val titleGap: Int = 20,
) {
    /** 一行可容字数（按单字估宽折算）；单字宽 ≤0 时不除零，退到不限容量。 */
    val maxCharsPerLine: Int
        get() = when {
            charWidth <= 0 -> Int.MAX_VALUE
            availableWidth <= 0 -> Int.MAX_VALUE
            else -> floor(availableWidth.toDouble() / charWidth).toInt().coerceAtLeast(1)
        }
}

/**
 * 一条落位排版行：所属片、角色、文本、左空、纵向 y、是否折行所得。
 *
 * @property stanzaIndex 片序号；题行为 -1。
 * @property role 题 / 正文 / 注。
 * @property text 本行文本；折行只在句读处断开，不丢字、不硬切。
 * @property x 左空（px）；题居中时为算定左空，正文行左空为 0。
 * @property y 首行顶部 y（正文区坐标，自页顶 0 起）。
 * @property wrapped 本行是否由超宽句读折行产生。
 */
data class LaidLine(
    val stanzaIndex: Int,
    val role: VerseRole,
    val text: String,
    val x: Int,
    val y: Int,
    val wrapped: Boolean,
)

/**
 * 韵文排版内核：题居中、诗两句一行、词按片分段且片间空一行、长句只在句读处折行。
 * 纯几何与文本切分，不绑渲染；分页口径归 [VersePager]。
 */
class VerseLayout {

    /** 执行排布；同一输入重复调用结果一致（无随机、无状态残留）。 */
    fun layout(verse: Verse, spec: VerseSpec): VerseLayoutResult {
        val lines = mutableListOf<LaidLine>()
        val stanzaHeights = mutableListOf<Int>()
        var y = 0

        // 题居中：左空 =（版心宽 − 题宽）/2，向下取整、不为负；题宽 = 字数 × 单字估宽。
        verse.title?.let { title ->
            val titleWidth = title.length * spec.charWidth
            val x = floor((spec.availableWidth - titleWidth) / 2.0).toInt().coerceAtLeast(0)
            lines += LaidLine(-1, VerseRole.TITLE, title, x, y, wrapped = false)
            y += spec.lineHeight + spec.titleGap
        }

        verse.stanzas.forEachIndexed { index, stanza ->
            val startY = y
            val stanzaLines = layoutStanza(verse.kind, index, stanza.lines, spec)
            stanzaLines.forEach { line ->
                lines += line.copy(y = y)
                y += spec.lineHeight
            }
            stanzaHeights += y - startY
            // 片间空一行：末片之后不再加气口。
            if (index < verse.stanzas.lastIndex) y += spec.stanzaGap
        }

        return VerseLayoutResult(verse, spec, lines.toList(), stanzaHeights.toList())
    }

    /** 按体裁分派：诗两句一行；其余（词 / 赋 / 骈 / 未知）逐句排，超宽在句读处折。 */
    private fun layoutStanza(
        kind: VerseKind,
        index: Int,
        rawLines: List<String>,
        spec: VerseSpec,
    ): List<LaidLine> = when (kind) {
        VerseKind.POEM -> layoutPoem(index, rawLines, spec)
        else -> layoutProseLines(rawLines, index, spec)
    }

    /** 诗两句一行：两句合一行放得下才并，放不下退成单行，不挤宽超版心。 */
    private fun layoutPoem(
        index: Int,
        lines: List<String>,
        spec: VerseSpec,
    ): List<LaidLine> {
        val rows = mutableListOf<LaidLine>()
        var i = 0
        while (i < lines.size) {
            val first = lines[i]
            val second = lines.getOrNull(i + 1)
            val combined = if (second != null) first + POEM_SEPARATOR + second else first
            if (second != null && combined.length <= spec.maxCharsPerLine) {
                rows += LaidLine(index, VerseRole.BODY, combined, 0, 0, wrapped = false)
                i += 2
            } else {
                rows += LaidLine(index, VerseRole.BODY, first, 0, 0, wrapped = false)
                i += 1
            }
        }
        return rows
    }

    /** 散句逐行落位；超宽行交句读折行，折点只在停顿字符之后。 */
    private fun layoutProseLines(
        lines: List<String>,
        index: Int,
        spec: VerseSpec,
    ): List<LaidLine> {
        val out = mutableListOf<LaidLine>()
        for (line in lines) {
            val parts = breakAtClause(line, spec.maxCharsPerLine)
            parts.forEachIndexed { k, part ->
                out += LaidLine(
                    stanzaIndex = index,
                    role = VerseRole.BODY,
                    text = part,
                    x = 0,
                    y = 0,
                    wrapped = parts.size > 1 && k > 0,
                )
            }
        }
        return out
    }
}

/**
 * 句读折行：容量内取最后一个停顿字符作折点，折点落在该字符之后；容量内无句读时
 * 整行保留溢出，交渲染层滚动处理，仍不在实字中间硬切。
 */
internal fun breakAtClause(text: String, maxChars: Int): List<String> {
    if (text.length <= maxChars) return listOf(text)
    val parts = mutableListOf<String>()
    var rest = text
    while (rest.length > maxChars) {
        val breakAt = lastClauseIndex(rest, maxChars)
        if (breakAt < 0) {
            parts += rest
            return parts
        }
        parts += rest.substring(0, breakAt + 1)
        rest = rest.substring(breakAt + 1)
    }
    parts += rest
    return parts
}

/** 容量内最后一个句读字符下标；没有则 -1。 */
private fun lastClauseIndex(text: String, maxChars: Int): Int {
    var hit = -1
    val end = maxChars.coerceAtMost(text.length)
    for (i in 0 until end) {
        if (text[i] in CLAUSE_PUNCT) hit = i
    }
    return hit
}

/**
 * 排版结果：原模型回指 + 规格 + 落位行 + 各片纵向占用高；分页与统计由后续件派生。
 */
data class VerseLayoutResult(
    val verse: Verse,
    val spec: VerseSpec,
    val lines: List<LaidLine>,
    val stanzaHeights: List<Int>,
) {
    /** 落位总行数；空模型为 0。 */
    val lineCount: Int get() = lines.size
}
