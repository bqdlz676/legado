package io.legado.app.core.compute

/**
 * 章节标题层级识别与编号样式归一只读内核（纯规则，纯 JVM，零平台依赖）。
 *
 * 为什么归 core：识别体裁（卷 / 部 / 回 / 章 / 节 / 序 / 跋）、判定编号体系（中文 / 阿拉伯 /
 * 罗马 / 无编号）、拆父子序号、标断号与并列，都是不依赖视图、时钟、全局状态的纯文本规则；
 * 本件不抓目录、不渲染目录页、不持有翻页状态，不 import `android.*` 与 `io.legado.app.ui.*`
 * （纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔与 W46 目录树、W79 卷内索引的分工〕W46 [CatalogTreeContract] 服务层级展示（归树、折叠、
 * 祖先链、分页），消费已归好层级的目录行，不解析编号字样；W79 [VolumeIndexBuilder] 服务正文
 * 词条索引页，记录单位是词条，不组织章节层级。本件只解析标题文本的层级与编号，出标准层级、
 * 序号、编号体系、父子序号、断号与并列标记；不建树、不聚词条，不持有也不调用 W46 / W79 类型。
 *
 * 〔口径冻结〕层级 0 起始：卷 0、部 1、回 / 章 2、节 3；序 / 跋 / 楔子 / 外传为非编号章，
 * 层级记 -1，不参与序号序列。断号不重排：跳号只标缺号段、保留原序号；换卷后子级重新计数。
 * 混合编号拆父 + 子序号；前缀链超两层属深度越界。残缺 / 非法输入落 sealed 四态互斥分支，
 * 禁 `null` 兜底、禁静默降级。
 */
object ChapterNumbering {

    /** 编号体系：标题序号使用的数字记法；无编号章取 [NumberingScheme.NONE]。 */
    enum class NumberingScheme {

        /** 中文数字（一、二、十、百、千；含「两」作二）。 */
        CHINESE_NUMERAL,

        /** 阿拉伯数字（0–9 组成的整数）。 */
        ARABIC_NUMERAL,

        /** 罗马数字（I / V / X / L / C / D / M，含 IV、IX 这类减位写法）。 */
        ROMAN_NUMERAL,

        /** 无编号：标题不含可识别序号，只按体裁或纯文本归位。 */
        NONE,
    }

    /**
     * 标题体裁：层级体裁与非编号体裁分列。层级体裁参与序号序列；非编号体裁只按标签归位。
     */
    enum class TitleKind {

        /** 卷：顶层，层级 0；常见写法「卷一」「第一卷」。 */
        VOLUME,

        /** 部：层级 1；常见写法「第一部」「部二」。 */
        PART,

        /** 回 / 章：层级 2；回目与章目同层，序列口径一致。 */
        CHAPTER,

        /** 节：层级 3；章下分节，为编号体裁最深一层。 */
        SECTION,

        /** 序 / 序言 / 楔子 / 引子 / 缘起：开篇非编号章，置于正文之前。 */
        PREFACE,

        /** 跋 / 后记 / 尾声 / 后序：收尾非编号章，置于正文之后。 */
        EPILOGUE,

        /** 外传 / 别传 / 附录：旁支非编号章，独立于正序列表归位。 */
        SIDE,

        /** 纯文本标题：识别不到层级关键词与序号，按原文保留。 */
        PLAIN,
    }

    /** 编号体裁允许的最深层级（节 = 3）；超出即层级深度越界分支。依据：卷 / 部 / 章 / 节四级。 */
    const val MAX_LEVEL: Int = 3

    /** 非编号体裁的层级占位：不参与层级序列，避免与 0..[MAX_LEVEL] 混淆。 */
    const val NON_NUMBERED_LEVEL: Int = -1

    /** 混合编号分隔符集合：「卷一·第3章」按这些字符拆父段 / 子段。 */
    private val MIXED_SEPARATORS: List<String> = listOf("·", "．", "・", "—", "-")

