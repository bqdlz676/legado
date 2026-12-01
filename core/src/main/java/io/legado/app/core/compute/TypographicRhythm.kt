package io.legado.app.core.compute

/**
 * 行距与字距自适应纯 JVM 内核（零 Android / ui 依赖，不持平台 `Paint`、不读字体文件）。
 *
 * 为什么归 core：给定字号、行宽、单行字符与横竖排口径后，行距倍数、段间距比例、标点 /
 * 西文差异化字距、竖排字距随列宽变化、短行按字数反推字号，都是规则化的度量决策；本件只
 * 出「字号 / 行距 / 字距 / 段间距」四值度量表，不绘字形、不读皮肤谱系、不接翻页手势。
 *
 * 〔与 W81 / W29 的分工〕W81 [GlyphMetricsCache] 供单字宽度 / 字高度量；W29
 * [LineBreakPolicy] 按宽度把文本切成行、定断点与避头尾挤压记录。本件在上游两件之后消费
 * 「行宽 + 单行字符」，逐行出节奏四值：不量字（宽度归 W81）、不切行（断点归 W29）、不做
 * 避头尾挤压。真实 sp→px 换算、平台 `Paint.measureText` 回填与渲染接线另单，本件只预留
 * 四值表供上层消费。
 *
 * 〔单位口径〕字号 px（沿用 W81 `fontSizePx` 口径，本件不持 sp→px 换算）；行距 / 段间距
 * 以「相对字号的倍数」出值；字距以格计（一字身 = 1 格，与 [LineBreakPolicy.CJK_CHAR_CELLS]
 * 同口径）。px 落位、行距实高像素值归接线层，本件不出像素坐标。
 *
 * 〔边界口径〕字号 ≤ 0、行宽 ≤ 0、基线字距为负、折叠空白后单行字数为 0，均落
 * [RhythmResult.InsufficientData] 并带非空原因；行距倍数 / 字距越界走夹取分支
 * [RhythmResult.Clamped]；禁 `null`、禁静默猜默认值兜底、禁空白态。
 */
object TypographicRhythm {

    // ---- 行距倍数常量（相对字号，1.0 = 与字身等高） ----

    /**
     * 基准行距倍数：常规正文取 1.60 倍字身。
     *
     * 依据：中文阅读行距通行区间约 1.4–1.8，取中位偏松；短行 / 疏排下不再上探，长行逐字
     * 加距（见 [LINE_HEIGHT_RAMP_PER_CHAR]）以避免上下行串行。
     */
    const val BASE_LINE_HEIGHT_RATIO: Float = 1.60f

    /** 行距倍数下限：低于 1.25 行底贴行顶，串行风险高；再低属排版事故，夹到此值不再下压。 */
    const val MIN_LINE_HEIGHT_RATIO: Float = 1.25f

    /** 行距倍数上限：高于 2.00 行内空荡、翻页失速；长行增距到上限封顶，不再上探。 */
    const val MAX_LINE_HEIGHT_RATIO: Float = 2.00f

    /** 基准行字数：单行字数在此值以内按基准行距；超出部分才逐字加距。 */
    const val IDEAL_CHARS_PER_LINE: Float = 20f

    /**
     * 行距逐字增距步长：超出基准后每字加 0.015 倍行距。
     *
     * 依据：一行字数越多，纵向越密，行距略增以拉开上下行视线；步长取小值，避免长行行距
     * 跳变。封顶见 [MAX_RAMP_CHARS]。
     */
    const val LINE_HEIGHT_RAMP_PER_CHAR: Float = 0.015f

    /** 行距增距封顶字数：超出基准此字数后不再加距，避免超长行行距一路失控。 */
    const val MAX_RAMP_CHARS: Float = 30f

