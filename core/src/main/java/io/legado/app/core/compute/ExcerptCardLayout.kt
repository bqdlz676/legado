package io.legado.app.core.compute

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min

/**
 * 读书摘录分享卡 · 三段排版与档位缩放纯函数内核（纯 JVM，零 Android / ui 依赖）。
 * 为什么归 core：档位、三段高度分配、分栏数、字号缩放、整行截断，都是给定内容长度、
 * 卡面格数、字号与行距后的几何与文本流决策；不触碰平台 `Paint` / `View`、不读皮肤谱系
 * 与色板，只出「卡面多大、正文占几栏几行、出处 / 落款各占多高、字号缩到几档、截断在哪」
 * 的决策数据，供接线层逐段绘制与导出图片。
 * 〔单位口径〕格（一字身 = 1 格），与 [HorizontalPaginationBudget] / [LineBreakPolicy]
 * 同口径，不做 px / dp / sp 换算；文本流与原文长度对齐，截断只按整行切，不留半行裁切。
 * 〔与 W55 横排分页 [HorizontalPaginationBudget] 的差异〕W55 是阅读页分页：把整章
 * 图文混排切成多页，决策单位是「页 + 块 + 跨页切点」，含插图绕排、寡行孤行、标点挤压
 * 省格池；本件是单张分享卡三段排版，决策单位是「正文 / 出处 / 落款三个横向带」，不跨页、
 * 无插图绕排、无标点挤压池。W55 溢出救援走标点省格；本件超长摘录先缩字号（基准 → 下限），
 * 缩到下限仍超再整行截断。W55 版心宽高由阅读页给定；本件卡面高由档位（1:1 / 4:5 / 9:16）
 * 从宽推算。衔接点：行内断点 / 避头尾归 [LineBreakPolicy]；卡面绘制、底纹、墨色、
 * 暖金辉光与 PNG 导出归接线层另单。
 */
object ExcerptCardLayout {

    // ---- 档位与几何常量（格 / 比例；阈值集中一处，禁散落魔法数） ----

    /** 基准正文字号（px）：行高折算锚点；与 W55 [HorizontalPaginationBudget.REF_BODY_FONT_SIZE_PX] 同值口径。 */
    const val REF_BODY_FONT_SIZE_PX: Float = 18f

    /** CJK 单字占格：横排 / 竖排等宽一字一格；窄体收窄归度量端口，本件按整格估算。 */
    const val CJK_CHAR_CELLS: Float = 1f

    /** 浮点比较容差（格）：宽高比与留白除累计误差约 1e-6，留此容差避免「恰好贴边」被误判溢出。 */
    const val SQUEEZE_EPSILON: Float = 1e-6f

    /** 摘录字符上限：单卡承载有观感上限，超出即显式数据不足，不在卡面硬塞密文。 */
    const val MAX_EXCERPT_CHARS: Int = 600

    /** 落款区固定带高（格）：落款只放一行署名 / 批注摘要，带高不随字数伸缩（测试钉死）。 */
    const val SIGNOFF_BAND_HEIGHT_CELLS: Float = 2f

    /** 出处正文字号相对正文比例：出处为次级信息，字身收窄；占格与行高按此比例折算。 */
    const val ATTRIBUTION_FONT_RATIO: Float = 0.6f

    /** 段间距（格）：正文带与出处带、出处带与落款带之间的纵向留白。 */
    const val SECTION_GAP_CELLS: Float = 0.5f

    /** 字号缩放步长：超长摘录逐档下压字号直到可容；末档对齐下限，不做连续无级缩放。 */
    const val FONT_SHRINK_STEP: Float = 0.1f

    /** 1:1 方卡高宽比：高 = 宽 × 此系数。 */
    const val RATIO_SQUARE_HEIGHT: Float = 1f

    /** 4:5 竖卡高宽比：高 = 宽 × 5/4。 */
    const val RATIO_4_5_HEIGHT: Float = 5f / 4f

