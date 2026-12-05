package io.legado.app.core.link

/**
 * 书内引用跳转解析纯规则内核（纯 JVM，零平台依赖，可在纯 JVM 下单测）。
 *
 * 为什么归 core：正文里出现的 `【注1】`、`〔见卷三·第七章〕`、`（详见第12回）` 等
 * 书内指涉，「括号形态 → 目标（章/回/卷/注号）→ 跳转意图」是给定正文与目录列表后的
 * 纯规则判定；不读时钟、不读全局状态、不持有视图状态，不 import `android.*`、
 * `androidx.*` 与 `io.legado.app.ui.*`（纯度闸 `data_scripts/check-core-purity.py`
 * 机械判红）。本件只解析、不出跳转动作；真正翻章 / 滚到注脚由上层接线层采纳结论后执行。
 *
 * 〔三形态口径〕
 * - 全角方括号注号：`【注1】`、`【注十二】`，目标为注号；同注号被引用多次时仍逐条解析，
 *   并把重复计数随结果带出。
 * - 六角括号卷章指涉：`〔见卷三·第七章〕`，卷号与章/回号分别抽取；卷号只留存备查，
 *   跳转意图按章/回号判定。
 * - 全角圆括号指涉：`（详见第12回）`、`（参见第七章）`，须以「详见 / 参见 / 见」引导，
 *   后接「第 N 回 / 章」。
 *
 * 〔边界封闭〕
 * - 正文为空 / 纯空白 → [RefVerdict.EmptyBody]；括号开而不闭 → [RefVerdict.UnclosedBracket]；
 *   引用条数超 [MAX_REFERENCES] → [RefVerdict.Overloaded]；数字解析失败、罕见写法
 *   （廿 / 卅 / 卌 / 皕）、目录中查无此章 → [JumpIntent.Unresolved] 并带原因码。
 * - 禁 `null` 兜底、禁静默降级、禁空白态；形态都不匹配的括号内容不吞，原样以
 *   [RefVerdict.Ok.leftovers] 保留位置与原文。
 * - 纯函数、确定性：不就地改动入参，同一输入两次调用结果逐字一致。
 */
object InlineRefResolver {

    /** 单篇正文引用条数上限：超出即落 [RefVerdict.Overloaded]，防恶意长文撑爆上层列表。 */
    const val MAX_REFERENCES: Int = 2000

    /**
     * 引用形态三分类 + 未识别兜底；未识别括号内容原样保留位置，不吞、不猜归属。
     */
    enum class RefForm {
        /** 全角方括号注号：`【注1】`。 */
        NOTE_MARK,

        /** 六角括号卷章指涉：`〔见卷三·第七章〕`。 */
        VOLUME_POINTER,

        /** 全角圆括号章回指涉：`（详见第12回）`。 */
        PARENTHESIS_POINTER,

        /** 形态都不匹配的括号片段：进 leftovers，交上层原样回显。 */
        UNRECOGNIZED,
    }

    /**
     * 无法定位原因码：集中定义，上层按码做差异化提示，不靠中文字符串猜分支。
     */
    enum class UnresolvedReason {
        /** 注号数字解析失败（非罕见写法）。 */
        NOTE_NUMBER_UNPARSEABLE,

        /** 章/回号数字解析失败（非罕见写法）。 */
        CHAPTER_NUMBER_UNPARSEABLE,

        /** 目标章号已解析，但目录列表中不存在。 */
        CHAPTER_NOT_IN_LIST,

        /** 罕见数字写法（廿 / 卅 / 卌 / 皕），内核不强行猜值。 */
        RARE_NUMERAL_UNPARSEABLE,
    }

    /**
     * 目录已知章节条目（不可变纯数据）。
     *
     * @param index 上层目录序（0 起始）；跨章跳落点按此序号回传
     * @param number 正文印出的回 / 章号（1 起整数）；与正文解析出的目标号同口径比较
     * @param title 章节标题，仅供上层回显，不参与匹配
     */
    data class KnownChapter(val index: Int, val number: Int, val title: String)

