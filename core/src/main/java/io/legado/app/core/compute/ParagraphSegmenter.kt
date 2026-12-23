package io.legado.app.core.compute

/**
 * 正文 → 段落清单通用切段裁决（ParagraphSegmenter，纯 JVM 内核，零平台依赖）。
 *
 * 〔定位〕排版总调度 [LayoutPipelineDirector] 五段流水里「章 → 段」这一步的通用切段件：
 * 输入整章正文串，输出有序段清单，每段带类型、章内起止偏移、缩进等级、可否跨页、原始
 * 空白语义留痕。本件只做切分与标注：**不分页、不度量字形、不判句读层级、不做对话归属**；
 * 句读断句归 [ProsodySentenceSplitter]，说话人归属归 [DialogueTurnSplitter]，缩进格数
 * 归 [IndentHierarchy]，图版摆位与跨页断开归 [PlateTextFlowArbiter]。
 *
 * 〔规格锚定〕
 * - 切片-09:12「保留 Legado 文本解析/分章/分页/翻页」：本件承接解析后章正文，保留其
 *   分章之上的段落结构信息；旧排版 UI 不复用，只保留切段能力。
 * - 落文-原文-04:187「分页阶段，逐字扫描正文」：段偏移是逐字扫描的第一道落位锚点。
 * - 落文-原文-04:212「把每段的字符偏移映射到页号 + 行号」：[ParagraphSegment.offset] /
 *   [ParagraphSegment.endOffset] 与正文逐字对齐，供上层做偏移 → 页号 + 行号回源映射。
 * - 切片-09:7 / :12 / :29 的字号、行距、列间距与字位缓存属行 / 页 / 缓存阶段口径，本件
 *   不读几何、不出坐标。
 *
 * 〔确定性口径〕
 * - 同一输入切分结果唯一：纯函数、无时钟、无随机、无 IO；不使用回溯风险正则，全部手工
 *   字符扫描。
 * - 行尾归一：`\r\n`、裸 `\r`、`\n` 一律归一为 `\n` 后再切；CRLF 与 LF 原文产出的
 *   段类型 / 顺序 / 缩进 / 文本一致。偏移口径见下「偏移回源」。
 * - 空白归一：全角空格 `\u3000` 与制表符 `\t` 各计 1 个缩进单位，两个半角空格计 1 个
 *   单位；段首空白不折叠，原样留在 [ParagraphSegment.leadingWhitespace] 留痕，是否渲染
 *   缩进归排版层。
 * - 超长无标点段：不丢字，按 [MAX_HARD_SPLIT_CHARS] 兜底硬切成连续块，逐块标
 *   [ParagraphSegment.hardWrapped]；有标点的超长段不硬切，交句读件在标点处收口。
 * - 纯空白章（空串 / 全空白）返回空清单，不抛异常、不出占位段。
 *
 * 〔偏移回源〕偏移是「行尾归一后的规范正文」上的 0 起始半开区间 `[offset, endOffset)`：
 * 规范正文 = 原文把 `\r\n` / 裸 `\r` 折叠为 `\n`；LF 原文与规范正文逐字 1:1，CRLF 原文
 * 的回源映射由接线层按行尾折叠规则线性反查。每段 [ParagraphSegment.text] 必须满足
 * `canonical.substring(offset, endOffset) == text`，可逐字核对。
 *
 * 〔分工划界〕本件不重造章切分：章级保留 / 并入 / 切分决策归 [ChapterSplitContract]；
 * 本件只在单章内部切段。图版占位段只标记类型与原文标记串，块高度量与摆位归图版件。
 */
object ParagraphSegmenter {

    // ─────────────────────────── 一、常量（口径集中此处，分支不散落魔法数） ───────────────────────────

    /**
     * 超长段硬切兜底阈值（字符）。规格未给段落硬上限；兜底取单段一次可读完的字符上界，
     * 超过且段内无句读标点时按此值切块。有标点的超长段不在本件硬切，交 [ProsodySentenceSplitter]
     * 在标点处收口，避免句中断词。
     */
    const val MAX_HARD_SPLIT_CHARS: Int = 500