    /** 9:16 全屏竖卡高宽比：高 = 宽 × 16/9。 */
    const val RATIO_9_16_HEIGHT: Float = 16f / 9f

    /** 1:1 方卡正文栏数：方卡宽度充裕，正文双栏排。 */
    const val COLUMNS_SQUARE: Int = 2

    /** 竖卡（4:5 / 9:16）正文栏数：竖版版心窄，正文单栏排。 */
    const val COLUMNS_PORTRAIT: Int = 1

    /**
     * 对一段摘录出分享卡排版决策。
     * 校验顺序：摘录空闸 → 宽高比闸 → 卡面几何闸 → 留白短边闸 → 摘录长度上限闸 →
     * 字号下限闸 → 行距闸 → 三段带高分配 → 分栏容量测算 → 缩档 / 截断。任一非法维度
     * 落 [ExcerptCardLayoutResult.InsufficientData]，禁 `null` 兜底、禁静默降级。
     * @param spec 摘录内容、档位、书写方向、卡面格数、留白、字号上下限与行距规格。
     * @return 四态互斥结果：自然容纳 / 缩字号后容纳 / 下限仍超整行截断 / 数据不足。
     */
    fun plan(spec: ExcerptCardSpec): ExcerptCardLayoutResult {
        val excerpt = spec.content.excerpt.trim()
        if (excerpt.isEmpty()) {
            return ExcerptCardLayoutResult.InsufficientData(
                "摘录为空：原文无有效字符，须上层先回传摘录正文后再排",
            )
        }
        val ratio = spec.ratio ?: return ExcerptCardLayoutResult.InsufficientData(
            "宽高比未知：档位未给定（1:1 / 4:5 / 9:16），无法推算卡面高，须上层选定档位",
        )
        if (spec.cardWidthCells <= 0f) {
            return ExcerptCardLayoutResult.InsufficientData(
                "卡面宽为 ${spec.cardWidthCells} 格（≤ 0），几何非法；须上层回传有效卡面宽",
            )
        }
        if (spec.marginCells < 0f) {
            return ExcerptCardLayoutResult.InsufficientData(
                "留白为 ${spec.marginCells} 格（负），几何非法；留白只允许非负",
            )
        }

        val cardHeight = cardHeight(spec.cardWidthCells, ratio)
        val shortSide = min(spec.cardWidthCells, cardHeight)
        if (spec.marginCells * 2f > shortSide + SQUEEZE_EPSILON) {
            return ExcerptCardLayoutResult.InsufficientData(
                "留白 ${spec.marginCells} 格超过卡片短边 $shortSide 格（双边留白 " +
                    "${spec.marginCells * 2f} > 短边），版心无可用位置；须上层收窄留白或放大卡面",
            )
        }
        if (excerpt.length > MAX_EXCERPT_CHARS) {
            return ExcerptCardLayoutResult.InsufficientData(
                "摘录 ${excerpt.length} 字超上限 $MAX_EXCERPT_CHARS 字；须上层先节选分段，不在单卡硬塞",
            )
        }
        if (spec.baseFontSizePx <= 0f || spec.minFontSizePx <= 0f) {
            return ExcerptCardLayoutResult.InsufficientData(
                "字号基准 ${spec.baseFontSizePx}px / 下限 ${spec.minFontSizePx}px 存在非正数，几何非法；须上层回传正字号",
            )
        }
        if (spec.minFontSizePx >= spec.baseFontSizePx) {
            return ExcerptCardLayoutResult.InsufficientData(
                "字号下限 ${spec.minFontSizePx}px 不低于基准 ${spec.baseFontSizePx}px，下限越界；" +
                    "须保证下限 < 基准，留出可读缩档空间",
            )
        }
        if (spec.lineSpacingRatio <= 0f) {
            return ExcerptCardLayoutResult.InsufficientData(
                "行距系数为 ${spec.lineSpacingRatio}（≤ 0），规格非法；须上层回传正行距系数",
            )
        }

        val innerWidth = spec.cardWidthCells - spec.marginCells * 2f
        val innerHeight = cardHeight - spec.marginCells * 2f

        // 落款带固定高先扣；出处带高随字数增长；剩余全部归正文。
        val signoffBand = SIGNOFF_BAND_HEIGHT_CELLS
        val attributionLines = attributionLineCount(spec.content.attribution.trim(), innerWidth, spec)
        val attributionHeight = attributionLines * attributionLineHeight(spec)
        val bodyHeight = innerHeight - signoffBand - attributionHeight - SECTION_GAP_CELLS * 2f
        if (bodyHeight <= SQUEEZE_EPSILON) {
            return ExcerptCardLayoutResult.InsufficientData(
                "正文区高 $bodyHeight 格 ≤ 0：出处 / 落款带已占满版心；须上层放大卡面或缩短出处",
            )
        }

        val columns = columnsOf(ratio)
        val minScale = spec.minFontSizePx / spec.baseFontSizePx

        // 第一档：基准字号直接测算，可容即 Laid。
        val baseFit = fitAtScale(
            scale = 1f,
            innerWidth = innerWidth,
            bodyHeight = bodyHeight,
            columns = columns,
            excerptLength = excerpt.length,
            spec = spec,
        )
        if (baseFit.fits) {
            val layout = buildLayout(
                spec = spec,
                ratio = ratio,
                cardHeight = cardHeight,
                bodyHeight = bodyHeight,
                columns = columns,
                attributionLines = attributionLines,
                attributionHeight = attributionHeight,
                scale = 1f,
                body = baseFit,
                truncated = false,
            )
            return ExcerptCardLayoutResult.Laid(layout, scale = 1f)
        }

        // 逐档缩字号：步长下压直到下限；首档可容即 Scaled。
        var scale = 1f - FONT_SHRINK_STEP
        while (scale > minScale + SQUEEZE_EPSILON) {
            val fit = fitAtScale(scale, innerWidth, bodyHeight, columns, excerpt.length, spec)
            if (fit.fits) {
                val layout = buildLayout(
                    spec = spec,
                    ratio = ratio,
                    cardHeight = cardHeight,
                    bodyHeight = bodyHeight,
                    columns = columns,
                    attributionLines = attributionLines,
                    attributionHeight = attributionHeight,
                    scale = scale,
                    body = fit,
                    truncated = false,
                )
                return ExcerptCardLayoutResult.Scaled(
                    layout = layout,
                    from = 1f,
                    to = scale,
                    reason = "摘录较长：基准字号下正文 ${baseFit.neededLines} 行超出 $columns 栏容量，" +
                        "字号由基准缩至 ${(scale * 100).toInt()}% 后可容",
                )
            }
            scale -= FONT_SHRINK_STEP
        }

        // 下限档仍超：整行截断，不留半行；截断后的行 / 字数按下限档整行对齐。
        val floorFit = fitAtScale(minScale, innerWidth, bodyHeight, columns, excerpt.length, spec)
        val layout = buildLayout(
            spec = spec,
            ratio = ratio,
            cardHeight = cardHeight,
            bodyHeight = bodyHeight,
            columns = columns,
            attributionLines = attributionLines,
            attributionHeight = attributionHeight,
            scale = minScale,
            body = floorFit,
            truncated = true,
        )
        return ExcerptCardLayoutResult.Clamped(
            layout = layout,
            reason = "摘录过长：字号已缩至下限 ${spec.minFontSizePx}px 仍超正文区；按整行截断至 " +
                "${floorFit.charsShown} 字，未保留半行裁切，余文须上层分段成卡",
        )
    }