    /**
     * 段间距 / 行距比例：段间距取行距的 0.60 倍。
     *
     * 依据：传统中文段落段间留白略小于行间距；段间距随行距倍数联动，行距放宽时段间同步
     * 放宽，不另立独立档位。
     */
    const val PARAGRAPH_GAP_TO_LINE_RATIO: Float = 0.60f

    // ---- 字距常量（格，一字身 = 1 格） ----

    /**
     * 标点相邻字距收紧量：句读 / 括注两侧字距略收。
     *
     * 依据：标点字身不满格，两侧字距收紧可避免标点撑散字群；调整量为负，但终值夹在
     * [MIN_TRACKING_CELLS] 之上，不允许字形叠压。
     */
    const val PUNCT_TRACKING_ADJUST: Float = -0.03f

    /** 西文串内字距放宽量：拉丁字母 / 数字串内字距略松，避免西文挤成一团。 */
    const val WESTERN_TRACKING_ADJUST: Float = 0.02f

    /** 字距下限（格）：终值不得为负，负字距会让相邻字形叠压。 */
    const val MIN_TRACKING_CELLS: Float = 0f

    /** 字距上限（格）：字距超过 0.10 格字群散架，封到此值。 */
    const val MAX_TRACKING_CELLS: Float = 0.10f

    /**
     * 竖排参考列宽（格）：竖排字距按「实际列宽 / 参考列宽」随动。
     *
     * 依据：竖排时字距沿列向展开，窄列收紧、宽列放宽；横排不乘此系数。参考列宽取常见
     * 单栏宽度 10 格，仅作随动基准，不代表实际版心。
     */
    const val VERTICAL_REFERENCE_COLUMN_CELLS: Float = 10f

    // ---- 短行档常量 ----

    /** 短行字数阈值：折叠空白后单行非空字符少于此值，视为残行 / 短句，走短行字号反推档。 */
    const val SHORT_LINE_CHAR_THRESHOLD: Int = 8

    /** 短行字号下限比例：残行字号最多缩到基准的 0.85，再小影响可读。 */
    const val SHORT_LINE_FONT_SCALE_MIN: Float = 0.85f

    /** 短行字号反推步长：缺口内每缺一字，字号下调 0.02 倍，按缺口线性反推。 */
    const val SHORT_LINE_FONT_STEP_PER_CHAR: Float = 0.02f

    /** 短行字号上限比例：反推不得把短行字号放大到基准之上；放大归长行 / 标题档另决。 */
    const val SHORT_LINE_FONT_SCALE_MAX: Float = 1.00f

