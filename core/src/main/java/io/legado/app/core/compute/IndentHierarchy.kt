package io.legado.app.core.compute

/**
 * 段落首行缩进与嵌套引文缩进层级内核（纯 JVM、确定性规则；零平台依赖、零绘制）。
 *
 * 〔分工划界〕本件只算「每段左缩进几格、首行缩进几格、对齐方式、嵌套层级、是否挂左侧竖线
 * 标记」的决策数据；不切句、不分页、不做避头尾、不算行高、不绘像素。句读停顿分段归 W78
 * ProsodyRenderSegment（只出停顿档位与渲染分段）；每页行数 / 段落切点归 W55
 * HorizontalPaginationBudget（只出版心预算与翻页决策）。行内折行、竖线绘制、悬挂对齐
 * 实际坐标由后置接线层另单消费本件结果。
 *
 * 〔单位口径〕格（一字身宽 = 1 格），与 [HorizontalPaginationBudget] 同口径，不做 px / dp /
 * sp 换算；缩进序列与段落下标逐一对齐，不静默丢段，无法落位走
 * [IndentResult.InsufficientData]。
 *
 * 〔体裁规则〕
 *  - 正文 [ParagraphKind.Body]：首行缩进 [IndentConfig.firstLineIndentChars] 格，整体左不缩；
 *  - 引文 [ParagraphKind.Quote]：整体左缩、首行不缩进；嵌套每深一级再加一级缩进，层级
 *    超过 [IndentConfig.maxQuoteLevels] 后不再加级，改挂左侧竖线标记以示层级；
 *  - 诗行 / 词牌 [ParagraphKind.Poem]：居中，左右均不缩进；
 *  - 列表项 [ParagraphKind.ListItem]：按标记悬挂对齐，标记占宽计入悬挂缩进；
 *  - 对话行 [ParagraphKind.Dialogue]：引号起首，不额外缩进。
 *
 * 〔边界口径〕段落为空 / 纯空白、首行缩进字数 ≤ 0、引文缩进字数 ≤ 0、层级上限 ≤ 0、版心宽
 * ≤ 0、最小可排宽为负、嵌套深度为负，全部落 [IndentResult.InsufficientData]；缩进把版心压到
 * 最小可排宽以下时逐级回退并记录，落 [IndentResult.Clamped]；超层级上限的引文落
 * [IndentResult.Collapsed]。禁 `null` 兜底、禁静默降级、禁空白态。
 */
object IndentHierarchy {

    /** 正文默认首行缩进字数（两字，中文排版通例段首空两格）；本内核只出格数，字形留白由接线层落。 */
    const val DEFAULT_FIRST_LINE_INDENT_CHARS: Int = 2

    /** 引文每层默认左缩进字数：嵌套每深一级在左侧加这一档格数。 */
    const val DEFAULT_QUOTE_INDENT_CHARS: Int = 2

    /** 嵌套引文层级默认上限：白话章回外层引语 + 内层回想 + 再内层转述三层已足覆盖常见套写，四层以上罕见。 */
    const val DEFAULT_MAX_QUOTE_LEVELS: Int = 3

    /** 版心最小可排宽（字数）：缩进后剩余行宽低于此值判触底，逐级回退；再窄则交上层换字号 / 加版心宽。 */
    const val DEFAULT_MIN_USABLE_WIDTH_CHARS: Int = 4

    /** 默认版心宽（字数）：仅作测试与样例基线用；真实版心宽由上层按页面度量注入。 */
    const val DEFAULT_CONTENT_WIDTH_CHARS: Int = 20