    // ---- 内部实现 ----

    /** 某一档缩放下的正文容量测算结果（不可变纯数据）。 */
    private data class Fit(
        val fits: Boolean,
        val charsPerLine: Int,
        val linesPerColumn: Int,
        val neededLines: Int,
        val totalLines: Int,
        val charsShown: Int,
    )

    /**
     * 按给定缩放比测算正文容量：每行字数、每栏行数、所需行数与可展示字数。
     * 截断口径：不可容时可展示字数 = 整行数 × 每行字数，绝不留半行；每行字数 / 每栏
     * 行数任一不足 1 判不可容，不按 0 宽静默兜底。
     */
    private fun fitAtScale(
        scale: Float,
        innerWidth: Float,
        bodyHeight: Float,
        columns: Int,
        excerptLength: Int,
        spec: ExcerptCardSpec,
    ): Fit {
        val charCell = scale * CJK_CHAR_CELLS
        val charsPerLine = floor(innerWidth / columns / charCell).toInt()
        val lineHeight = (spec.baseFontSizePx * scale / REF_BODY_FONT_SIZE_PX) * spec.lineSpacingRatio
        val linesPerColumn = floor(bodyHeight / lineHeight).toInt()
        val capacityChars = columns * linesPerColumn * charsPerLine
        val safeCharsPerLine = charsPerLine.coerceAtLeast(1)
        val neededLines = ceil(excerptLength.toFloat() / safeCharsPerLine).toInt()
        val fits = charsPerLine >= 1 && linesPerColumn >= 1 && excerptLength <= capacityChars
        val totalLines = if (fits) neededLines else min(neededLines, columns * linesPerColumn)
        val charsShown = if (fits) excerptLength else totalLines * charsPerLine
        return Fit(fits, charsPerLine, linesPerColumn, neededLines, totalLines, charsShown)
    }