    /** 「第 X 章 / 回 / 节 / 卷 / 部」前缀。适用条件：以「第」起首，序号属三类记法之一，末尾可带体裁字。 */
    private val DI_PREFIX = Regex(
        """第\s*([IVXLCDM]+|[0-9]+|[〇零一二三四五六七八九十百千两]+)\s*([卷部回章节])?""",
    )

    /** 关键词前置（无「第」字）。适用条件：体裁字起首紧接序号，如「卷一」「部二」；组一体裁、组二序号。 */
    private val KEYWORD_LED = Regex(
        """^(卷|部|回|章|节)\s*([IVXLCDM]+|[0-9]+|[〇零一二三四五六七八九十百千两]+)""",
    )

    /** 裸序号前置。适用条件：序号起首跟分隔符（`.` / `、` / `．`），无关键词时按章层兜底，如「3. 葫芦案」。 */
    private val BARE_LEAD = Regex(
        """^([0-9]+|[IVXLCDM]+|[〇零一二三四五六七八九十百千两]+)\s*[.、．]""",
    )

    /** 层级关键词 → 体裁与标准层级表；表外关键词落 [TitleKind.PLAIN]，不猜层级。 */
    private val HIERARCHY_KEYWORDS: Map<String, Pair<TitleKind, Int>> = mapOf(
        "卷" to (TitleKind.VOLUME to 0),
        "部" to (TitleKind.PART to 1),
        "回" to (TitleKind.CHAPTER to 2),
        "章" to (TitleKind.CHAPTER to 2),
        "节" to (TitleKind.SECTION to 3),
    )

    /** 序类标签 → 体裁归位标签；按标题前缀匹配，先长后短避免「序言」被「序」截走。 */
    private val PREFACE_TAGS: List<String> = listOf("楔子", "引子", "序言", "前言", "缘起", "开篇", "序")

    /** 跋类标签 → 收尾非编号章；先长后短避免「后序」被「序」截走。 */
    private val EPILOGUE_TAGS: List<String> = listOf("后记", "后序", "余韵", "尾声", "跋")

    /** 旁支标签 → 外传 / 附录类非编号章。 */
    private val SIDE_TAGS: List<String> = listOf("外传", "别传", "附记", "附录")

    /** 中文数字位值：十 / 百 / 千；「零」「〇」只作数位占位，不进位。 */
    private val CN_DIGITS: Map<Char, Int> = mapOf(
        '〇' to 0, '零' to 0, '一' to 1, '二' to 2, '两' to 2, '三' to 3,
        '四' to 4, '五' to 5, '六' to 6, '七' to 7, '八' to 8, '九' to 9,
    )

    /** 罗马数字字符位值；减位写法由解析器按后值大于前值处理。 */
    private val ROMAN_DIGITS: Map<Char, Int> = mapOf(
        'I' to 1, 'V' to 5, 'X' to 10, 'L' to 50, 'C' to 100, 'D' to 500, 'M' to 1000,
    )

    /**
     * 归一后的单条标题（不可变纯数据；解析函数只读入参，不就地改字段）。
     * [ordinal] 本级序号（无编号为 null）；[parentOrdinal] / [parentScheme] 为混合编号拆出的父级；
     * [plainText] 去前缀后的正文；[parallel] 同序并列标记；[genreTag] 非编号体裁归位标签。
     */
    data class ParsedTitle(
        val original: String,
        val kind: TitleKind,
        val level: Int,
        val scheme: NumberingScheme,
        val ordinal: Int?,
        val parentOrdinal: Int?,
        val parentScheme: NumberingScheme?,
        val plainText: String,
        val parallel: Boolean,
        val genreTag: String?,
    )

    /** 断号留痕项：[afterOrdinal] 之后缺 [missingOrdinals]，原序号保留不重排，供置灰渲染。 */
    data class Gap(
        val level: Int,
        val kind: TitleKind,
        val afterOrdinal: Int,
        val missingOrdinals: List<Int>,
    )

