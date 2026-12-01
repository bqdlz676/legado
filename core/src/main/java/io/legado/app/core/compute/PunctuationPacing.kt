package io.legado.app.core.compute

/**
 * 标点密度与阅读节奏分析内核（纯 JVM、确定性规则；零模型、零平台依赖、零外部语料文件）。
 *
 * 为什么归 core：给定一段正文后，句均字数、逗号间隔均值 / 方差、长句占比、连续短句簇、
 * 感叹 / 疑问 / 对话占比、节奏档位与排版建议，都是字符级统计规则判定；本件只出「节奏指标 +
 * 标签 + 建议 + 超长句定位」的决策数据，供分页 / 行距 / 高亮接线层消费，不出坐标、不出视觉样式。
 *
 * 〔分工划界〕
 * - 与 W62 [ProsodySentenceSplitter]（断句韵律）：W62 出「断在哪一字、断在哪一层、哪两句成对、
 *   哪两个句末字同韵」的断句决策；本件**不产出断句点**、不做句读层级标注、不做对仗 / 韵脚聚簇。
 *   内部为统计口径按句末标点做的测量切分，只服务于本件的句长 / 标点计数，不回写 W62 的断点表。
 * - 与 W115 `QuotationNormalizer`（引文标点规范）：W115 负责把引号 / 省略号 / 破折号异体归一到
 *   规范范式、折叠冗余标点；本件**不改写任何标点、不改写任何实义字**，只按既有引号配对统计
 *   对话占比。若上游传入的是未归一文本，本件按原样计数，不替 W115 补 / 删引号。
 * - 一句话：本件只分析节奏，不改文本、不断句。引号未闭合时按开体起到段末计对话汉字，
 *   属测量口径，本件不替 W115 补 / 删引号。
 *
 * 〔边界口径〕空段落列表 / 纯空白 / 无汉字、超长阈 ≤0、短句阈越界（≤0 或不短于超长阈）、
 * 段数超上限等非法或退化输入落封闭 sealed 分支；禁 `null` 兜底、禁静默降级、禁空白态。
 * 纯 JVM：不 import `android.*`、不引用 `io.legado.app.ui.*`，不联网，不读外部数据文件，
 * 无可变外部状态；同输入两次调用结果一致。
 */
object PunctuationPacing {

    // ---- 阈值与档位常量（口径集中此处，改手感只动这里，分支内不散落魔法数） ----

    /** 默认超长句字数阈：句内汉字数严格大于它判为长句。依据：现代白话单句 30–40 字为舒适上限。 */
    const val DEFAULT_LONG_SENTENCE_CHARS: Int = 40

    /** 默认短句字数阈：句内汉字数小于它计入短句；须严格小于 [DEFAULT_LONG_SENTENCE_CHARS]。 */
    const val DEFAULT_SHORT_SENTENCE_CHARS: Int = 10

    /** 默认段落数上限：单次分析最多纳入的段落数；超出走上限退化分支，前缀照算、余段登记剔除。 */
    const val DEFAULT_MAX_PARAGRAPHS: Int = 200

    /** 节奏判档：句均汉字数达到或超过此值，且长句占比不低于 [SLOW_LONG_RATIO]，判舒缓。 */
    private const val SLOW_AVG_CHARS: Double = 30.0

    /** 节奏判档：句均汉字数不超过此值，判急促的主条件之一。 */
    private const val HURRIED_AVG_CHARS: Double = 14.0

    /** 节奏判档：连续短句簇达到此数，且感叹占比不低于 [HURRIED_EXCLAMATION_RATIO]，判急促。 */
    private const val HURRIED_SHORT_CLUSTERS: Int = 2

    /** 节奏判档：急促副条件——感叹句占比下限。 */
    private const val HURRIED_EXCLAMATION_RATIO: Double = 0.25

    /** 舒缓副条件：长句占比下限。 */
    private const val SLOW_LONG_RATIO: Double = 0.4

    /** 出节奏标签所需最少句数：少于此数方差 / 占比不稳，走退化分支不硬判档位。 */
    private const val MIN_SENTENCES_FOR_LABEL: Int = 2