    /**
     * 单条引用解析结果（不可变纯数据；位置为 0 起始半开 `[start, end)`，与正文同口径）。
     *
     * @param form 引用形态；未识别形态不进本结构，进 [UnrecognizedSpan]
     * @param rawText 整段原文（含括号），回显与高亮按此切片
     * @param anchorText 括号内锚文本（不含括号），供上层展示「见第 N 回」一类提示
     * @param start 引用在正文中的起点下标（含）
     * @param end 引用在正文中的终点下标（不含）
     * @param noteNumber 注号（仅 [RefForm.NOTE_MARK] 有值，其余为 `null`）
     * @param targetChapterNumber 解析出的章 / 回号（1 起整数；解析失败为 `null`）
     * @param volumeNumber 解析出的卷号（仅六角括号形态有值，其余为 `null`）
     * @param intent 跳转意图三态之一
     * @param repeatCount 同注号在本篇正文中的出现次数；非注号形态恒为 1
     */
    data class InlineReference(
        val form: RefForm,
        val rawText: String,
        val anchorText: String,
        val start: Int,
        val end: Int,
        val noteNumber: Int?,
        val targetChapterNumber: Int?,
        val volumeNumber: Int?,
        val intent: JumpIntent,
        val repeatCount: Int,
    )

    /**
     * 未识别括号片段：形态都不匹配的原文整段保留位置，交上层原样回显，不吞内容。
     *
     * @param start 片段起点下标（含）
     * @param end 片段终点下标（不含）
     * @param rawText 片段整段原文（含括号）
     */
    data class UnrecognizedSpan(val start: Int, val end: Int, val rawText: String)

    /**
     * 跳转意图三态互斥；注号 / 卷章 / 圆括号三类指涉统一归到这套意图上。
     */
    sealed interface JumpIntent {

        /** 章内跳：目标章与当前章同号，落点在当前章内。 */
        object WithinChapter : JumpIntent

        /**
         * 跨章跳：目标章在目录列表中存在且与当前章不同号。
         *
         * @param targetChapterIndex 目标章目录序（0 起始）
         * @param targetChapterNumber 目标章印出的回 / 章号（1 起整数）
         */
        data class CrossChapter(val targetChapterIndex: Int, val targetChapterNumber: Int) : JumpIntent

        /**
         * 无法定位：数字解析失败 / 罕见写法 / 目录中查无此章。
         *
         * @param reason 原因码（集中定义，上层按码分流）
         * @param detail 中文备查短句，可直接展示给用户核对
         */
        data class Unresolved(val reason: UnresolvedReason, val detail: String) : JumpIntent
    }

    /**
     * 全篇封闭结论：全局边界三态 + 正常解析态；可空判断在类型层显式表达，禁 `null`。
     */
    sealed interface RefVerdict {

        /** 无正文：body 为空或纯空白，无引用可解析。 */
        data class EmptyBody(val reason: String) : RefVerdict

        /**
         * 括号未闭合：存在开括号无对应闭括号；括号内残文原样保留备查。
         *
         * @param start 首个未闭合开括号的下标
         * @param partial 从该开括号到正文末尾的残文
         * @param reason 中文备查短句
         */
        data class UnclosedBracket(val start: Int, val partial: String, val reason: String) : RefVerdict

        /**
         * 超量拒绝：括号引用条数 > [MAX_REFERENCES]，截断上报防长文撑爆上层列表。
         *
         * @param referenceCount 实测条数
         * @param reason 中文备查短句（含上限口径）
         */
        data class Overloaded(val referenceCount: Int, val reason: String) : RefVerdict

        /**
         * 正常解析：引用按出现位置升序；未识别片段另列。
         *
         * @param references 已识别引用（含无法定位者，无法定位不丢条目）
         * @param leftovers 形态不匹配的未识别括号片段（保留原文位置）
         */
        data class Ok(
            val references: List<InlineReference>,
            val leftovers: List<UnrecognizedSpan>,
        ) : RefVerdict
    }

    // 三形态正则集中定义，不在分支里散落字面量；括号字符均为全角。

    /** 全角方括号：注号形态的外层容器，括号内整段为锚文本。 */
    private val noteMarkRegex = Regex("【([^】]*)】")

    /** 六角括号：卷章指涉的外层容器。 */
    private val volumePointerRegex = Regex("〔([^〔〕]*)〕")

    /** 全角圆括号：章回指涉的外层容器。 */
    private val parenthesisRegex = Regex("（([^（）]*)）")

    /** 卷号抽取：「卷」+ 数字；卷号只留存备查，不直接定跳转。 */
    private val volumeNumberRegex = Regex("卷\\s*([零〇一二三四五六七八九十百千万0-9]+)")