    /**
     * 对一行文本出节奏四值度量表。
     *
     * 校验顺序固定：字号闸 → 行宽闸 → 基线字距闸 → 单行字数闸；任一非法落
     * [RhythmResult.InsufficientData]，不按 0 / 默认值静默兜底。通过校验后依次算行距倍数、
     * 差异化字距、短行字号反推，最后按「夹取 > 规则调整 > 自然节奏」收口到 sealed 四态。
     *
     * @param fontSizePx 字号（px）；非正数几何非法。
     * @param lineWidthCells 行宽 / 列宽（格）；0 或负值属非法行宽。
     * @param lineText 待排单行文本；纯空白串折叠后无有效字符属数据不足。
     * @param vertical 是否竖排；竖排时字距随列宽乘随动系数，行距口径不变。
     * @param baseLetterSpacingCells 基线字距（格）；负值非法，不允许负字距入算。
     * @return [RhythmResult] 四态互斥：[RhythmResult.Rhythmic] / [RhythmResult.Adjusted] /
     *   [RhythmResult.Clamped] / [RhythmResult.InsufficientData]。
     */
    fun plan(
        fontSizePx: Float,
        lineWidthCells: Float,
        lineText: CharSequence,
        vertical: Boolean = false,
        baseLetterSpacingCells: Float = 0f,
    ): RhythmResult {
        // 字号闸：≤ 0 时字身占格无定义，显式拒绝。
        if (fontSizePx <= 0f) {
            return RhythmResult.InsufficientData(
                "字号为 $fontSizePx（≤ 0），字身占格无定义；须上层回传有效正字号",
            )
        }
        // 行宽闸：≤ 0 时字符无法落格，显式拒绝，不按 0 宽静默兜底。
        if (lineWidthCells <= 0f) {
            val reason = if (lineWidthCells < 0f) {
                "负行宽：$lineWidthCells 格（< 0），字段非法；须上层回传有效行宽"
            } else {
                "行宽为 0：单行容量 0 格，字符无法落格；须上层回传有效行宽"
            }
            return RhythmResult.InsufficientData(reason)
        }
        // 基线字距闸：负字距会让字形叠压，显式拒绝。
        if (baseLetterSpacingCells < 0f) {
            return RhythmResult.InsufficientData(
                "基线字距为 $baseLetterSpacingCells 格（< 0），负字距会叠压字形；" +
                    "须上层回传非负基线字距",
            )
        }

        val chars = countNonWhitespace(lineText)
        // 单行字数闸：折叠空白后无有效字符，信号整体缺失。
        if (chars == 0) {
            return RhythmResult.InsufficientData(
                "单行字数为 0：连续空白折叠后无有效字符；须上层回传正文行",
            )
        }

        val punctPresent = hasPunctuation(lineText)
        val westernPresent = hasWestern(lineText)

        // 行距倍数：基准 + 超基准字数的逐字增距，超字数封顶；随后夹取到合法区间。
        val excess = maxOf(0f, chars.toFloat() - IDEAL_CHARS_PER_LINE)
        val ramp = minOf(excess, MAX_RAMP_CHARS) * LINE_HEIGHT_RAMP_PER_CHAR
        var lineRatio = BASE_LINE_HEIGHT_RATIO + ramp
        val clampNotes = mutableListOf<String>()
        if (lineRatio > MAX_LINE_HEIGHT_RATIO) {
            clampNotes += "行距倍数 $lineRatio 超上限 $MAX_LINE_HEIGHT_RATIO，夹取到上限"
            lineRatio = MAX_LINE_HEIGHT_RATIO
        } else if (lineRatio < MIN_LINE_HEIGHT_RATIO) {
            clampNotes += "行距倍数 $lineRatio 低下限 $MIN_LINE_HEIGHT_RATIO，夹取到下限"
            lineRatio = MIN_LINE_HEIGHT_RATIO
        }

        // 字距：标点收紧 / 西文放宽叠加；竖排再乘列宽随动系数；最后夹取到合法区间。
        var tracking = baseLetterSpacingCells
        if (punctPresent) tracking += PUNCT_TRACKING_ADJUST
        if (westernPresent) tracking += WESTERN_TRACKING_ADJUST
        if (vertical) tracking *= lineWidthCells / VERTICAL_REFERENCE_COLUMN_CELLS
        if (tracking < MIN_TRACKING_CELLS) {
            clampNotes += "字距 $tracking 格低于下限 $MIN_TRACKING_CELLS，夹取到下限"
            tracking = MIN_TRACKING_CELLS
        } else if (tracking > MAX_TRACKING_CELLS) {
            clampNotes += "字距 $tracking 格超上限 $MAX_TRACKING_CELLS，夹取到上限"
            tracking = MAX_TRACKING_CELLS
        }

        // 基准度量（未走短行反推 / 夹取前的四值），供 Adjusted 态回传 from 对照。
        val baseline = RhythmMetrics(
            fontSizePx = fontSizePx,
            lineHeightRatio = BASE_LINE_HEIGHT_RATIO,
            letterSpacingCells = baseLetterSpacingCells,
            paragraphGapRatio = BASE_LINE_HEIGHT_RATIO * PARAGRAPH_GAP_TO_LINE_RATIO,
        )

        // 短行档：字数低于阈值，按缺口线性反推字号；字距放宽档留长行 / 接线层另决。
        var fontScale = 1f
        var adjustReason = ""
        if (chars < SHORT_LINE_CHAR_THRESHOLD) {
            val deficit = SHORT_LINE_CHAR_THRESHOLD - chars
            fontScale = (SHORT_LINE_FONT_SCALE_MAX - deficit * SHORT_LINE_FONT_STEP_PER_CHAR)
                .coerceIn(SHORT_LINE_FONT_SCALE_MIN, SHORT_LINE_FONT_SCALE_MAX)
            adjustReason = "短行反推：单行 $chars 字（< 阈值 $SHORT_LINE_CHAR_THRESHOLD），" +
                "字号按缺口缩至基准 $fontScale；字距放宽档与长行增距由规则表 / 接线层消费"
        }

        val metrics = RhythmMetrics(
            fontSizePx = fontSizePx * fontScale,
            lineHeightRatio = lineRatio,
            letterSpacingCells = tracking,
            paragraphGapRatio = lineRatio * PARAGRAPH_GAP_TO_LINE_RATIO,
        )

        val orientation = if (vertical) RhythmOrientation.Vertical else RhythmOrientation.Horizontal
        val scale = RhythmScale(orientation = orientation, density = densityOf(chars), charsPerLine = chars)

        // 收口优先级：夹取 > 规则调整 > 自然节奏；夹取说明里同时保留短行反推已作用的事实。
        return when {
            clampNotes.isNotEmpty() -> RhythmResult.Clamped(metrics, clampNotes.joinToString("；"))
            adjustReason.isNotBlank() -> RhythmResult.Adjusted(metrics, baseline, metrics, adjustReason)
            else -> RhythmResult.Rhythmic(metrics, scale)
        }
    }