    /** 长句锚点摘录字数：定位片段只取句首若干汉字，供上层高亮回源，不回传整句。 */
    private const val SNIPPET_CHARS: Int = 12

    /** 句末停顿标点：测量切分边界；省略号按句末收束处理（与 W62 句级标点口径对齐但不共用断点表）。 */
    private val SENTENCE_END_CHARS: Set<Char> = setOf('。', '！', '？', '…')

    /** 逗号集合：逗号间隔统计只认顿号级句中逗号，分号 / 冒号不计入逗号间隔。 */
    private val COMMA_CHARS: Set<Char> = setOf('，')

    /** 感叹句末标点。 */
    private val EXCLAMATION_CHARS: Set<Char> = setOf('！')

    /** 疑问句末标点。 */
    private val QUESTION_CHARS: Set<Char> = setOf('？')

    /** 引号开体集合；闭体见 [CLOSE_QUOTE_CHARS]。 */
    private val OPEN_QUOTE_CHARS: Set<Char> = setOf('「', '『', '“', '‘')

    /** 引号闭体集合。 */
    private val CLOSE_QUOTE_CHARS: Set<Char> = setOf('」', '』', '”', '’')

    /**
     * 分析入口：校验输入 → 按段落测量切句 → 汇总标点密度与句型节奏 → 出四态封闭结果。
     * 校验顺序：空列表 → 纯空白 → 超长阈 → 短句阈 → 段数上限配置 → 逐段统计 → 句数充足性 →
     * 长句清单分流（有长句走 [PacingOutcome.Flagged]，无长句走 [PacingOutcome.Analyzed]）。
     * 本函数纯：不抛运行时异常、不就地改动入参；同输入两次调用结果一致。
     *
     * @param paragraphs 待分析正文段落列表；空列表 / 全纯空白走 [PacingOutcome.InsufficientData]。
     * @param longSentenceChars 超长句字数阈（汉字数）；须 > 0，否则走 InsufficientData。
     * @param shortSentenceChars 短句字数阈；须 > 0 且严格小于 [longSentenceChars]，否则 InsufficientData。
     * @param maxParagraphs 段数上限；须 ≥ 1；实际段落超出时走 [PacingOutcome.Degraded]，前缀照算。
     */
    fun analyze(
        paragraphs: List<String>,
        longSentenceChars: Int = DEFAULT_LONG_SENTENCE_CHARS,
        shortSentenceChars: Int = DEFAULT_SHORT_SENTENCE_CHARS,
        maxParagraphs: Int = DEFAULT_MAX_PARAGRAPHS,
    ): PacingOutcome {
        // 边界分支一：段落列表为空，连字符都没有，信号整体缺失，不补默认指标。
        if (paragraphs.isEmpty()) {
            return PacingOutcome.InsufficientData(
                "正文为空：段落列表为空，须上层回传段落正文",
            )
        }
        // 边界分支二：全部段落为纯空白，与空列表同属无内容。
        if (paragraphs.all { it.isBlank() }) {
            return PacingOutcome.InsufficientData(
                "正文为纯空白：无可统计汉字，须上层回传含正文的段落",
            )
        }
        // 边界分支三：超长阈 ≤0，长句 / 短句无从区分，不猜默认阈值兜底。
        if (longSentenceChars <= 0) {
            return PacingOutcome.InsufficientData(
                "超长阈 $longSentenceChars 非法：须为正整数（≤ 0 无法区分长句）",
            )
        }
        // 边界分支四：短句阈越界——≤0 无短句口径；不短于超长阈则长短两句集合重叠，判据失效。
        if (shortSentenceChars <= 0 || shortSentenceChars >= longSentenceChars) {
            return PacingOutcome.InsufficientData(
                "短句阈 $shortSentenceChars 越界：须为正整数且严格小于超长阈 $longSentenceChars",
            )
        }
        // 边界分支五：段数上限配置非法（<1），上限闸门本身不可用，整批拒绝。
        if (maxParagraphs < 1) {
            return PacingOutcome.InsufficientData(
                "段数上限 $maxParagraphs 非法：须 ≥ 1",
            )
        }

        val overCap = paragraphs.size > maxParagraphs
        // 段数超上限：只纳入前缀 [maxParagraphs] 段统计，余段在 reason 登记剔除，不静默吞掉。
        val scope = if (overCap) paragraphs.take(maxParagraphs) else paragraphs

        val units = mutableListOf<SentenceUnit>()
        val commaIntervals = mutableListOf<Int>()
        var dialogueHanzi = 0
        var totalHanzi = 0

        scope.forEachIndexed { paragraphIndex, paragraph ->
            val sentences = splitSentences(paragraph)
            var sentenceIndex = 0
            var lastCommaHanzi = 0
            var insideQuote = false

            paragraph.forEach { ch ->
                if (ch in OPEN_QUOTE_CHARS) {
                    insideQuote = true
                } else if (ch in CLOSE_QUOTE_CHARS) {
                    insideQuote = false
                } else if (isCjkHanzi(ch)) {
                    totalHanzi += 1
                    lastCommaHanzi += 1
                    if (insideQuote) dialogueHanzi += 1
                }
                if (ch in COMMA_CHARS) {
                    commaIntervals += lastCommaHanzi
                    lastCommaHanzi = 0
                }
            }

            sentences.forEach { sentenceText ->
                val hanzi = countHanzi(sentenceText)
                val endsWith = sentenceEndChar(sentenceText)
                units += SentenceUnit(
                    paragraphIndex = paragraphIndex,
                    sentenceIndex = sentenceIndex,
                    text = sentenceText,
                    hanzi = hanzi,
                    endsWith = endsWith,
                )
                sentenceIndex += 1
            }
        }

        // 边界分支六：全文无汉字（纯标点 / 空白混杂），指标无分母可算。
        if (totalHanzi == 0 || units.isEmpty()) {
            return PacingOutcome.InsufficientData(
                "字符全为标点 / 空白：没有可统计的汉字，须上层回传含正文的段落",
            )
        }

        val metrics = buildMetrics(
            units = units,
            totalHanzi = totalHanzi,
            dialogueHanzi = dialogueHanzi,
            commaIntervals = commaIntervals,
            longSentenceChars = longSentenceChars,
            shortSentenceChars = shortSentenceChars,
            paragraphCount = scope.size,
        )

        val longAnchors = units
            .filter { it.hanzi > longSentenceChars }
            .map { unit ->
                SentenceAnchor(
                    paragraphIndex = unit.paragraphIndex,
                    sentenceIndex = unit.sentenceIndex,
                    charCount = unit.hanzi,
                    snippet = snippetOf(unit.text),
                )
            }

        // 段数超上限：前缀指标可出，但整体节奏标签不代表全章，走退化分支登记剔除口径。
        if (overCap) {
            return PacingOutcome.Degraded(
                metrics = metrics,
                reason = "段落 ${paragraphs.size} 段超上限 $maxParagraphs：仅前 $maxParagraphs 段计入指标，" +
                    "其余 ${paragraphs.size - maxParagraphs} 段未参与统计",
            )
        }

        // 句数不足：方差与占比不稳，不硬判节奏档位；指标照出，标签留待上层补同篇章。
        if (units.size < MIN_SENTENCES_FOR_LABEL) {
            return PacingOutcome.Degraded(
                metrics = metrics,
                reason = "有效句仅 ${units.size} 句（少于 $MIN_SENTENCES_FOR_LABEL）：节奏标签与方差口径不稳，" +
                    "待上层补同篇章段落再判档",
            )
        }

        val label = labelOf(metrics)
        val advice = adviceOf(metrics, label, longAnchors.isNotEmpty())

        return if (longAnchors.isNotEmpty()) {
            PacingOutcome.Flagged(
                metrics = metrics,
                label = label,
                longSentences = longAnchors,
                reason = "检出 ${longAnchors.size} 个超长句（> $longSentenceChars 汉字）：建议分页时避开长句跨页，" +
                    "锚点见 longSentences",
                advice = advice,
            )
        } else {
            PacingOutcome.Analyzed(
                metrics = metrics,
                label = label,
                advice = advice,
            )
        }
    }