    /** 章 / 回号抽取：可选「第」+ 数字 + 章 / 回（兼容「第七章」与「第12回」两写法）。 */
    private val chapterNumberRegex = Regex("(?:第)?\\s*([零〇一二三四五六七八九十百千万0-9]+)\\s*[章回]")

    /** 圆括号内引导词：详见 / 参见 / 见；不以此开头的圆括号不按指涉解析。 */
    private val parenthesisLeadRegex = Regex("^(?:详见|参见|见)")

    /** 中文数字字符表：〇与零同义；阿拉伯数字走纯数字短路。 */
    private val CN_DIGITS: Map<Char, Int> = mapOf(
        '一' to 1, '二' to 2, '三' to 3, '四' to 4, '五' to 5,
        '六' to 6, '七' to 7, '八' to 8, '九' to 9,
        '零' to 0, '〇' to 0,
    )

    /** 罕见数字写法：廿（二十）/ 卅（三十）/ 卌（四十）/ 皕（二百）；内核不强行猜值，落无法定位。 */
    private val RARE_NUMERALS: Set<Char> = setOf('廿', '卅', '卌', '皕')

    /** 空锚文本备查占位，避免意图明细里出现裸 `null` 字样。 */
    private const val EMPTY_ANCHOR = "空"

    /**
     * 解析入口：按「正文空闸 → 括号未闭合闸 → 超量闸 → 三形态抽取 → 数字归一 →
     * 意图判定」顺序出封闭结论。
     *
     * 本函数纯：不抛运行时异常、不就地改动入参列表；同一输入两次调用结果一致。
     *
     * @param body 章节正文（不含标题）；空 / 纯空白落 [RefVerdict.EmptyBody]
     * @param currentChapterNumber 当前章印出的回 / 章号（1 起整数）；章内跳按此号比较
     * @param knownChapters 目录已知章节列表；空表时章号一律判目录中不存在
     */
    fun resolve(
        body: String,
        currentChapterNumber: Int,
        knownChapters: List<KnownChapter>,
    ): RefVerdict {
        if (body.isBlank()) {
            return RefVerdict.EmptyBody("正文为空，无书内引用可解析")
        }
        unclosedBracket(body)?.let { return it }

        val spans = collectSpans(body)
        if (spans.size > MAX_REFERENCES) {
            return RefVerdict.Overloaded(
                referenceCount = spans.size,
                reason = "引用 ${spans.size} 条超上限 $MAX_REFERENCES，截断拒绝",
            )
        }

        val noteRepeatCounts = countNoteRepeats(spans)
        val references = mutableListOf<InlineReference>()
        val leftovers = mutableListOf<UnrecognizedSpan>()
        spans.forEach { span ->
            val reference = buildReference(span, currentChapterNumber, knownChapters, noteRepeatCounts)
            if (reference != null) {
                references.add(reference)
            } else {
                leftovers.add(UnrecognizedSpan(span.start, span.end, span.raw))
            }
        }
        return RefVerdict.Ok(
            references = references.sortedBy { it.start },
            leftovers = leftovers.sortedBy { it.start },
        )
    }

    /** 括号未闭合闸：三类全角括号任一类开括号深度未归零，即落未闭合态并保留残文。 */
    private fun unclosedBracket(body: String): RefVerdict.UnclosedBracket? {
        val pairs = linkedMapOf('【' to '】', '〔' to '〕', '（' to '）')
        for ((open, close) in pairs) {
            var depth = 0
            var firstOpen = -1
            body.forEachIndexed { index, ch ->
                when (ch) {
                    open -> {
                        depth++
                        if (firstOpen < 0) firstOpen = index
                    }
                    close -> if (depth > 0) depth--
                }
            }
            if (depth > 0 && firstOpen >= 0) {
                return RefVerdict.UnclosedBracket(
                    start = firstOpen,
                    partial = body.substring(firstOpen),
                    reason = "存在未闭合的 $open$close 括号，残文保留备查",
                )
            }
        }
        return null
    }