    /** 冲突 / 拒绝留痕项：[offset] 为原表下标，[reason] 为冲突性质短句，供回源核对。 */
    data class Conflict(
        val offset: Int,
        val original: String,
        val reason: String,
    )

    /**
     * 编号归一封闭四态：建成 / 断号 / 歧义 / 数据不足，互斥禁 `null`。
     */
    sealed interface ChapterNumberingResult {

        /** 一次建成：无断号无冲突；[titles] 保原序，[scheme] 为全表多数编号体系（全无编号时为 NONE）。 */
        data class Parsed(
            val titles: List<ParsedTitle>,
            val scheme: NumberingScheme,
        ) : ChapterNumberingResult

        /** 断号建成：[gaps] 留缺号段，序号原样不重排；本态不可解释为序号连续。 */
        data class Gapped(
            val titles: List<ParsedTitle>,
            val gaps: List<Gap>,
            val reason: String,
        ) : ChapterNumberingResult

        /** 歧义 / 不可解：解析失败、层级越界、同序并列；[titles] 保留可解析条目，[conflicts] 留痕，禁止任选一条定位。 */
        data class Ambiguous(
            val titles: List<ParsedTitle>,
            val conflicts: List<Conflict>,
            val reason: String,
        ) : ChapterNumberingResult

        /** 数据不足 / 输入非法：空表、空白标题等残缺输入；不猜默认层级、不静默兜底。 */
        data class InsufficientData(val reason: String) : ChapterNumberingResult
    }

    /** 解析中间产物：成功条目带字段，失败条目留原文、下标与原因。 */
    private data class InternalRecord(
        val offset: Int,
        val title: ParsedTitle,
        val conflict: String?,
    )

    /** 序列键：体裁 + 层级 + 父级序号；换父级（换卷）子级序列重新计数，不跨卷比号。 */
    private data class SequenceKey(
        val kind: TitleKind,
        val level: Int,
        val parentOrdinal: Int?,
    )

    /** 序列登记态：上一条序号与已见序号集合，供断号与并列判定。 */
    private data class SequenceState(
        var lastOrdinal: Int?,
        val seen: MutableSet<Int>,
    )

    /**
     * 一次性解析整表标题：空表 / 空白闸 → 逐条识别体裁与序号 → 拆父子 → 断号 / 并列判定 → 四态收口。
     * 纯函数：不读时钟、不抛异常、不改入参；同输入两次调用结果一致。空表落 InsufficientData。
     */
    fun parse(titles: List<String>): ChapterNumberingResult {
        if (titles.isEmpty()) {
            return ChapterNumberingResult.InsufficientData("标题表为空，无章节标题可识别层级与编号")
        }
        val blankOffset = titles.indexOfFirst { it.isBlank() }
        if (blankOffset >= 0) {
            return ChapterNumberingResult.InsufficientData(
                "第 $blankOffset 条标题为空白，标题字段缺失，无法识别层级与编号",
            )
        }

        val records = titles.mapIndexed { offset, raw -> parseOne(offset, raw.trim()) }
        val conflicts = mutableListOf<Conflict>()
        val kept = mutableListOf<ParsedTitle>()
        val keptOffsets = mutableListOf<Int>()
        records.forEach { record ->
            if (record.conflict != null) {
                conflicts.add(Conflict(record.offset, record.title.original, record.conflict))
            } else {
                kept.add(record.title)
                keptOffsets.add(record.offset)
            }
        }

        val gaps = mutableListOf<Gap>()
        val states = mutableMapOf<SequenceKey, SequenceState>()
        kept.forEachIndexed { index, title ->
            val ordinal = title.ordinal ?: return@forEachIndexed
            val key = SequenceKey(title.kind, title.level, title.parentOrdinal)
            val state = states.getOrPut(key) { SequenceState(null, mutableSetOf()) }
            when {
                ordinal in state.seen -> {
                    // 同序并列：两条都保留并标 parallel；冲突留痕交上层定并列口径。
                    kept[index] = title.copy(parallel = true)
                    conflicts.add(Conflict(keptOffsets[index], title.original,
                        "同级同序号 $ordinal 并列出现，序号不唯一，需上层消歧"))
                }
                state.lastOrdinal != null && ordinal > state.lastOrdinal!! + 1 -> {
                    val missing = (state.lastOrdinal!! + 1) until ordinal
                    gaps.add(Gap(title.level, title.kind, state.lastOrdinal!!, missing.toList()))
                }
            }
            state.seen.add(ordinal)
            state.lastOrdinal = ordinal
        }

        val scheme = majorityScheme(kept)
        return when {
            conflicts.isNotEmpty() -> ChapterNumberingResult.Ambiguous(
                titles = kept,
                conflicts = conflicts,
                reason = "有 ${conflicts.size} 条标题序号解析失败 / 层级越界 / 同序并列，其余条目已解析",
            )
            gaps.isNotEmpty() -> ChapterNumberingResult.Gapped(
                titles = kept,
                gaps = gaps,
                reason = "同级序列存在 ${gaps.size} 段缺号，序号保持原样未重排",
            )
            else -> ChapterNumberingResult.Parsed(titles = kept, scheme = scheme)
        }
    }