    /** 按档位推算卡面高（格）：宽 × 档位高宽比。 */
    private fun cardHeight(width: Float, ratio: CardRatio): Float = when (ratio) {
        CardRatio.Square1x1 -> width * RATIO_SQUARE_HEIGHT
        CardRatio.Portrait4x5 -> width * RATIO_4_5_HEIGHT
        CardRatio.Portrait9x16 -> width * RATIO_9_16_HEIGHT
    }

    /** 按档位定正文栏数：方卡双栏，竖卡单栏。 */
    private fun columnsOf(ratio: CardRatio): Int = when (ratio) {
        CardRatio.Square1x1 -> COLUMNS_SQUARE
        CardRatio.Portrait4x5, CardRatio.Portrait9x16 -> COLUMNS_PORTRAIT
    }

    /** 出处占行数：空出处 0 行；否则按出处字身宽折算每行字数后向上取整。 */
    private fun attributionLineCount(
        attribution: String,
        innerWidth: Float,
        spec: ExcerptCardSpec,
    ): Int {
        if (attribution.isEmpty()) return 0
        val charCell = ATTRIBUTION_FONT_RATIO * CJK_CHAR_CELLS
        val charsPerLine = floor(innerWidth / charCell).toInt().coerceAtLeast(1)
        return ceil(attribution.length.toFloat() / charsPerLine).toInt()
    }

    /** 出处单行高（格）：出处字号 = 基准 × 出处比例，再乘行距系数。 */
    private fun attributionLineHeight(spec: ExcerptCardSpec): Float =
        (spec.baseFontSizePx * ATTRIBUTION_FONT_RATIO / REF_BODY_FONT_SIZE_PX) * spec.lineSpacingRatio

    /** 落款实际行数：空落款 0 行；非空按一行摘要计（带高仍为固定值）。 */
    private fun signoffLineCount(spec: ExcerptCardSpec): Int =
        if (spec.content.signoff.isBlank()) 0 else 1