    /** 标题段最大字符数：超过此长度不再按标题候选（标题都是短行）。兜底取值，规格未给。 */
    private const val HEADING_MAX_CHARS: Int = 16

    /** 标题编号骨架后缀：章 / 回 / 卷 / 篇 / 节 / 则 / 部 / 目 / 录。 */
    private val HEADING_TAIL_CHARS: Set<Char> = setOf('章', '回', '卷', '篇', '节', '则', '部', '目', '录')

    /** 句末 / 句中标点：用于判断超长段是否「无标点」。与句读件同字符族，本件只做计数。 */
    private val PUNCTUATION_CHARS: Set<Char> = setOf(
        '。', '！', '？', '；', '：', '，', '、', '…', '—',
    )

    /** 引文开引号：命中即起引语段；闭引号配对不在本件判定（对话归属归对话件）。 */
    private val QUOTE_OPEN_CHARS: Set<Char> = setOf('「', '『', '“', '"', '‘')

    /** 图版占位括号前缀：整行匹配其一即判图版占位段。覆盖直角 / 白角 / 方括号三族。 */
    private val PLATE_PREFIXES: List<String> = listOf(
        "【图版", "【插图", "【图",
        "〔图版", "〔插图", "〔图",
        "[图版", "[插图", "[图",
    )

    /** 注释 / 批注行首标记：行首命中即判注释段。含夹注标记与旧式注疏题名。 */
    private val ANNOTATION_PREFIXES: List<String> = listOf(
        "注：", "注:", "笺：", "疏：", "传：", "按：", "正义：", "集解：", "索隐：",
        "【注】", "【笺】", "//", "#",
    )

    /** 体裁提示：可缺；缺省按中性正文规则切段。 */
    enum class BookGenre {
        /** 未给体裁提示（可缺输入）：按通用白话 / 古籍中性规则保守归类。 */
        UNSPECIFIED,

        /** 古籍：史传 / 诸子 / 集注，夹注与疏解较多。 */
        CLASSICS,

        /** 诗词：词牌 / 散曲 / 古风，正文行一律按诗行处理。 */
        POETRY,

        /** 白话：章回 / 现代小说，对话引号与道白为主。 */
        VERNACULAR,

        /** 译文：翻译语体，长定语从句较多。 */
        TRANSLATION,
    }

    /** 排版方向：切段本身与方向无关，入参保留给行 / 页阶段装配；本件不据此改切分。 */
    enum class TextOrientation {
        /** 横排。 */
        HORIZONTAL,

        /** 竖排。 */
        VERTICAL,
    }

    /**
     * 段落类型：正文段 / 诗行 / 引文 / 图版占位 / 标题 / 注释 / 空行。
     * 与调度层 `ParagraphKind` 的映射由接线层完成：正文 / 引文 / 诗行 → TEXT，
     * 图版占位 → IMAGE，注释 → FOOTNOTE，空行 → BLANK。
     */
    enum class SegmentKind {
        /** 普通正文段。 */
        BODY,

        /** 诗行 / 词牌句：不跨页断开，整联保留。 */
        POEM_LINE,

        /** 引文段：整体左缩由缩进件裁决，本件只标注类型。 */
        QUOTE,

        /** 图版占位：独立占版位，不走逐字折行；摆位归图版件。 */
        PLATE_PLACEHOLDER,

        /** 章节 / 卷篇标题：与后续正文同页，不跨页断开。 */
        HEADING,

        /** 注释 / 批注 / 夹注行：随锚点保留，续排归脚注件。 */
        ANNOTATION,

        /** 纯空白行：不占行、不参与分页。 */
        BLANK,
    }