    /**
     * 解析单条标题：体裁标签优先 → 混合前缀拆父子 → 单前缀序号识别 → 纯文本兜底。
     * 解析失败 / 越界不落异常，封进 [InternalRecord.conflict] 交上层收口。
     */
    private fun parseOne(offset: Int, raw: String): InternalRecord {
        val genre = matchGenre(raw)
        if (genre != null) {
            val (kind, tag) = genre
            val plain = stripGenreTag(raw, tag)
            return InternalRecord(
                offset = offset,
                title = ParsedTitle(
                    original = raw, kind = kind, level = NON_NUMBERED_LEVEL,
                    scheme = NumberingScheme.NONE, ordinal = null,
                    parentOrdinal = null, parentScheme = null,
                    plainText = plain, parallel = false, genreTag = tag,
                ),
                conflict = null,
            )
        }

        val segments = splitSegments(raw)
        if (segments != null && segments.size > 2) {
            return conflictRecord(offset, raw, "层级深度越界：前缀链 ${segments.size} 段，超过父 / 子两层上限")
        }
        if (segments != null && segments.size == 2) {
            val parent = parseSingle(offset, segments[0])
            val child = parseSingle(offset, segments[1])
            if (parent.conflict != null || child.conflict != null) {
                return conflictRecord(offset, raw, "混合前缀序号解析失败：${parent.conflict ?: child.conflict}")
            }
            val p = parent.title
            val c = child.title
            if (p.ordinal == null || c.ordinal == null) {
                // 两段并非都是编号前缀：整题退回单段解析，避免把正文间隔符误判成父子编号。
                return parseSingle(offset, raw)
            }
            if (p.level !in 0..MAX_LEVEL || c.level !in 0..MAX_LEVEL) {
                return conflictRecord(offset, raw, "层级深度越界：父级 ${p.level} 或子级 ${c.level} 超出 0..$MAX_LEVEL")
            }
            return InternalRecord(
                offset = offset,
                title = c.copy(
                    parentOrdinal = p.ordinal,
                    parentScheme = p.scheme,
                    plainText = c.plainText,
                ),
                conflict = null,
            )
        }

        return parseSingle(offset, raw)
    }