    /** 汇总三段带几何为不可变布局决策；y 自卡片顶边起算，自上而下：正文 → 出处 → 落款。 */
    private fun buildLayout(
        spec: ExcerptCardSpec,
        ratio: CardRatio,
        cardHeight: Float,
        bodyHeight: Float,
        columns: Int,
        attributionLines: Int,
        attributionHeight: Float,
        scale: Float,
        body: Fit,
        truncated: Boolean,
    ): ExcerptCardLayoutSnapshot {
        val bodyTop = spec.marginCells
        val bodyRegion = BodyRegion(
            topCells = bodyTop,
            heightCells = bodyHeight,
            columns = columns,
            charsPerLine = body.charsPerLine,
            linesPerColumn = body.linesPerColumn,
            totalLines = body.totalLines,
            charsShown = body.charsShown,
        )
        val attributionTop = bodyTop + bodyHeight + SECTION_GAP_CELLS
        val attributionRegion = CardRegion(attributionTop, attributionHeight, attributionLines)
        val signoffTop = attributionTop + attributionHeight + SECTION_GAP_CELLS
        val signoffRegion = CardRegion(signoffTop, SIGNOFF_BAND_HEIGHT_CELLS, signoffLineCount(spec))
        return ExcerptCardLayoutSnapshot(
            ratio = ratio,
            mode = spec.mode,
            cardWidthCells = spec.cardWidthCells,
            cardHeightCells = cardHeight,
            marginCells = spec.marginCells,
            fontScale = scale,
            body = bodyRegion,
            attribution = attributionRegion,
            signoff = signoffRegion,
            truncated = truncated,
        )
    }
}

/** 分享卡宽高比档位（宽:高）；档位决定卡面高推算系数与正文栏数。 */
enum class CardRatio {
    /** 1:1 方卡：社交平台方图档，正文双栏。 */
    Square1x1,
    /** 4:5 竖卡：竖版图文流常用档，正文单栏。 */
    Portrait4x5,
    /** 9:16 全屏竖卡：故事 / 全屏海报档，正文单栏。 */
    Portrait9x16,
}

/** 书写方向：横排逐行；竖排逐列，列序（右起 / 左起）归接线层。 */
enum class WritingMode {
    /** 横排：行沿水平方向排布。 */
    Horizontal,
    /** 竖排：列沿竖直方向排布，本件只出列数与列高，不出列坐标。 */
    Vertical,
}

/**
 * 摘录卡片内容（不可变纯数据；判定函数只读它）。
 * @param excerpt 原文摘录；空白折叠后无有效字符走数据不足分支。
 * @param attribution 出处（书名 / 章节 / 作者）；空白时出处区高度为 0。
 * @param signoff 落款（批注或署名）；落款区为固定带高，不随字数伸缩。
 */
data class ExcerptContent(
    val excerpt: String,
    val attribution: String,
    val signoff: String,
)

/**
 * 摘录卡排版规格（不可变纯数据；判定函数只读它）。
 * @param content 摘录 / 出处 / 落款三段文本。
 * @param ratio 宽高比档位；`null` 表示档位未知，走数据不足分支。
 * @param mode 书写方向（横排 / 竖排）。
 * @param cardWidthCells 卡面总宽（格）；非正数属非法几何。
 * @param marginCells 四周留白（格）；双边留白超过卡面短边走数据不足分支。
 * @param baseFontSizePx 正文字号基准（px）；非正数属非法几何。
 * @param minFontSizePx 正文字号可读下限（px）；须小于基准，否则下限越界。
 * @param lineSpacingRatio 行距系数（1.0 = 单倍字身高）；非正数属规格非法。
 */
data class ExcerptCardSpec(
    val content: ExcerptContent,
    val ratio: CardRatio?,
    val mode: WritingMode,
    val cardWidthCells: Float,
    val marginCells: Float,
    val baseFontSizePx: Float,
    val minFontSizePx: Float,
    val lineSpacingRatio: Float,
)

/**
 * 卡面分段区域（不可变纯几何；`topCells` 自卡片顶边起算，单位格）。
 * @param topCells 区域顶边距卡片顶边的格数。
 * @param heightCells 区域纵向占格；落款区固定，出处区随字数增长。
 * @param lineCount 区域内实际行数；空文本记 0。
 */
data class CardRegion(
    val topCells: Float,
    val heightCells: Float,
    val lineCount: Int,
)