    /**
     * 单个段落清单条目（不可变纯数据；切段函数只读入参，不就地改任何字段）。
     *
     * @param offset 段首字符下标（规范正文，0 起始，半开区间）。
     * @param endOffset 段尾字符下标（不含）；`endOffset >= offset`。
     * @param kind 段落类型。
     * @param indentLevel 缩进等级（全角空格 / 制表符折算单位数；0 = 无段首缩进）。
     * @param breakableAcrossPages 是否可跨页断开；标题 / 诗行 / 图版 / 注释 / 空行不可断，正文 / 引文可断。
     * @param preserveLeadingWhitespace 段首是否存在需保留的原始空白语义。
     * @param leadingWhitespace 段首原始空白串（规范正文口径，未折叠）；无段首空白为空串。
     * @param text 段正文（区间内逐字文本，与 [offset] / [endOffset] 可回源核对）。
     * @param hardWrapped 是否超长无标点兜底硬切出的块；普通切段为 false。
     * @param marker 图版占位段的原文标记串；其余类型为 null。
     */
    data class ParagraphSegment(
        val offset: Int,
        val endOffset: Int,
        val kind: SegmentKind,
        val indentLevel: Int,
        val breakableAcrossPages: Boolean,
        val preserveLeadingWhitespace: Boolean,
        val leadingWhitespace: String,
        val text: String,
        val hardWrapped: Boolean,
        val marker: String?,
    )

    // ─────────────────────────── 二、主入口 ───────────────────────────

    /**
     * 把一整章正文切成有序段清单。
     *
     * 校验顺序：空 / 纯空白闸 → 行尾归一 → 逐行扫描（空白 / 图版 / 注释 / 标题 / 引文 /
     * 诗行 / 正文）→ 超长无标点兜底硬切 → 汇总不可变清单。本函数纯：不读时钟、不抛运行时
     * 异常、不就地改动入参串；结果可复算。
     *
     * @param chapterText 整章正文（含换行、缩进、空行、注释符、诗歌分行、对话引号、图版占位标记）。
     * @param genre 书体裁提示，可缺；缺省 [BookGenre.UNSPECIFIED]。
     * @param orientation 竖排 / 横排；切段与方向无关，入参供后续阶段装配留痕。
     * @return 有序段清单；纯空白章返回空清单。
     */
    fun segment(
        chapterText: String,
        genre: BookGenre = BookGenre.UNSPECIFIED,
        orientation: TextOrientation = TextOrientation.HORIZONTAL,
    ): List<ParagraphSegment> {
        // 空 / 纯空白闸：返回空清单，不造占位段（接线层走空态提示，不解释为已切段）。
        if (chapterText.isBlank()) return emptyList()

        val canonical = canonicalizeLineEndings(chapterText)
        if (canonical.isBlank()) return emptyList()

        val lines = collectLines(canonical)
        val out = mutableListOf<ParagraphSegment>()
        var prevKind: SegmentKind? = null
        var prevIndent: Int = 0

        for (line in lines) {
            val rawLine = canonical.substring(line.start, line.end)
            val leading = leadingWhitespace(rawLine)
            val rest = rawLine.substring(leading.length)
            val trimmed = rest.trimEnd()

            // 纯空白行：登记为 BLANK，不占行、不参与分页。
            if (trimmed.isEmpty()) {
                out += blankSegment(line.start, leading)
                prevKind = SegmentKind.BLANK
                prevIndent = 0
                continue
            }

            val indent = indentLevelOf(leading)
            val kind = classify(trimmed, genre, prevKind, prevIndent, indent)

            when {
                kind == SegmentKind.BODY && needsHardWrap(trimmed) -> {
                    out += hardWrap(line.start + leading.length, trimmed, leading, indent)
                }

                else -> {
                    out += buildSegment(
                        offset = line.start + leading.length,
                        endOffset = line.start + leading.length + trimmed.length,
                        kind = kind,
                        indent = indent,
                        leading = leading,
                        text = trimmed,
                        hardWrapped = false,
                        marker = if (kind == SegmentKind.PLATE_PLACEHOLDER) trimmed else null,
                    )
                }
            }

            prevKind = kind
            prevIndent = indent
        }

        return out.toList()
    }