    /**
     * 对一组段落序列算缩进层级决策。校验顺序：序列空闸 → 规格闸（缩进字数 / 层级上限 / 版心宽 /
     * 最小可排宽）→ 逐段边界闸（空白段 / 深度越界）→ 体裁定型 → 层级封顶 → 版心触底回退 → 汇总四态。
     * 任一非法维度落封闭 sealed 分支，不抛裸异常、不补默认缩进。
     *
     * @param paragraphs 段落序列（顺序即正文出现顺序；下标即结果行下标）。
     * @param config 缩进 / 层级 / 版心宽规格；缺省走 [IndentConfig.Default]。
     * @return 四态互斥结果：正常缩进 / 触底回退 / 超限封顶挂竖线 / 数据不足。
     */
    fun indentAll(
        paragraphs: List<IndentParagraph>,
        config: IndentConfig = IndentConfig.Default,
    ): IndentResult {
        // 序列空闸：连段落都没有，缩进层级无从对齐，不补默认段。
        if (paragraphs.isEmpty()) {
            return IndentResult.InsufficientData(
                "段落序列为空：缩进层级缺少可对齐段落，须上层先回传章节段落序列",
            )
        }
        // 规格闸：首行缩进字数非正，正文段首无格可空，属规格非法而非可回退项。
        if (config.firstLineIndentChars <= 0) {
            return IndentResult.InsufficientData(
                "首行缩进字数为 ${config.firstLineIndentChars}（≤ 0），规格非法；须上层回传正缩进字数",
            )
        }
        // 规格闸：引文每层缩进字数非正，嵌套层级差无法体现，同属规格非法。
        if (config.quoteIndentChars <= 0) {
            return IndentResult.InsufficientData(
                "引文每层缩进字数为 ${config.quoteIndentChars}（≤ 0），规格非法；须上层回传正缩进字数",
            )
        }
        // 规格闸：层级上限非正，引文一律封顶在零层，超限判定无意义。
        if (config.maxQuoteLevels <= 0) {
            return IndentResult.InsufficientData(
                "层级上限为 ${config.maxQuoteLevels}（≤ 0），规格非法；须上层回传正层级上限",
            )
        }
        // 规格闸：版心宽非正，几何非法，缩进后行宽无从折算。
        if (config.contentWidthChars <= 0) {
            return IndentResult.InsufficientData(
                "版心宽为 ${config.contentWidthChars} 格（≤ 0），几何非法；须上层回传有效版心宽",
            )
        }
        // 规格闸：最小可排宽为负属于口径错误；零表示不设下限，允许排到窄栏。
        if (config.minUsableWidthChars < 0) {
            return IndentResult.InsufficientData(
                "最小可排宽为 ${config.minUsableWidthChars} 格（负），几何非法；须上层回传非负下限",
            )
        }

        val resolved = mutableListOf<Resolved>()
        paragraphs.forEachIndexed { index, paragraph ->
            // 段内空白闸：纯空白段无可排字符，缩进无对象；空串与全空白同属数据缺失。
            if (paragraph.text.isBlank()) {
                return IndentResult.InsufficientData(
                    "第 $index 段为空白：段落无正文可排，须上层补段落正文后再算缩进",
                )
            }
            // 深度越界闸：嵌套层级为负没有对应的排版层级，倒挂层级会让缩进档反向，入口即拒。
            if (paragraph.nestLevel < 0) {
                return IndentResult.InsufficientData(
                    "第 $index 段嵌套层级为 ${paragraph.nestLevel}（负，越界）；须上层回传非负层级",
                )
            }
            resolved += resolveParagraph(paragraph, config, index)
        }

        val lines = resolved.map { it.line }
        val levels = resolved.map { it.line.level }

        // 汇总优先级：触底回退优先于超限封顶——回退改变了实际缩进值，须先在 Clamped 里如实记录。
        val clampedIndex = resolved.indexOfFirst { it.backedOff }
        if (clampedIndex >= 0) {
            val backoff = resolved[clampedIndex]
            return IndentResult.Clamped(
                lines = lines,
                reason = "第 $clampedIndex 段缩进触底：版心宽 ${config.contentWidthChars} 格、" +
                    "最小可排 ${config.minUsableWidthChars} 格，已回退到层级 ${backoff.line.level}、" +
                    "左缩 ${backoff.line.leftIndentCells} 格、首行缩 ${backoff.line.firstLineIndentCells} 格",
            )
        }
        val collapsedIndex = resolved.indexOfFirst { it.overLimit }
        if (collapsedIndex >= 0) {
            val collapsed = resolved[collapsedIndex]
            return IndentResult.Collapsed(
                lines = lines,
                reason = "第 $collapsedIndex 段嵌套层级 ${paragraphs[collapsedIndex].nestLevel} 超过上限 " +
                    "${config.maxQuoteLevels}，不再加级，按第 ${collapsed.line.level} 级缩进并挂左侧竖线标记层级",
            )
        }
        return IndentResult.Indented(lines = lines, levels = levels)
    }