    // ---- 内部实现 ----

    /** 统计折叠空白后的非空字符数；空白不计入单行字数，口径与 W29 空白折叠一致。 */
    private fun countNonWhitespace(text: CharSequence): Int {
        var count = 0
        for (ch in text) {
            if (!ch.isWhitespace()) count += 1
        }
        return count
    }

    /** 行内是否含标点：中文句读 / 括注 / 引号 + 常见 ASCII 标点，与 W29 避头尾集同源口径。 */
    private fun hasPunctuation(text: CharSequence): Boolean = text.any { it in PUNCT_SET }

    /** 行内是否含西文：拉丁字母或阿拉伯数字；命中即走西文字距放宽档。 */
    private fun hasWestern(text: CharSequence): Boolean = text.any { isWesternDigit(it) }

    /** 西文判定：大小写 ASCII 字母 / 数字；扩展拉丁与符号归标点类目保守处理。 */
    private fun isWesternDigit(ch: Char): Boolean =
        ch in 'a'..'z' || ch in 'A'..'Z' || ch.isDigit()

    /** 行密度档位：疏（短行）/ 常（基准区间）/ 密（超基准字数），供上层选节奏谱系。 */
    private fun densityOf(chars: Int): LineDensity = when {
        chars < SHORT_LINE_CHAR_THRESHOLD -> LineDensity.Sparse
        chars <= IDEAL_CHARS_PER_LINE.toInt() -> LineDensity.Standard
        else -> LineDensity.Dense
    }

    /**
     * 标点集：避头句读 / 括注 / 引号 + 常见 ASCII 标点。
     *
     * 为什么独立成表：W29 的避头尾集是私有判定集，本件只做字距类目识别，不共享可变状态；
     * 两表字符同源，后续若增标点类目，两处同步评估。
     */
    private val PUNCT_SET: Set<Char> = setOf(
        '，', '。', '、', '；', '：', '？', '！',
        '》', '」', '』', '】', '〉', '”', '’', '）', '…', '—',
        '（', '《', '「', '『', '【', '〈', '“', '‘',
        '.', ',', '!', '?', ';', ':', '-', '(', ')', '[', ']', '/', '·',
    )
}