    // ─────────────────────────── 三、行扫描与归一 ───────────────────────────

    /** 单行区间：起点 / 终点（规范正文下标，半开）；不持有文本本体，回查规范串即可。 */
    private data class LineSpan(val start: Int, val end: Int)

    /** 行尾归一：`\r\n` 与裸 `\r` 折叠为 `\n`；手工扫描，不用正则避免回溯风险。 */
    private fun canonicalizeLineEndings(input: String): String {
        val sb = StringBuilder(input.length)
        var i = 0
        while (i < input.length) {
            val c = input[i]
            if (c == '\r') {
                sb.append('\n')
                if (i + 1 < input.length && input[i + 1] == '\n') i += 1
            } else {
                sb.append(c)
            }
            i += 1
        }
        return sb.toString()
    }

    /** 按 `\n` 收切行区间；跟踪规范正文偏移，保证段偏移可回源。末尾换行不产生空段。 */
    private fun collectLines(text: String): List<LineSpan> {
        val spans = mutableListOf<LineSpan>()
        var start = 0
        var i = 0
        while (i < text.length) {
            if (text[i] == '\n') {
                spans += LineSpan(start, i)
                start = i + 1
            }
            i += 1
        }
        if (start < text.length) spans += LineSpan(start, text.length)
        return spans.toList()
    }

    /** 取段首空白串：半角空格 / 制表符 / 全角空格构成的前导连续空白。 */
    private fun leadingWhitespace(line: String): String {
        var i = 0
        while (i < line.length && isIndentSpace(line[i])) i += 1
        return line.substring(0, i)
    }

    private fun isIndentSpace(c: Char): Boolean = c == ' ' || c == '\t' || c == '\u3000'

    /** 缩进等级：全角空格 / 制表符各 1 单位，两个半角空格折 1 单位；向下取整。 */
    private fun indentLevelOf(leading: String): Int {
        var units = 0.0
        for (c in leading) {
            units += when (c) {
                '\u3000', '\t' -> 1.0
                else -> 0.5
            }
        }
        return units.toInt()
    }

    // ─────────────────────────── 四、类型裁决 ───────────────────────────

    /**
     * 行类型分类：优先级 图版占位 ＞ 注释 ＞ 标题 ＞ 引文 ＞ 诗行 ＞ 正文。
     * 引文续行：上段为引文且本段缩进不浅于上段，并入引文（多层引号内段落保持引文体）。
     */
    private fun classify(
        trimmed: String,
        genre: BookGenre,
        prevKind: SegmentKind?,
        prevIndent: Int,
        indent: Int,
    ): SegmentKind {
        if (isPlatePlaceholder(trimmed)) return SegmentKind.PLATE_PLACEHOLDER
        if (isAnnotation(trimmed)) return SegmentKind.ANNOTATION
        if (isHeading(trimmed)) return SegmentKind.HEADING
        if (isQuoteStart(trimmed)) return SegmentKind.QUOTE
        if (prevKind == SegmentKind.QUOTE && indent >= prevIndent) return SegmentKind.QUOTE
        if (genre == BookGenre.POETRY) return SegmentKind.POEM_LINE
        return SegmentKind.BODY
    }

    /** 图版占位：行首命中任一图版括号前缀。标记串整行留痕给图版件装配规格。 */
    private fun isPlatePlaceholder(trimmed: String): Boolean =
        PLATE_PREFIXES.any { trimmed.startsWith(it) }

    /** 注释：行首命中注疏 / 夹注标记或旧式注释符（`//`、`#`）。 */
    private fun isAnnotation(trimmed: String): Boolean =
        ANNOTATION_PREFIXES.any { trimmed.startsWith(it) }