    // ---- 内部实现 ----

    /** CJK 统一表意文字判定：只认汉字，标点 / 空白 / 拉丁字母不计入句长与对话字数。 */
    private fun isCjkHanzi(ch: Char): Boolean = ch.code in 0x4E00..0x9FFF

    /** 区间内汉字个数；句长只计汉字，标点 / 括号不计入长度比较。 */
    private fun countHanzi(text: String): Int = text.count(::isCjkHanzi)

    /** 段落按句末标点测量切分：标点本体归入前一句尾部；尾句收到段末。空段返回空表。 */
    private fun splitSentences(paragraph: String): List<String> {
        if (paragraph.isBlank()) return emptyList()
        val out = mutableListOf<String>()
        var start = 0
        paragraph.forEachIndexed { index, ch ->
            if (ch in SENTENCE_END_CHARS) {
                out += paragraph.substring(start, index + 1)
                start = index + 1
            }
        }
        if (start < paragraph.length) out += paragraph.substring(start)
        return out.map { it.trim() }.filter { it.isNotEmpty() }
    }

    /** 句末标点取值：无句末标点（段末残句）返回 null，不猜语气。 */
    private fun sentenceEndChar(sentence: String): Char? {
        for (index in sentence.indices.reversed()) {
            val ch = sentence[index]
            if (ch in SENTENCE_END_CHARS) return ch
            if (isCjkHanzi(ch)) break
        }
        return null
    }