    /** 解析单段（无子前缀）：第 X 前缀 → 关键词前置 → 裸序号前置 → 纯文本。 */
    private fun parseSingle(offset: Int, raw: String): InternalRecord {
        DI_PREFIX.find(raw)?.let { match ->
            val numeralText = match.groupValues[1]
            val keyword = match.groupValues[2].ifBlank { null }
            val scheme = classifyScheme(numeralText)
            val ordinal = parseNumeral(numeralText, scheme)
                ?: return conflictRecord(offset, raw, "序号「$numeralText」解析失败：不在中文 / 阿拉伯 / 罗马数字记法内")
            val kindAndLevel = keyword?.let { HIERARCHY_KEYWORDS[it] }
            val kind = kindAndLevel?.first ?: TitleKind.CHAPTER
            val level = kindAndLevel?.second ?: 2
            if (level !in 0..MAX_LEVEL) {
                return conflictRecord(offset, raw, "层级深度越界：识别层级 $level 超出 0..$MAX_LEVEL")
            }
            val plain = stripMatch(raw, match.range).trim().trim('：', ' ', '·', '．')
            return InternalRecord(
                offset = offset,
                title = ParsedTitle(
                    original = raw, kind = kind, level = level, scheme = scheme,
                    ordinal = ordinal, parentOrdinal = null, parentScheme = null,
                    plainText = plain, parallel = false, genreTag = null,
                ),
                conflict = null,
            )
        }

        KEYWORD_LED.find(raw)?.let { match ->
            val keyword = match.groupValues[1]
            val numeralText = match.groupValues[2]
            val scheme = classifyScheme(numeralText)
            val ordinal = parseNumeral(numeralText, scheme)
                ?: return conflictRecord(offset, raw, "序号「$numeralText」解析失败：不在三类记法内")
            val (kind, level) = HIERARCHY_KEYWORDS.getValue(keyword)
            val plain = stripMatch(raw, match.range).trim().trim('：', ' ', '·', '．')
            return InternalRecord(
                offset = offset,
                title = ParsedTitle(
                    original = raw, kind = kind, level = level, scheme = scheme,
                    ordinal = ordinal, parentOrdinal = null, parentScheme = null,
                    plainText = plain, parallel = false, genreTag = null,
                ),
                conflict = null,
            )
        }

        BARE_LEAD.find(raw)?.let { match ->
            val numeralText = match.groupValues[1]
            val scheme = classifyScheme(numeralText)
            val ordinal = parseNumeral(numeralText, scheme)
                ?: return conflictRecord(offset, raw, "裸序号「$numeralText」解析失败")
            val plain = stripMatch(raw, match.range).trim().trim('：', ' ', '·', '．')
            return InternalRecord(
                offset = offset,
                title = ParsedTitle(
                    original = raw, kind = TitleKind.CHAPTER, level = 2, scheme = scheme,
                    ordinal = ordinal, parentOrdinal = null, parentScheme = null,
                    plainText = plain, parallel = false, genreTag = null,
                ),
                conflict = null,
            )
        }

        return InternalRecord(
            offset = offset,
            title = ParsedTitle(
                original = raw, kind = TitleKind.PLAIN, level = NON_NUMBERED_LEVEL,
                scheme = NumberingScheme.NONE, ordinal = null,
                parentOrdinal = null, parentScheme = null,
                plainText = raw, parallel = false, genreTag = null,
            ),
            conflict = null,
        )
    }

    /** 体裁标签匹配：序 / 跋 / 旁支三类；返回体裁与标签原文，未命中返回 `null`。 */
    private fun matchGenre(raw: String): Pair<TitleKind, String>? {
        PREFACE_TAGS.firstOrNull { raw.startsWith(it) }?.let { return TitleKind.PREFACE to it }
        EPILOGUE_TAGS.firstOrNull { raw.startsWith(it) }?.let { return TitleKind.EPILOGUE to it }
        SIDE_TAGS.firstOrNull { raw.startsWith(it) }?.let { return TitleKind.SIDE to it }
        return null
    }

    /** 去掉体裁标签后的正文；标签后紧跟的分隔符一并剔除。 */
    private fun stripGenreTag(raw: String, tag: String): String =
        raw.removePrefix(tag).trim().trim('：', ' ', '·', '．')