    /** 三形态正则全量扫描：先按外层括号归位，内层形态是否成立留待二次分类。 */
    private fun collectSpans(body: String): List<RawSpan> {
        val out = mutableListOf<RawSpan>()
        noteMarkRegex.findAll(body).forEach {
            out += RawSpan(it.range.first, it.range.last + 1, it.value, it.groupValues[1], RefForm.NOTE_MARK)
        }
        volumePointerRegex.findAll(body).forEach {
            out += RawSpan(it.range.first, it.range.last + 1, it.value, it.groupValues[1], RefForm.VOLUME_POINTER)
        }
        parenthesisRegex.findAll(body).forEach {
            out += RawSpan(it.range.first, it.range.last + 1, it.value, it.groupValues[1], RefForm.PARENTHESIS_POINTER)
        }
        return out.sortedBy { it.start }
    }

    /** 注号重复计数：同注号在本篇出现几次即记几次；二次构造引用时按号查表带出。 */
    private fun countNoteRepeats(spans: List<RawSpan>): Map<Int, Int> {
        val counts = mutableMapOf<Int, Int>()
        spans.filter { it.form == RefForm.NOTE_MARK }.forEach { span ->
            noteNumber(span.inner)?.let { number ->
                counts[number] = (counts[number] ?: 0) + 1
            }
        }
        return counts
    }

    /**
     * 单条 span 二次分类与构造；形态不成立返回 `null`，调用方转入 leftovers 保留原文。
     */
    private fun buildReference(
        span: RawSpan,
        currentChapterNumber: Int,
        knownChapters: List<KnownChapter>,
        noteRepeatCounts: Map<Int, Int>,
    ): InlineReference? = when (span.form) {
        RefForm.NOTE_MARK -> buildNoteReference(span, noteRepeatCounts)
        RefForm.VOLUME_POINTER -> buildVolumeReference(span, currentChapterNumber, knownChapters)
        RefForm.PARENTHESIS_POINTER -> buildParenthesisReference(span, currentChapterNumber, knownChapters)
        RefForm.UNRECOGNIZED -> null
    }

    /** 注号引用：剥「注」前缀后归一数字；前缀为「注」或纯数字写法才归注号，其余交 leftovers。 */
    private fun buildNoteReference(
        span: RawSpan,
        noteRepeatCounts: Map<Int, Int>,
    ): InlineReference? {
        val stripped = span.inner.removePrefix("注").trim()
        val number = parseNumeral(stripped)
        val looksLikeNote = span.inner.trim().startsWith("注") || number != null
        if (!looksLikeNote) return null

        if (number == null) {
            val reason = noteFailureReason(stripped)
            return InlineReference(
                form = RefForm.NOTE_MARK,
                rawText = span.raw,
                anchorText = span.inner,
                start = span.start,
                end = span.end,
                noteNumber = null,
                targetChapterNumber = null,
                volumeNumber = null,
                intent = JumpIntent.Unresolved(reason, "注号「${span.inner}」数字解析失败，无法定位注脚"),
                repeatCount = 1,
            )
        }
        return InlineReference(
            form = RefForm.NOTE_MARK,
            rawText = span.raw,
            anchorText = span.inner,
            start = span.start,
            end = span.end,
            noteNumber = number,
            targetChapterNumber = null,
            volumeNumber = null,
            intent = JumpIntent.WithinChapter,
            repeatCount = noteRepeatCounts[number] ?: 1,
        )
    }

    /** 六角括号卷章指涉：卷号留存备查，跳转意图按章 / 回号判定。 */
    private fun buildVolumeReference(
        span: RawSpan,
        currentChapterNumber: Int,
        knownChapters: List<KnownChapter>,
    ): InlineReference {
        val volumeNumber = volumeNumberRegex.find(span.inner)?.groupValues?.get(1)
            ?.let { parseNumeral(it) }
        val chapterText = chapterNumberRegex.find(span.inner)?.groupValues?.get(1)
        val targetNumber = chapterText?.let { parseNumeral(it) }
        val intent = chapterIntent(targetNumber, chapterText, span.inner, currentChapterNumber, knownChapters)
        return InlineReference(
            form = RefForm.VOLUME_POINTER,
            rawText = span.raw,
            anchorText = span.inner,
            start = span.start,
            end = span.end,
            noteNumber = null,
            targetChapterNumber = targetNumber,
            volumeNumber = volumeNumber,
            intent = intent,
            repeatCount = 1,
        )
    }