    /** 摘录句首片段：只取前 [SNIPPET_CHARS] 个字符，供上层高亮回源定位。 */
    private fun snippetOf(text: String): String {
        val visible = text.trim()
        return if (visible.length > SNIPPET_CHARS) visible.substring(0, SNIPPET_CHARS) else visible
    }

    /** 汇总指标：句均字数、逗号间隔均值 / 方差、长句占比、短句簇、感叹 / 疑问 / 对话占比。 */
    private fun buildMetrics(
        units: List<SentenceUnit>,
        totalHanzi: Int,
        dialogueHanzi: Int,
        commaIntervals: List<Int>,
        longSentenceChars: Int,
        shortSentenceChars: Int,
        paragraphCount: Int,
    ): PacingMetrics {
        val sentenceCount = units.size
        val avgCharsPerSentence = totalHanzi.toDouble() / sentenceCount
        val longCount = units.count { it.hanzi > longSentenceChars }
        val exclamationCount = units.count {
            it.endsWith != null && it.endsWith in EXCLAMATION_CHARS
        }
        val questionCount = units.count {
            it.endsWith != null && it.endsWith in QUESTION_CHARS
        }
        val shortClusterCount = countShortClusters(units, shortSentenceChars)

        val commaMean = if (commaIntervals.isEmpty()) 0.0 else {
            commaIntervals.average()
        }
        val commaVariance = populationVariance(commaIntervals, commaMean)

        return PacingMetrics(
            paragraphCount = paragraphCount,
            sentenceCount = sentenceCount,
            hanziCount = totalHanzi,
            avgCharsPerSentence = avgCharsPerSentence,
            commaIntervalMean = commaMean,
            commaIntervalVariance = commaVariance,
            longSentenceCount = longCount,
            longSentenceRatio = longCount.toDouble() / sentenceCount,
            shortClusterCount = shortClusterCount,
            exclamationRatio = exclamationCount.toDouble() / sentenceCount,
            questionRatio = questionCount.toDouble() / sentenceCount,
            dialogueRatio = if (totalHanzi == 0) 0.0 else dialogueHanzi.toDouble() / totalHanzi,
        )
    }

    /** 短句簇计数：按段落顺序扫描，连续 ≤ 短句阈的句构成一个簇；簇长 ≥2 才计一簇。 */
    private fun countShortClusters(units: List<SentenceUnit>, shortSentenceChars: Int): Int {
        var clusters = 0
        var run = 0
        var lastParagraph = -1
        for (unit in units) {
            // 跨段落打断连续串：上一段的短句延续不到下一段。
            if (unit.paragraphIndex != lastParagraph) {
                if (run >= 2) clusters += 1
                run = 0
                lastParagraph = unit.paragraphIndex
            }
            if (unit.hanzi < shortSentenceChars) {
                run += 1
            } else {
                if (run >= 2) clusters += 1
                run = 0
            }
        }
        if (run >= 2) clusters += 1
        return clusters
    }