    /**
     * 单段便捷入口：包一层序列走 [indentAll]，供接线层逐段取决策；批次场景仍应走批量入口以共享规格校验。
     */
    fun indentOne(
        paragraph: IndentParagraph,
        config: IndentConfig = IndentConfig.Default,
    ): IndentResult = indentAll(listOf(paragraph), config)

    /** 逐段定型：按体裁算初始左缩 / 首行缩 / 悬挂 / 层级 / 竖线标记，再交版心触底回退。 */
    private fun resolveParagraph(
        paragraph: IndentParagraph,
        config: IndentConfig,
        index: Int,
    ): Resolved {
        val step = config.quoteIndentChars
        return when (paragraph.kind) {
            // 诗行 / 词牌：居中版式，左右均不缩进，层级记零；居中对齐由接线层按行宽落基线。
            ParagraphKind.Poem -> Resolved(
                line = LineIndent(
                    lineIndex = index,
                    leftIndentCells = 0,
                    firstLineIndentCells = 0,
                    hangingIndentCells = 0,
                    level = 0,
                    markerBar = false,
                    alignment = LineAlignment.Center,
                ),
                backedOff = false,
                overLimit = false,
            )
            // 对话行：引号起首的道白不额外缩进，左缩 / 首行缩均置零；轮次归属归 W62 断句件。
            ParagraphKind.Dialogue -> Resolved(
                line = LineIndent(
                    lineIndex = index,
                    leftIndentCells = 0,
                    firstLineIndentCells = 0,
                    hangingIndentCells = 0,
                    level = 0,
                    markerBar = false,
                    alignment = LineAlignment.Justify,
                ),
                backedOff = false,
                overLimit = false,
            )
            // 列表项：标记占宽作为悬挂缩进，后续行对齐到标记之后；层级按嵌套深度同档左缩。
            ParagraphKind.ListItem -> {
                val level = paragraph.nestLevel
                val markerWidth = paragraph.marker?.length ?: 0
                val base = ClampBase(
                    left = level * step,
                    first = 0,
                    level = level,
                    overLimit = false,
                )
                clampWidth(base, config, paragraph.kind, markerWidth, index)
            }
            // 正文：首行空两字（可配字数），整体左不缩。
            ParagraphKind.Body -> {
                val base = ClampBase(
                    left = 0,
                    first = config.firstLineIndentChars,
                    level = 0,
                    overLimit = false,
                )
                clampWidth(base, config, paragraph.kind, 0, index)
            }
            // 引文：层级封顶；超限不再加级，改挂竖线标记。首行不缩进，整段整体左缩。
            ParagraphKind.Quote -> {
                val rawLevel = paragraph.nestLevel
                val overLimit = rawLevel > config.maxQuoteLevels
                val cappedLevel = minOf(rawLevel, config.maxQuoteLevels)
                val base = ClampBase(
                    left = cappedLevel * step,
                    first = 0,
                    level = cappedLevel,
                    overLimit = overLimit,
                )
                clampWidth(base, config, paragraph.kind, 0, index)
            }
        }
    }

    /**
     * 版心触底回退：缩进后剩余行宽低于 [IndentConfig.minUsableWidthChars] 时，先降引文 / 列表层级，
     * 再撤首行缩进，最后清零左缩进；每退一档记 [Resolved.backedOff]。退到零缩进仍不足属几何本身
     * 过窄，不再猜更窄排版，交由上层换字号 / 加版心宽。
     */
    private fun clampWidth(
        base: ClampBase,
        config: IndentConfig,
        kind: ParagraphKind,
        hanging: Int,
        index: Int,
    ): Resolved {
        var left = base.left
        var first = base.first
        var level = base.level
        var backedOff = false

        fun usableWidth(): Int = config.contentWidthChars - left - first

        while (usableWidth() < config.minUsableWidthChars) {
            // 第一档回退：降一级嵌套，左缩进减一档；引文 / 列表同口径。
            if (level > 0) {
                level -= 1
                left -= config.quoteIndentChars
                backedOff = true
                continue
            }
            // 第二档回退：撤首行缩进（正文段首空两格让位给行宽）。
            if (first > 0) {
                first = 0
                backedOff = true
                continue
            }
            // 第三档回退：清零剩余左缩进；到此仍不足即版心几何本身过窄，跳出交上层处置。
            if (left > 0) {
                left = 0
                backedOff = true
                continue
            }
            break
        }

        val alignment = when (kind) {
            ParagraphKind.Poem -> LineAlignment.Center
            ParagraphKind.ListItem -> LineAlignment.Hanging
            else -> LineAlignment.Justify
        }
        val line = LineIndent(
            lineIndex = index,
            leftIndentCells = left,
            firstLineIndentCells = first,
            hangingIndentCells = hanging,
            level = level,
            markerBar = base.overLimit,
            alignment = alignment,
        )
        return Resolved(line = line, backedOff = backedOff, overLimit = base.overLimit)
    }