    /**
     * 标题：`第` 起首且前 [HEADING_MAX_CHARS] 字内出现骨架后缀（章 / 回 / 卷 / 篇 …）。
     * 只认编号骨架，不用「短行无标点」兜底——四到八字的道白 / 短叙述无标点时不误升标题；
     * 无编号的独立短题归正文，标题细判归目录 / 题名次级件。
     */
    private fun isHeading(trimmed: String): Boolean {
        if (trimmed.length > HEADING_MAX_CHARS) return false
        if (!trimmed.startsWith("第")) return false
        return trimmed.take(HEADING_MAX_CHARS).any { it in HEADING_TAIL_CHARS }
    }

    /** 引文起行：开引号起首。 */
    private fun isQuoteStart(trimmed: String): Boolean =
        trimmed.isNotEmpty() && trimmed.first() in QUOTE_OPEN_CHARS

    // ─────────────────────────── 五、超长兜底与装配 ───────────────────────────

    /** 超长且无句读标点才硬切；有标点的超长段交句读件收口，本件不句中断词。 */
    private fun needsHardWrap(text: String): Boolean {
        if (text.length <= MAX_HARD_SPLIT_CHARS) return false
        return text.none { it in PUNCTUATION_CHARS }
    }

    /**
     * 硬切兜底：按固定字符块切分，块间偏移连续、文本拼接等于原文整行；首块带段首空白，
     * 后续块无前导空白。逐块标 [ParagraphSegment.hardWrapped]，不丢字。
     */
    private fun hardWrap(
        contentOffset: Int,
        trimmed: String,
        leading: String,
        indent: Int,
    ): List<ParagraphSegment> {
        val chunks = mutableListOf<ParagraphSegment>()
        var cursor = 0
        var first = true
        while (cursor < trimmed.length) {
            val end = (cursor + MAX_HARD_SPLIT_CHARS).coerceAtMost(trimmed.length)
            val chunk = trimmed.substring(cursor, end)
            val segLeading = if (first) leading else ""
            val segOffset = if (first) contentOffset - leading.length else contentOffset + cursor
            chunks += buildSegment(
                offset = segOffset,
                endOffset = contentOffset + end,
                kind = SegmentKind.BODY,
                indent = indent,
                leading = segLeading,
                text = chunk,
                hardWrapped = true,
                marker = null,
            )
            cursor = end
            first = false
        }
        return chunks
    }

    /** 统一装配不可变段条目；跨页可断口径按类型查表。 */
    private fun buildSegment(
        offset: Int,
        endOffset: Int,
        kind: SegmentKind,
        indent: Int,
        leading: String,
        text: String,
        hardWrapped: Boolean,
        marker: String?,
    ): ParagraphSegment = ParagraphSegment(
        offset = offset,
        endOffset = endOffset,
        kind = kind,
        indentLevel = indent,
        breakableAcrossPages = breakableAcrossPages(kind),
        preserveLeadingWhitespace = leading.isNotEmpty(),
        leadingWhitespace = leading,
        text = text,
        hardWrapped = hardWrapped,
        marker = marker,
    )

    /** 空行条目：不可断、不保留可排空白语义（空白本身即空行内容）；区间退化为空串。 */
    private fun blankSegment(offset: Int, leading: String): ParagraphSegment =
        ParagraphSegment(
            offset = offset,
            endOffset = offset,
            kind = SegmentKind.BLANK,
            indentLevel = 0,
            breakableAcrossPages = false,
            preserveLeadingWhitespace = false,
            leadingWhitespace = leading,
            text = "",
            hardWrapped = false,
            marker = null,
        )

    /**
     * 跨页可断口径：正文 / 引文可随页流断开；标题、诗行、图版、注释、空行整块保留，
     * 不允许跨页切开（标题与后续正文同页、诗行整联、图版独立占版位）。
     */
    private fun breakableAcrossPages(kind: SegmentKind): Boolean = when (kind) {
        SegmentKind.BODY, SegmentKind.QUOTE -> true
        SegmentKind.POEM_LINE, SegmentKind.PLATE_PLACEHOLDER,
        SegmentKind.HEADING, SegmentKind.ANNOTATION, SegmentKind.BLANK -> false
    }
}