/**
 * 单行节奏四值度量（不可变纯数据；本件只出倍数 / 格数，不出像素落位）。
 *
 * @param fontSizePx 字号（px；短行档为反推缩后值，其余档等于入参字号）。
 * @param lineHeightRatio 行距倍数（相对字号；行高 px = 字号 × 本倍数，落位归接线层）。
 * @param letterSpacingCells 字距（格，一字身 = 1 格；终值夹在
 *   [TypographicRhythm.MIN_TRACKING_CELLS, TypographicRhythm.MAX_TRACKING_CELLS]）。
 * @param paragraphGapRatio 段间距倍数（相对字号；= 行距倍数 ×
 *   [TypographicRhythm.PARAGRAPH_GAP_TO_LINE_RATIO]）。
 */
data class RhythmMetrics(
    val fontSizePx: Float,
    val lineHeightRatio: Float,
    val letterSpacingCells: Float,
    val paragraphGapRatio: Float,
)

/** 排版方向：横排 / 竖排；竖排字距随列宽随动，行距口径不变。 */
enum class RhythmOrientation {
    /** 横排：字距沿行向展开。 */
    Horizontal,

    /** 竖排：字距沿列向展开，乘列宽随动系数。 */
    Vertical,
}

/** 行密度档位：由单行字数落到疏 / 常 / 密，供上层选节奏谱系与动效档位。 */
enum class LineDensity {
    /** 疏：单行字数低于短行阈值，多为残行 / 短句。 */
    Sparse,

    /** 常：单行字数在基准区间内。 */
    Standard,

    /** 密：单行字数超出基准，行距已逐字增距。 */
    Dense,
}

/**
 * 节奏规模快照（随 [RhythmResult.Rhythmic] 回传，记录本次度量落在哪个方向 / 密度档）。
 *
 * @param orientation 排版方向。@param density 行密度档位。@param charsPerLine 折叠空白后的单行字数。
 */
data class RhythmScale(
    val orientation: RhythmOrientation,
    val density: LineDensity,
    val charsPerLine: Int,
)

/**
 * 节奏度量封闭结果：自然节奏 / 规则调整 / 越界夹取 / 数据不足 四态互斥，禁 `null`。
 *
 * 视觉样式、墨色、字体谱系选取不在本件；本件只回传四值度量表与档位信号。
 */
sealed class RhythmResult {

    /**
     * 自然节奏：未走短行反推、无越界夹取，四值取自规则表基准档。
     *
     * @param metrics 度量四值。@param scale 方向 / 密度 / 字数规模快照。
     */
    data class Rhythmic(
        val metrics: RhythmMetrics,
        val scale: RhythmScale,
    ) : RhythmResult()

    /**
     * 规则调整：短行字号反推（或后续新增规则档）改动了基准四值。
     *
     * @param metrics 调整后度量四值。@param from 调整前基准四值。@param to 调整后四值（与 [metrics] 同值）。
     * @param reason 调整依据（中文短句，含字数与档位，可直接展示核对）。
     */
    data class Adjusted(
        val metrics: RhythmMetrics,
        val from: RhythmMetrics,
        val to: RhythmMetrics,
        val reason: String,
    ) : RhythmResult()

    /**
     * 越界夹取：行距倍数或字距算出值超出合法区间，已夹到上下限。
     *
     * @param metrics 夹取后度量四值。@param reason 被夹字段与上下限（中文短句，多条以分号分隔）。
     */
    data class Clamped(
        val metrics: RhythmMetrics,
        val reason: String,
    ) : RhythmResult()

    /**
     * 数据不足 / 规格非法：字号非正、行宽非正、基线字距为负、单行字数为 0；
     * 上层须先补数据或核对来源再排，不得猜默认值兜底。
     */
    data class InsufficientData(
        val reason: String,
    ) : RhythmResult()
}