/**
 * 正文区几何与分栏决策（不可变）。
 * @param topCells 正文区顶边距卡片顶边的格数。
 * @param heightCells 正文区纵向占格（已扣出处 / 落款带与段间距）。
 * @param columns 栏数（1:1 双栏，其余单栏；竖排下为纵列数）。
 * @param charsPerLine 每栏每行可容字数（按当前缩放档字身宽折算）。
 * @param linesPerColumn 每栏可容纳整行数。
 * @param totalLines 实际排布整行数（截断后 ≤ 栏容量）。
 * @param charsShown 实际排入摘录字符数（整行整行计入，不留半行）。
 */
data class BodyRegion(
    val topCells: Float,
    val heightCells: Float,
    val columns: Int,
    val charsPerLine: Int,
    val linesPerColumn: Int,
    val totalLines: Int,
    val charsShown: Int,
)

/**
 * 摘录卡排版布局决策（不可变纯数据；四态结果的载荷）。
 * 视觉样式不在本件：底纹、墨色、字距、栏间距、装饰金点由后置皮肤 / 接线层按档位取值。
 * @param ratio 落定的宽高比档位。
 * @param mode 书写方向。
 * @param cardWidthCells 卡面总宽（格）。
 * @param cardHeightCells 卡面总高（格，按档位从宽推算）。
 * @param marginCells 四周留白（格）。
 * @param fontScale 正文实际字号相对基准的缩放比（1.0 = 基准档）。
 * @param body 正文区几何与分栏决策。
 * @param attribution 出处区几何。
 * @param signoff 落款区几何（固定带高）。
 * @param truncated 是否发生整行截断；`true` 时 [BodyRegion.charsShown] 小于摘录全长。
 */
data class ExcerptCardLayoutSnapshot(
    val ratio: CardRatio,
    val mode: WritingMode,
    val cardWidthCells: Float,
    val cardHeightCells: Float,
    val marginCells: Float,
    val fontScale: Float,
    val body: BodyRegion,
    val attribution: CardRegion,
    val signoff: CardRegion,
    val truncated: Boolean,
)

/**
 * 摘录卡排版决策封闭结果：自然容纳 / 缩字号容纳 / 下限仍超截断 / 数据不足 四态互斥，禁 `null`。
 * 视觉样式与导出不在本件：截断后的省略号、卡面绘制与 PNG 落盘归接线层另单。
 */
sealed class ExcerptCardLayoutResult {

    /**
     * 自然容纳：基准字号下正文即可排入，未缩档、未截断。
     * @param layout 落定的布局决策。
     * @param scale 实际字号缩放比（恒为 1.0）。
     */
    data class Laid(
        val layout: ExcerptCardLayoutSnapshot,
        val scale: Float,
    ) : ExcerptCardLayoutResult()

    /**
     * 缩字号后容纳：基准档溢出，逐档缩字号至 [to] 后可容；可读性仍在上限以内。
     * @param layout 落定的布局决策（字号按 [to] 缩放）。
     * @param from 缩放前基准比（恒为 1.0）。
     * @param to 实际落定缩放比（< 1.0，≥ 字号下限比）。
     * @param reason 缩档成因与涉及档位（中文短句，可直接展示核对）。
     */
    data class Scaled(
        val layout: ExcerptCardLayoutSnapshot,
        val from: Float,
        val to: Float,
        val reason: String,
    ) : ExcerptCardLayoutResult()

    /**
     * 下限仍超截断：字号已缩至可读下限仍超正文区，按整行截断；不留半行裁切，余文须
     * 上层分段成卡。本态不得被解释为「全文已排入」。
     * @param layout 截断后的布局决策（[ExcerptCardLayout.truncated] 为 `true`）。
     * @param reason 截断成因与已展示字数（中文短句，含数值与处置方向）。
     */
    data class Clamped(
        val layout: ExcerptCardLayoutSnapshot,
        val reason: String,
    ) : ExcerptCardLayoutResult()

    /**
     * 数据不足 / 规格非法：摘录空、宽高比未知、留白超短边、摘录超上限、字号下限越界、
     * 行距非正等；上层须先补数据再排，不得猜默认位置兜底。
     */
    data class InsufficientData(
        val reason: String,
    ) : ExcerptCardLayoutResult()
}
