package io.legado.app.ui.book.read.ink

/**
 * 脚注上标形态归一 + 章末尾注块聚合纯 JVM 探针（对账 A6、A7）。
 *
 * 单一映射出口：上标数字 `¹²³⁴⁵⁶⁷⁸⁹⁰`、圈码 `①…⑳`、符号 `*`/`†`/`‡` 与既有
 * `[N]`/`〔N〕` 数字标号一律从 [normalizeToken] 归一到脚注 id；[InkFootnoteAnchor]
 * 与 [InkFootnoteJumpCore] 两侧共用本件的正则与归一函数，不各写一遍 `¹ -> 1`。
 *
 * 纯 JVM：不引用 View / Context / ReadBook，普通单测可构造。
 */
object InkFootnoteSpanProbe {

    /** 上标数字字符 → 普通阿拉伯数字字符。 */
    private val superscriptMap: Map<Char, Char> = mapOf(
        '⁰' to '0', '¹' to '1', '²' to '2', '³' to '3', '⁴' to '4',
        '⁵' to '5', '⁶' to '6', '⁷' to '7', '⁸' to '8', '⁹' to '9',
    )

    /** 圈码十进制起点：① = U+2460。 */
    private const val circledFirst: Int = 0x2460

    /** 圈码十进制终点：⑳ = U+2473。 */
    private const val circledLast: Int = 0x2473

    /** 符号脚注标号（星号 / 匕首 / 双匕首）。 */
    private val symbols: Set<Char> = setOf('*', '†', '‡')

    /** 注 / 尾注块标题词（整行仅标题词，可带尾随冒号）。 */
    private val headings: Set<String> = setOf(
        "注", "注释", "注解", "注文", "注脚", "脚注", "尾注", "附注",
    )

    /**
     * 脚注正文段行首标号：Anchor / JumpCore 共用的唯一定义。
     * 既有支（前缀强制，旧口径不变）：`注N` / `【注N】` / `【N】` / `[N]` / `〔N〕`；
     * 扩面支：圈码 `①…⑳`、上标数字串、符号 `*`/`†`/`‡` 直接在行首。
     */
    val noteLineRegex: Regex = Regex(
        """^\s*(?:【注|【|注|\[|〔)\s*(\d+)\s*(?:】|】|]|〕)?\s*[:：.、]?""" +
            """|^\s*([①-⑳])\s*[:：.、]?""" +
            """|^\s*([¹²³⁴⁵⁶⁷⁸⁹⁰]+)\s*[:：.、]?""" +
            """|^\s*([*†‡])\s*[:：.、]?""",
    )

    /**
     * 正文上标引用标号：Anchor / JumpCore 共用的唯一定义。
     * 既有 `[N]` / `〔N〕`；扩面圈码 `①…⑳`、上标数字串、符号 `*`/`†`/`‡`。
     */
    val refRegex: Regex = Regex(
        """(?:\[\s*(\d+)\s*\]|〔\s*(\d+)\s*〕|([①-⑳])|([¹²³⁴⁵⁶⁷⁸⁹⁰]+)|([*†‡]))""",
    )

    /**
     * 抽取一段文本里所有可跳的脚注引用 id（注文内二次引用用）。
     *
     * 口径：先 [maskEmphasis] 屏蔽强调星号，再用唯一 [refRegex] 扫描，逐个 [normalizeToken] 归一；
     * 归一失败跳过，重复 id 只留第一次出现。返回顺序 = 文本出现顺序。
     */
    fun footnoteRefsIn(text: String): List<String> {
        if (text.isEmpty()) return emptyList()
        val masked = maskEmphasis(text)
        val out = LinkedHashSet<String>()
        refRegex.findAll(masked).forEach { match ->
            // 取首个非空捕获组归一（`[2]` / `〔2〕` 的组内数字，圈码 / 上标 / 符号组原值）；
            // 不能用 match.value——`[2]` 整串含括号，normalizeToken 归一为 null 会把方括号标号漏抽。
            val id = matchedId(match)
            if (id != null && id.isNotBlank()) out.add(id)
        }
        return out.toList()
    }

