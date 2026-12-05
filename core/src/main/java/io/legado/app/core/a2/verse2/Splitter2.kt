package io.legado.app.core.a2.verse2

/**
 * 分句内核核心件：五七言切分、对仗位置标注、长短句容错、标点与衬字剥离。
 *
 * 为什么先剥衬字标点再数句宽：句宽只认汉字，标点、引号、括号衬字若计入会把五言
 * 误判成长短句；先剥离得干净汉字串，再归五 / 七 / 其他，形制判断才有同一口径。
 * 对仗联只在两句句宽相等时标注对位槽位，宽窄不齐的联不硬配，避免错位对仗。
 */
object ClauseSplitter2 {

    /** 单句汉字宽上限；超过视为衬字未剥净，走钳制回落而不是当成正常长短句。 */
    private const val MAX_PLAIN_WIDTH = 11

    /** 句读断点：换行 / 句号 / 问号 / 叹号（中西文）。 */
    private val LINE_ENDS = charArrayOf('\n', '。', '？', '！', '?', '!')

    /**
     * 原始文本按句读切成句序列后归算分句回执。
     *
     * @param text 待切原始诗文
     */
    fun split(text: String): VerseSplitReport2 {
        // 句读末尾的断点会留出空尾段，过滤后再归算；逐句保序口径留给 [splitLines]。
        val lines = text.split(*LINE_ENDS).map { it.trim() }.filter { it.isNotEmpty() }
        return splitLines(lines)
    }

    /**
     * 按已切开的句序列归算分句回执。
     *
     * @param lines 逐句序列；空序列或全空白判 INVALID
     */
    fun splitLines(lines: List<String>): VerseSplitReport2 {
        if (lines.isEmpty() || lines.all { it.isBlank() }) {
            return VerseSplitReport2(
                clauses = emptyList(),
                pairs = emptyList(),
                lineCount = lines.size,
                uniformWidth = 0,
                malformed = true,
                mark = ClauseMark2.INVALID,
            )
        }

        val clauses = lines.mapIndexed { index, raw ->
            val (hanzi, stripped) = stripAuxiliary(raw)
            val width = hanzi.length
            val kind = when (width) {
                5 -> ClauseWidth2.FIVE
                7 -> ClauseWidth2.SEVEN
                else -> ClauseWidth2.OTHER
            }
            ClauseUnit2(
                lineIndex = index,
                raw = raw,
                hanzi = hanzi,
                width = width,
                widthKind = kind,
                strippedAux = stripped,
                malformed = width != 5 && width != 7,
            )
        }

        val widths = clauses.map { it.width }
        val uniformWidth = if (widths.all { it == widths.first() }) widths.first() else 0
        val malformed = clauses.any { it.malformed } || uniformWidth == 0
        val pairs = pairParallel(clauses)

        val mark = when {
            clauses.any { it.width > MAX_PLAIN_WIDTH } -> ClauseMark2.CLAMPED
            malformed -> ClauseMark2.ASSUMED
            else -> ClauseMark2.PLAIN
        }
        return VerseSplitReport2(clauses, pairs, lines.size, uniformWidth, malformed, mark)
    }

    /**
     * 衬字括号段整段剥离，再剥标点与非汉字；返汉字串与被剥离字符总数。
     *
     * 为什么衬字按整段删而不是逐字剔：曲里衬字常成组出现于括号内，整段删除能保住
     * 正文语序；逐字剔会把括号残留也算进句宽，口径偏宽。
     */
    fun stripAuxiliary(raw: String): Pair<String, Int> {
        val noBracket = stripBrackets(raw)
        val hanzi = noBracket.filter { isCjk(it) }
        val stripped = raw.length - hanzi.length
        return hanzi to stripped
    }

    /** 成对括号（全角 / 半角）内的衬字段整段删除；括号未闭合时尾段一并弃去。 */
    private fun stripBrackets(text: String): String {
        val out = StringBuilder()
        var depth = 0
        for (c in text) {
            when (c) {
                '（', '(' -> depth++
                '）', ')' -> depth = (depth - 1).coerceAtLeast(0)
                else -> if (depth == 0) out.append(c)
            }
        }
        return out.toString()
    }

    /** 相邻两句成联：句宽相等且非零才标注对位槽位；宽窄不齐不硬配。 */
    private fun pairParallel(clauses: List<ClauseUnit2>): List<ParallelPair2> {
        val pairs = mutableListOf<ParallelPair2>()
        var i = 0
        while (i + 1 < clauses.size) {
            val left = clauses[i]
            val right = clauses[i + 1]
            if (left.width > 0 && left.width == right.width) {
                pairs.add(ParallelPair2(i, i + 1, (0 until left.width).toList(), left.width))
            }
            i += 2
        }
        return pairs
    }

    /** CJK 统一表意文字基本平面判定；扩展区字同样不计入汉字宽。 */
    private fun isCjk(char: Char): Boolean = char.code in 0x4E00..0x9FFF
}