    /** 逐段定型内部中转：封顶后的初始缩进与是否超限，供回退与汇总读取。 */
    private data class ClampBase(
        val left: Int,
        val first: Int,
        val level: Int,
        val overLimit: Boolean,
    )

    /** 逐段回退结果：定型后的行缩进、是否发生过回退、是否超限封顶。 */
    private data class Resolved(
        val line: LineIndent,
        val backedOff: Boolean,
        val overLimit: Boolean,
    )
}

/** 段落体裁：决定首行 / 左缩进基型；体裁由上层按章节标记与文本起首判定后注入。 */
enum class ParagraphKind {
    /** 正文叙述段：首行缩进两字（可配字数），左不缩。 */
    Body,

    /** 引文 / 缩进引用块：整体左缩、首行不缩，按嵌套层级加级。 */
    Quote,

    /** 诗行 / 词牌：居中，左右均不缩进。 */
    Poem,

    /** 列表项：按标记悬挂对齐，标记宽计入悬挂缩进。 */
    ListItem,

    /** 对话行：引号起首的道白，不额外缩进。 */
    Dialogue,
}

/** 行对齐方式：两端对齐 / 居中 / 悬挂（标记行首、后续行对齐到标记之后）。 */
enum class LineAlignment {
    /** 两端对齐：正文 / 引文 / 对话的常规满行排版。 */
    Justify,

    /** 居中：诗行 / 词牌按行宽居中落基线。 */
    Center,

    /** 悬挂：列表标记占首行宽，后续行缩进到标记之后。 */
    Hanging,
}

/**
 * 待排段落（不可变纯数据；判定函数只读它）。
 *
 * @param text 段落原文；断行 / 避头尾归断行层，本件只按体裁取缩进。
 * @param kind 段落体裁；决定缩进基型与对齐方式。
 * @param nestLevel 嵌套层级（0 = 顶层）；引文 / 列表每深一级加一档缩进；负值属越界。
 * @param marker 列表标记原文（如 `1.`、`•`）；仅 [ParagraphKind.ListItem] 使用，宽度按字符数计悬挂格数。
 */
data class IndentParagraph(
    val text: String,
    val kind: ParagraphKind,
    val nestLevel: Int = 0,
    val marker: String? = null,
)

/**
 * 缩进规格（不可变纯数据；判定函数只读它）。
 *
 * @param firstLineIndentChars 正文首行缩进字数（格）；非正数属规格非法。
 * @param quoteIndentChars 引文 / 列表每层左缩进字数（格）；非正数属规格非法。
 * @param maxQuoteLevels 嵌套引文层级上限；超限不再加级，改挂竖线标记；非正数属规格非法。
 * @param minUsableWidthChars 缩进后最小可排行宽（字数）；低于此值逐级回退；负值属几何非法。
 * @param contentWidthChars 版心宽（格，一行可容字数）；非正数属几何非法。
 */