    /**
     * 屏蔽成对星号（正文强调 / markdown 残留），避免把 `*强调*` 误认成脚注引用。
     *
     * 做法：把成对的两个 `*` 换成空格，**字符串长度不变**，所以字符位（`offset` / `chapterPosition`）
     * 不会位移；单星号（行首注文标号 `* 注文`、真正的星号脚注）原样保留。
     * 只处理"同一段内、内部无换行、跨度 ≤40 字"的成对形态，跨段长距离配对一律不动（宁可不屏蔽）。
     */
    fun maskEmphasis(text: String): String {
        if (text.indexOf('*') < 0) return text
        val chars = text.toCharArray()
        var open = -1
        for (i in chars.indices) {
            if (chars[i] != '*') continue
            if (open < 0) {
                open = i
                continue
            }
            val span = i - open - 1
            var hasNewline = false
            var j = open + 1
            while (j < i) {
                if (chars[j] == '\n') {
                    hasNewline = true
                    break
                }
                j++
            }
            if (span in 1..40 && !hasNewline) {
                chars[open] = ' '
                chars[i] = ' '
                open = -1
            } else {
                open = i
            }
        }
        return String(chars)
    }

    /**
     * 归一一个标号片段为脚注 id；不认（null / 空白 / 混形 / 越界圈码）返回 null。
     *
     * - 上标数字串 → 普通阿拉伯数字串（`¹²` → `12`）；
     * - 圈码单字 → 十进制序号（`①` → `1`，`⑳` → `20`）；
     * - 符号单字 → 符号本身（`*` / `†` / `‡`）；
     * - 纯数字串 → 原样；其余 → null。
     */
    fun normalizeToken(raw: String?): String? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null

        val mapped = text.mapNotNull { superscriptMap[it] }
        if (mapped.size == text.length) return mapped.joinToString("")

        if (text.length == 1) {
            val ch = text.first()
            circledDigit(ch)?.let { return it.toString() }
            if (ch in symbols) return ch.toString()
        }
        if (text.all { it.isDigit() }) return text
        return null
    }

    /** 取正则命中里首个非空捕获组并归一；无可归一标号返回 null。 */
    fun matchedId(match: MatchResult): String? {
        val raw = match.groupValues.drop(1).firstOrNull { it.isNotEmpty() } ?: return null
        return normalizeToken(raw)
    }

    /** 圈码序号（1 起）；非 `①…⑳` 圈码返回 null。 */
    fun circledDigit(ch: Char): Int? {
        val code = ch.code
        return if (code in circledFirst..circledLast) code - circledFirst + 1 else null
    }

    /** 符号标号判定；非 `*`/`†`/`‡` 返回 false。 */
    fun isSymbolMark(ch: Char): Boolean = ch in symbols

    /** 行首是否带显式标号（供尾注块排除已标号段落）。 */
    fun hasMarkedHead(line: String): Boolean = noteLineRegex.find(line) != null

    /** 整行是否为「注 / 注释 / 尾注 / …」标题行（尾随冒号可忽略）。 */
    fun isNoteHeading(line: String): Boolean {
        val trimmed = line.trim().trimEnd('：', ':').trim()
        return trimmed in headings
    }

    /**
     * 章末尾注块聚合：标题行起，其后连续的、**无行首标号**段落聚为一块；
     * 空行跳过不打断；遇下一标题另起一块。已有显式标号的段落交回行首正则口径，
     * 不进候选段落。
     */
    fun tailNoteBlocks(lines: List<String>): List<FootnoteTailBlock> {
        val blocks = ArrayList<FootnoteTailBlock>()
        var current: FootnoteTailBlock? = null
        lines.forEach { line ->
            if (isNoteHeading(line)) {
                val block = FootnoteTailBlock(heading = line.trim(), paragraphs = ArrayList())
                blocks.add(block)
                current = block
                return@forEach
            }
            val block = current ?: return@forEach
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@forEach
            if (hasMarkedHead(line)) return@forEach
            block.paragraphs.add(trimmed)
        }
        return blocks
    }
}

/** 尾注块：标题 + 块内无标号候选注文段（章内文档序）。 */
data class FootnoteTailBlock(
    val heading: String,
    val paragraphs: MutableList<String>,
)