    /** 总体方差：区间为空 / 仅一个时方差记 0.0（无离散度可算，不外推）。 */
    private fun populationVariance(intervals: List<Int>, mean: Double): Double {
        if (intervals.size <= 1) return 0.0
        val sum = intervals.sumOf { (it - mean) * (it - mean) }
        return sum / intervals.size
    }

    /**
     * 节奏判档：急促（短句连发 / 感叹密集）→ 舒缓（长句为主 / 长句占比高）→ 适中。
     * 判档只读本件指标，不读皮肤 / 字号；档位边界常量集中在本对象顶部。
     */
    private fun labelOf(metrics: PacingMetrics): RhythmLabel {
        val hurriedByLength = metrics.avgCharsPerSentence <= HURRIED_AVG_CHARS
        val hurriedByCluster = metrics.shortClusterCount >= HURRIED_SHORT_CLUSTERS &&
            metrics.exclamationRatio >= HURRIED_EXCLAMATION_RATIO
        if (hurriedByLength || hurriedByCluster) return RhythmLabel.HURRIED

        val slowByLength = metrics.avgCharsPerSentence >= SLOW_AVG_CHARS
        val slowByRatio = metrics.longSentenceRatio >= SLOW_LONG_RATIO
        if (slowByLength && slowByRatio) return RhythmLabel.SLOW

        return RhythmLabel.NEUTRAL
    }

    /**
     * 排版建议：长句清单非空 → 分页宜避开长句跨页；急促密排 → 行距宜加宽缓解压迫。
     * 本件只出布尔建议与一句说明，实际分页策略 / 行距取值归接线层，本件不出坐标与样式值。
     */
    private fun adviceOf(
        metrics: PacingMetrics,
        label: RhythmLabel,
        hasLongSentence: Boolean,
    ): PacingAdvice {
        val avoidBreakAcrossLongSentence = hasLongSentence
        val widenLineSpacing = label == RhythmLabel.HURRIED
        val note = when {
            avoidBreakAcrossLongSentence && widenLineSpacing ->
                "长句宜避开跨页切断；短句连发节奏偏促，行距宜适度加宽"
            avoidBreakAcrossLongSentence ->
                "存在超长句，分页落点宜避开长句中段跨页"
            widenLineSpacing ->
                "短句连发、节奏偏促，行距宜适度加宽以缓解密排压迫"
            else ->
                "句长与停顿分布适中，按默认排版参数处理即可"
        }
        return PacingAdvice(
            avoidLongSentencePageBreak = avoidBreakAcrossLongSentence,
            widenLineSpacing = widenLineSpacing,
            note = note,
        )
    }

    /** 测量用单句单元（不可变；段序 / 句序 0 起，锚点口径与入参段落顺序一致）。 */
    private data class SentenceUnit(
        val paragraphIndex: Int,
        val sentenceIndex: Int,
        val text: String,
        val hanzi: Int,
        val endsWith: Char?,
    )
}

/**
 * 节奏档位：舒缓 / 适中 / 急促。
 * [SLOW] 长句为主、停顿疏落；[NEUTRAL] 句长与停顿分布居中；[HURRIED] 短句连发、感叹 / 疑问密集。
 */
enum class RhythmLabel { SLOW, NEUTRAL, HURRIED }

/**
 * 节奏指标快照（不可变；所有占比以句数 / 汉字数为分母，分母为 0 时占比记 0.0，不外推）。
 *
 * @param paragraphCount 实际纳入统计的段落数（超上限时为前缀段数）。
 * @param sentenceCount 纳入统计的句子数。
 * @param hanziCount 纳入统计的汉字总数（标点 / 空白 / 拉丁字母不计）。
 * @param avgCharsPerSentence 句均字数（汉字数 / 句数）。
 * @param commaIntervalMean 相邻逗号之间汉字数的均值；无逗号记 0.0。
 * @param commaIntervalVariance 逗号间隔总体方差；区间 ≤1 个记 0.0。
 * @param longSentenceCount 超长句个数（汉字数严格大于超长阈）。
 * @param longSentenceRatio 超长句占句数比例。
 * @param shortClusterCount 连续短句簇个数（短句 = 汉字数小于短句阈；簇长 ≥2，跨段不延续）。
 * @param exclamationRatio 感叹句占句数比例。
 * @param questionRatio 疑问句占句数比例。
 * @param dialogueRatio 引号内对话汉字占总汉字比例。
 */