data class IndentConfig(
    val firstLineIndentChars: Int,
    val quoteIndentChars: Int,
    val maxQuoteLevels: Int,
    val minUsableWidthChars: Int,
    val contentWidthChars: Int,
) {
    companion object {
        /** 基线规格：首行两字。为闭合编译补的最小定义，取值回源本类 KDoc 基线口径。 */
        private const val DEFAULT_FIRST_LINE_INDENT_CHARS: Int = 2
        /** 基线规格：引文 / 列表每层两字。 */
        private const val DEFAULT_QUOTE_INDENT_CHARS: Int = 2
        /** 基线规格：三层引文上限。 */
        private const val DEFAULT_MAX_QUOTE_LEVELS: Int = 3
        /** 基线规格：最小可排四字。 */
        private const val DEFAULT_MIN_USABLE_WIDTH_CHARS: Int = 4
        /** 基线规格：版心二十字。 */
        private const val DEFAULT_CONTENT_WIDTH_CHARS: Int = 20

        /** 基线规格：首行两字、每层两字、三层上限、最小可排四字、版心二十字。 */
        val Default: IndentConfig = IndentConfig(
            firstLineIndentChars = IndentHierarchy.DEFAULT_FIRST_LINE_INDENT_CHARS,
            quoteIndentChars = IndentHierarchy.DEFAULT_QUOTE_INDENT_CHARS,
            maxQuoteLevels = IndentHierarchy.DEFAULT_MAX_QUOTE_LEVELS,
            minUsableWidthChars = IndentHierarchy.DEFAULT_MIN_USABLE_WIDTH_CHARS,
            contentWidthChars = IndentHierarchy.DEFAULT_CONTENT_WIDTH_CHARS,
        )
    }
}

/**
 * 单行缩进决策（不可变纯数据；与段落下标逐一对齐）。
 *
 * @param lineIndex 段落 / 行下标（0 起），与输入序列顺序一致。
 * @param leftIndentCells 整体左缩进（格）：引文 / 列表按层级加档，正文 / 诗行 / 对话为零。
 * @param firstLineIndentCells 首行缩进（格）：正文首行空两字；引文 / 诗行 / 列表 / 对话为零。
 * @param hangingIndentCells 悬挂缩进（格）：列表标记占宽；其余体裁为零。
 * @param level 生效嵌套层级（已封顶 / 已回退）；诗行 / 正文 / 对话记零。
 * @param markerBar 是否挂左侧竖线标记：仅超限封顶的引文为真，竖线绘制归后置层。
 * @param alignment 对齐方式：两端 / 居中 / 悬挂。
 */
data class LineIndent(
    val lineIndex: Int,
    val leftIndentCells: Int,
    val firstLineIndentCells: Int,
    val hangingIndentCells: Int,
    val level: Int,
    val markerBar: Boolean,
    val alignment: LineAlignment,
)

/**
 * 缩进层级封闭结果：正常缩进 / 触底回退 / 超限封顶 / 数据不足 四态互斥，禁 `null`。
 *
 * 视觉样式不在本件：竖线画法、悬挂悬挂线、居中基线偏移由后置皮肤 / 接线层按决策类型取值。
 */
sealed class IndentResult {

    /**
     * 正常缩进：体裁规则与版心宽度均未触发回退或封顶。
     *
     * @param lines 逐行缩进决策序列（顺序同输入段落）。
     * @param levels 逐段生效层级（与 [lines] 等长对齐）。
     */
    data class Indented(
        val lines: List<LineIndent>,
        val levels: List<Int>,
    ) : IndentResult()

    /**
     * 触底回退：缩进把版心压到最小可排宽以下，已逐级回退（降层级 / 撤首行缩 / 清零左缩）；
     * 上层应记录回退档位，仍不足时换字号 / 加版心宽。
     *
     * @param lines 回退后的逐行缩进决策序列。
     * @param reason 触底成因与回退档位（中文短句，含数值，可直接展示核对）。
     */
    data class Clamped(
        val lines: List<LineIndent>,
        val reason: String,
    ) : IndentResult()

    /**
     * 超限封顶：嵌套层级超过上限，不再加级，按上限层缩进并挂左侧竖线标记以示层级。
     *
     * @param lines 封顶后的逐行缩进决策序列。
     * @param reason 超限段下标、原始层级与上限（中文短句，可直接展示核对）。
     */
    data class Collapsed(
        val lines: List<LineIndent>,
        val reason: String,
    ) : IndentResult()

    /**
     * 数据不足 / 规格非法：空序列、空白段、缩进字数非正、层级上限非正、版心宽非正、
     * 最小可排宽为负、嵌套深度为负；上层须先补数据 / 修规格再排，不得猜默认缩进兜底。
     */
    data class InsufficientData(
        val reason: String,
    ) : IndentResult()
}