    /** 圆括号指涉：须「详见 / 参见 / 见」引导；否则形态不成立，交 leftovers。 */
    private fun buildParenthesisReference(
        span: RawSpan,
        currentChapterNumber: Int,
        knownChapters: List<KnownChapter>,
    ): InlineReference? {
        if (!parenthesisLeadRegex.containsMatchIn(span.inner.trim())) return null
        val chapterText = chapterNumberRegex.find(span.inner)?.groupValues?.get(1)
        val targetNumber = chapterText?.let { parseNumeral(it) }
        val intent = chapterIntent(targetNumber, chapterText, span.inner, currentChapterNumber, knownChapters)
        return InlineReference(
            form = RefForm.PARENTHESIS_POINTER,
            rawText = span.raw,
            anchorText = span.inner,
            start = span.start,
            end = span.end,
            noteNumber = null,
            targetChapterNumber = targetNumber,
            volumeNumber = null,
            intent = intent,
            repeatCount = 1,
        )
    }

    /**
     * 章号 → 意图判定：解析失败 / 罕见写法落无法定位；目录查无落无法定位；
     * 同号章内跳，异号且存在落跨章跳。
     */
    private fun chapterIntent(
        targetNumber: Int?,
        chapterText: String?,
        rawAnchor: String,
        currentChapterNumber: Int,
        knownChapters: List<KnownChapter>,
    ): JumpIntent {
        if (targetNumber == null) {
            val reason = chapterFailureReason(rawAnchor)
            val label = chapterText ?: EMPTY_ANCHOR
            return JumpIntent.Unresolved(reason, "章 / 回号「$label」解析失败，无法定位目标章")
        }
        val chapter = knownChapters.firstOrNull { it.number == targetNumber }
            ?: return JumpIntent.Unresolved(
                UnresolvedReason.CHAPTER_NOT_IN_LIST,
                "第 $targetNumber 回 / 章不在目录列表中，无法定位目标章",
            )
        return if (chapter.number == currentChapterNumber) {
            JumpIntent.WithinChapter
        } else {
            JumpIntent.CrossChapter(chapter.index, chapter.number)
        }
    }

    /** 注号解析：剥前缀后归一；空串 / 不可识别字符返回 `null`。 */
    private fun noteNumber(inner: String): Int? =
        parseNumeral(inner.removePrefix("注").trim())

    /** 注号失败原因：含罕见写法归罕见码，其余归注号解析失败码。 */
    private fun noteFailureReason(text: String): UnresolvedReason =
        if (text.any { it in RARE_NUMERALS }) {
            UnresolvedReason.RARE_NUMERAL_UNPARSEABLE
        } else {
            UnresolvedReason.NOTE_NUMBER_UNPARSEABLE
        }

    /** 章号失败原因：含罕见写法归罕见码，其余归章号解析失败码。 */
    private fun chapterFailureReason(text: String): UnresolvedReason =
        if (text.any { it in RARE_NUMERALS }) {
            UnresolvedReason.RARE_NUMERAL_UNPARSEABLE
        } else {
            UnresolvedReason.CHAPTER_NUMBER_UNPARSEABLE
        }

    /**
     * 数字归一：阿拉伯数字短路为整数；中文数字按「个十百千万」位权累加；
     * 罕见写法与不可识别字符返回 `null`（不崩、不猜值）。
     */
    private fun parseNumeral(text: String): Int? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.all { it in '0'..'9' }) return trimmed.toIntOrNull()
        if (trimmed.any { it in RARE_NUMERALS }) return null

        var total = 0
        var section = 0
        var current = 0
        for (ch in trimmed) {
            when {
                CN_DIGITS[ch] != null -> current = CN_DIGITS.getValue(ch)
                ch == '十' -> {
                    section += (if (current == 0) 1 else current) * 10
                    current = 0
                }
                ch == '百' -> {
                    section += (if (current == 0) 1 else current) * 100
                    current = 0
                }
                ch == '千' -> {
                    section += (if (current == 0) 1 else current) * 1000
                    current = 0
                }
                ch == '万' -> {
                    total += (section + current) * 10000
                    section = 0
                    current = 0
                }
                else -> return null
            }
        }
        return total + section + current
    }

    /** 外层扫描中间结果：正则命中区间 + 整段原文 + 括号内文本 + 初判形态。 */
    private data class RawSpan(
        val start: Int,
        val end: Int,
        val raw: String,
        val inner: String,
        val form: RefForm,
    )
}