data class PacingMetrics(
    val paragraphCount: Int,
    val sentenceCount: Int,
    val hanziCount: Int,
    val avgCharsPerSentence: Double,
    val commaIntervalMean: Double,
    val commaIntervalVariance: Double,
    val longSentenceCount: Int,
    val longSentenceRatio: Double,
    val shortClusterCount: Int,
    val exclamationRatio: Double,
    val questionRatio: Double,
    val dialogueRatio: Double,
)

/**
 * 超长句锚点（不可变；供上层高亮 / 分页回源定位）。
 * @param paragraphIndex 段序（0 起，对齐入参段落顺序）。
 * @param sentenceIndex 段内句序（0 起）。
 * @param charCount 句内汉字数。
 * @param snippet 句首摘录片段（至多 SNIPPET_CHARS 个字符），非整句回传。
 */
data class SentenceAnchor(
    val paragraphIndex: Int,
    val sentenceIndex: Int,
    val charCount: Int,
    val snippet: String,
)

/**
 * 排版建议（不可变；只出布尔方向与一句说明，分页落点算法、行距取值归接线层）。
 * @param avoidLongSentencePageBreak true 时分页宜避开长句中段跨页切断。
 * @param widenLineSpacing true 时节奏偏促，行距宜适度加宽。
 * @param note 中文说明短句，可直接回源展示。
 */
data class PacingAdvice(
    val avoidLongSentencePageBreak: Boolean,
    val widenLineSpacing: Boolean,
    val note: String,
)

/**
 * 节奏分析封闭结果：正常完成 / 检出超长句 / 部分退化 / 数据或参数不足 四态互斥，禁 `null`。
 *
 * 视觉样式不在本件：分页落点、行距取值、高亮档位由后置皮肤 / 接线层按结果类型取值。
 */
sealed class PacingOutcome {

    /**
     * 正常完成：指标齐备、节奏标签已定档，且无超长句。
     * @param metrics 节奏指标快照。
     * @param label 节奏档位，见 [RhythmLabel]。
     * @param advice 排版建议（分页 / 行距方向）。
     */
    data class Analyzed(
        val metrics: PacingMetrics,
        val label: RhythmLabel,
        val advice: PacingAdvice,
    ) : PacingOutcome()

    /**
     * 检出超长句：指标齐备、标签已定档，[longSentences] 列出超长句锚点供上层高亮 / 避跨页。
     * @param metrics 节奏指标快照。
     * @param label 节奏档位，见 [RhythmLabel]。
     * @param longSentences 超长句锚点序列（按段序 / 句序自然升序）。
     * @param reason 检出原因与处置方向（中文短句，可直接核对）。
     * @param advice 排版建议。
     */
    data class Flagged(
        val metrics: PacingMetrics,
        val label: RhythmLabel,
        val longSentences: List<SentenceAnchor>,
        val reason: String,
        val advice: PacingAdvice,
    ) : PacingOutcome()

    /**
     * 部分退化：指标可出但不宜硬判整体档位（段数超上限只算前缀、句数不足方差不稳等）。
     * @param metrics 前缀 / 现有句子上算出的指标快照。
     * @param reason 退化原因与待补口径（中文短句）。
     */
    data class Degraded(
        val metrics: PacingMetrics,
        val reason: String,
    ) : PacingOutcome()

    /**
     * 数据 / 参数不足：空正文、纯空白、无汉字、超长阈 ≤0、短句阈越界、段数上限配置非法；
     * 不猜默认值兜底，上层须回传有效正文或合法阈值。
     */
    data class InsufficientData(val reason: String) : PacingOutcome()
}