    /**
     * 混合前缀切段：标题含任一分隔符时返回去空后的段列表；不含分隔符返回 `null`。
     * 段内能否识别序号由 [parseSingle] 各自判定，本函数只切段，不猜父子归属。
     */
    private fun splitSegments(raw: String): List<String>? {
        val sep = MIXED_SEPARATORS.firstOrNull { raw.contains(it) } ?: return null
        return raw.split(sep).map { it.trim() }.filter { it.isNotBlank() }
    }

    /** 截掉正则命中区间后的剩余文本；不用已废弃的 removeRange 扩展。 */
    private fun stripMatch(raw: String, range: IntRange): String =
        raw.substring(0, range.first) + raw.substring(range.last + 1)

    /** 序号记法分类：纯数字 → 阿拉伯；纯罗马字符 → 罗马；中文数字字符 → 中文。 */
    private fun classifyScheme(text: String): NumberingScheme = when {
        text.all { it in '0'..'9' } -> NumberingScheme.ARABIC_NUMERAL
        text.all { it in ROMAN_DIGITS.keys } -> NumberingScheme.ROMAN_NUMERAL
        else -> NumberingScheme.CHINESE_NUMERAL
    }

    /** 按记法解析序号；记法不支持或字符越表返回 `null`，由上层落解析失败分支。 */
    private fun parseNumeral(text: String, scheme: NumberingScheme): Int? = when (scheme) {
        NumberingScheme.ARABIC_NUMERAL -> text.toIntOrNull()
        NumberingScheme.ROMAN_NUMERAL -> parseRoman(text)
        NumberingScheme.CHINESE_NUMERAL -> parseChinese(text)
        NumberingScheme.NONE -> null
    }

    /** 中文数字解析：支持 0..9999，数位「十 / 百 / 千」进位，「零」「〇」占位不进位。 */
    private fun parseChinese(text: String): Int? {
        if (text.isEmpty()) return null
        var result = 0
        var current = 0
        for (ch in text) {
            when (ch) {
                in CN_DIGITS.keys -> current = CN_DIGITS.getValue(ch)
                '十', '百', '千' -> {
                    val unit = when (ch) {
                        '十' -> 10
                        '百' -> 100
                        else -> 1000
                    }
                    if (current == 0) current = 1
                    result += current * unit
                    current = 0
                }
                else -> return null
            }
        }
        result += current
        return result.takeIf { it > 0 }
    }

    /** 罗马数字解析：后值大于前值按减位（IV = 4）；含越表字符返回 `null`。 */
    private fun parseRoman(text: String): Int? {
        if (text.isEmpty() || text.any { it !in ROMAN_DIGITS.keys }) return null
        var total = 0
        var prev = 0
        for (ch in text.reversed()) {
            val value = ROMAN_DIGITS.getValue(ch)
            if (value < prev) total -= value else total += value
            prev = value
        }
        return total.takeIf { it > 0 }
    }

    /** 全表多数编号体系：编号条目按 scheme 计数取多数；无编号条目不参与计数。 */
    private fun majorityScheme(titles: List<ParsedTitle>): NumberingScheme {
        val counted = titles.filter { it.scheme != NumberingScheme.NONE }
        if (counted.isEmpty()) return NumberingScheme.NONE
        return counted.groupBy { it.scheme }.maxByOrNull { (_, list) -> list.size }!!.key
    }

    /** 封一条解析失败 / 越界记录：原文保留，冲突原因入中间产物。 */
    private fun conflictRecord(offset: Int, raw: String, reason: String): InternalRecord =
        InternalRecord(
            offset = offset,
            title = ParsedTitle(
                original = raw, kind = TitleKind.PLAIN, level = NON_NUMBERED_LEVEL,
                scheme = NumberingScheme.NONE, ordinal = null,
                parentOrdinal = null, parentScheme = null,
                plainText = raw, parallel = false, genreTag = null,
            ),
            conflict = reason,
        )
}
