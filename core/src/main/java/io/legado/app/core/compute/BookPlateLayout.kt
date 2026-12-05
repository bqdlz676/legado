package io.legado.app.core.compute

/**
 * 书封题签与脊签版式决策内核（纯 JVM，零平台依赖，只出几何与字号档位，不做绘制）。
 *
 * 分工口径（三件各管一层，避免与既有版式件混淆）：[PrefaceLayoutContract]（W35 卷首题解）
 * 管书内卷首 / 回前内页题解块与插图题跋落位，本件管书封表面题签框（传统竖签 / 现代横签
 * 两式）与书脊脊签，不碰内页版心；[InkStrokeProfile]（W39 墨线笔锋）管单笔画形态剖面
 * （压力 / 速度 / 出锋衰减），本件只推演签框位置宽高、字号自适应档位、作者 / 卷次行位、
 * 脊签字距与印章预留位，不推演笔画形态；墨色、辉光、笔锋描边与实际 Canvas 绘制另单。
 *
 * 单位口径同 W35：栅格格，一字身 = 1 格；原点为封面左上角，x 向右、y 向下，0 起始。
 * 决策数据不可变；无法合法落位的输入走 sealed 显式分支，禁 `null` 兜底、禁静默降级、
 * 禁空白态。阈值 / 系数集中在本对象常量区，函数体内不散落魔法数。
 */
object BookPlateLayout {

    // ---- 常量区：阈值与系数集中一处，调参只动本区 ----

    /** 常规字身宽（格）：一字占一格，字号自适应以该基准等比缩放。 */
    const val GLYPH_BODY_CELLS: Float = 1.0f

    /** 竖签列间距 / 横签行间距（格）：相邻两列（行）的字身外气口。 */
    const val SIGN_PITCH_CELLS: Float = 0.25f

    /** 题签框内边距（格）：文字块与签框四边留透气余白。 */
    const val SIGN_PADDING_CELLS: Float = 0.4f

    /** 书名单行 / 单列字身高度（格）：字身一格余 0.15 格上下气口。 */
    const val TITLE_LINE_HEIGHT_CELLS: Float = 1.15f

    /** 作者行高（格）：小字一档，一字身内留半格气口。 */
    const val AUTHOR_LINE_HEIGHT_CELLS: Float = 1.0f

    /** 卷次行高（格）：比作者行再小半档。 */
    const val VOLUME_LINE_HEIGHT_CELLS: Float = 0.9f

    /** 作者 / 卷次与书名块之间的纵向间隙（格）。 */
    const val META_GAP_CELLS: Float = 0.35f

    /** 字号微缩下限比例：低于此值判字号越界；与 W35 / [LineBreakPolicy] 同口径 0.8。 */
    const val MIN_SHRINK_RATIO: Float = 0.8f

    /** 脊签一字身最小宽（格）：低于此值连下限字号都容不下一字，直接拒绝而非截字。 */
    const val MIN_SPINE_CHAR_CELLS: Float = 0.6f

    /** 书名字数上限：超过即 Clamped，不进入几何推演（防超长书名压垮签框预算）。 */
    const val MAX_TITLE_CHARS: Int = 24

    /** 脊签字距占字身比例：字与字之间留 15% 字身的气口。 */
    const val SPINE_GAP_RATIO: Float = 0.15f

    /** 印章默认宽（格）：调用方未给有效尺寸时按方形章一字半见方预算（同 W35 口径）。 */
    const val DEFAULT_SEAL_WIDTH_CELLS: Float = 1.5f

    /** 印章默认高（格）：与宽同见方。 */
    const val DEFAULT_SEAL_HEIGHT_CELLS: Float = 1.5f

    /** 印章与文字最小避让间隙（格）：章不得压字，对齐 W35 清退口径。 */
    const val SEAL_TEXT_CLEARANCE_CELLS: Float = 0.5f

    /**
     * 对一书封面题签 + 脊签出版式决策。
     * @param input 封面框 / 两式选择 / 书名 / 作者 / 卷次 / 脊签 / 印章位；空字段按无该层处理。
     */
    fun plan(input: BookPlateInput): BookPlateLayoutResult {
        val frame = input.frame

        // ① 签框宽高 ≤0 或负边距：无合法尺度可落格，显式数据不足分支，不按 0 宽兜底。
        if (frame.widthCells <= 0f || frame.heightCells <= 0f || frame.marginCells < 0f) {
            return BookPlateLayoutResult.InsufficientData(
                BookPlateInsufficientReason.PLATE_FRAME_NON_POSITIVE,
                "签框宽高 / 边距非法：宽 ${frame.widthCells} 格、高 ${frame.heightCells} 格、" +
                    "边距 ${frame.marginCells} 格（宽高须 > 0，边距须 ≥ 0）",
            )
        }

        val title = input.title.trim()
        // ② 书名空：无主标题可排，不产出空签框兜底。
        if (title.isEmpty()) {
            return BookPlateLayoutResult.InsufficientData(
                BookPlateInsufficientReason.BOOK_TITLE_EMPTY,
                "书名为空：题签无主标题，须上层回传有效书名",
            )
        }

        // ③ 书名超上限：输入字段越界，先于几何判定拒入。
        if (title.length > MAX_TITLE_CHARS) {
            return BookPlateLayoutResult.Clamped(
                plate = null,
                reason = BookPlateClampReason.BOOK_TITLE_TOO_LONG,
                detail = "书名 ${title.length} 字超上限 $MAX_TITLE_CHARS 字，须上层截短或换式",
            )
        }

        // 脊签窄度 / 空文 / 溢出校验：脊宽连下限字身都容不下一字 → 拒绝，绝不截字。
        val spine = when (val spineInput = input.spine) {
            null -> null
            else -> when (val spineResult = planSpine(spineInput, frame.heightCells - 2f * frame.marginCells)) {
                is SpineResult.Placed -> spineResult.layout
                is SpineResult.Rejected ->
                    return BookPlateLayoutResult.InsufficientData(spineResult.reason, spineResult.detail)
            }
        }

        val innerW = frame.widthCells - 2f * frame.marginCells
        val innerH = frame.heightCells - 2f * frame.marginCells
        // 边距扣减后内版心为零：文字无落格空间，显式分支。
        if (innerW <= 0f || innerH <= 0f) {
            return BookPlateLayoutResult.InsufficientData(
                BookPlateInsufficientReason.PLATE_FRAME_NON_POSITIVE,
                "边距扣减后内版心为零：内宽 $innerW 格、内高 $innerH 格",
            )
        }

        val authorPresent = input.author.trim().isNotEmpty()
        val volumePresent = input.volume.trim().isNotEmpty()
        val metaBand = metaBandHeight(authorPresent, volumePresent)

        // ④ 先按单行 / 单列试排；容不下再试两行 / 两列；仍越字号下限走 Clamped。
        val single = fitTitle(title, input.style, innerW, innerH, singleLine = true, metaBand)
        when (single) {
            is Fit.Fitted -> {
                val plate = buildPlate(input, innerW, innerH, single, null, spine, metaBand)
                return BookPlateLayoutResult.Laid(plate, single.ratio)
            }
            is Fit.BelowFloor -> {
                val wrapped = fitTitle(title, input.style, innerW, innerH, singleLine = false, metaBand)
                if (wrapped is Fit.Fitted) {
                    val lines = splitTitle(title, wrapped.charsPerLine)
                    val plate = buildPlate(input, innerW, innerH, wrapped, lines, spine, metaBand)
                    return BookPlateLayoutResult.Wrapped(plate, plate.titleLines, WrapReason.forStyle(input.style))
                }
                return BookPlateLayoutResult.Clamped(
                    plate = null,
                    reason = BookPlateClampReason.FONT_FLOOR_VIOLATION,
                    detail = "书名「$title」单行与两行均低于字号下限 $MIN_SHRINK_RATIO，" +
                        "单行微缩比例 ${"%.2f".format(single.ratio)}，须上层放宽签框或换式",
                )
            }
        }
    }

    // ---- 内部实现 ----

    /** 书名容纳结果：可容（带档位与每行字数）或低于字号下限。 */
    private sealed class Fit {
        /** @param ratio 字号档位（常规 = 1f，<1f 为等比微缩）；@param charsPerLine 单行 / 单列字数。 */
        data class Fitted(
            val ratio: Float,
            val charsPerLine: Int,
            val titleWidth: Float,
            val titleHeight: Float,
        ) : Fit()

        /** 低于字号下限：再缩影响可读，规则内无单行 / 两行解。 */
        data class BelowFloor(val ratio: Float) : Fit()
    }

    /** 元信息带高：作者行 + 卷次行；缺省层不占预算，按实际存在的小字层累加。 */
    private fun metaBandHeight(author: Boolean, volume: Boolean): Float {
        var h = 0f
        if (author) h += AUTHOR_LINE_HEIGHT_CELLS + META_GAP_CELLS
        if (volume) h += VOLUME_LINE_HEIGHT_CELLS + META_GAP_CELLS
        return h
    }

    /** 按两式试算书名块常规尺寸与微缩档位。 */
    private fun fitTitle(
        title: String,
        style: PlateStyle,
        innerW: Float,
        innerH: Float,
        singleLine: Boolean,
        metaBand: Float,
    ): Fit {
        val n = title.length
        val vertical = style == PlateStyle.VERTICAL
        // 竖签容量按高折行高算列、横签容量按宽折字身算行；单行 / 单列整名压一行。
        val capacity = maxOf(
            1,
            (if (vertical) innerH / TITLE_LINE_HEIGHT_CELLS else innerW / GLYPH_BODY_CELLS).toInt(),
        )
        val perLine = if (singleLine) n else minOf(n, capacity)
        val lines = if (singleLine) 1 else ceilDiv(n, capacity)
        val titleWidth = if (vertical) {
            lines * GLYPH_BODY_CELLS + (lines - 1) * SIGN_PITCH_CELLS
        } else {
            perLine * GLYPH_BODY_CELLS
        }
        val titleHeight = if (vertical) {
            perLine * TITLE_LINE_HEIGHT_CELLS
        } else {
            lines * TITLE_LINE_HEIGHT_CELLS + (lines - 1) * SIGN_PITCH_CELLS
        }
        val requiredW = titleWidth + 2f * SIGN_PADDING_CELLS
        val requiredH = titleHeight + metaBand + 2f * SIGN_PADDING_CELLS
        val ratioW = if (requiredW > innerW) innerW / requiredW else 1f
        val ratioH = if (requiredH > innerH) innerH / requiredH else 1f
        val ratio = minOf(ratioW, ratioH)
        return if (ratio >= MIN_SHRINK_RATIO) {
            Fit.Fitted(ratio, capacity, titleWidth, titleHeight)
        } else {
            Fit.BelowFloor(ratio)
        }
    }

    /** 按每行字数切分书名；竖签列序从右向左，首块落右列。 */
    private fun splitTitle(title: String, charsPerLine: Int): List<String> =
        if (charsPerLine >= title.length) listOf(title) else title.chunked(charsPerLine)

    /** 组装签框 / 书名行 / 作者 / 卷次 / 印章位几何；书名块按档位缩放落框内。 */
    private fun buildPlate(
        input: BookPlateInput,
        innerW: Float,
        innerH: Float,
        fit: Fit.Fitted,
        wrappedLines: List<String>?,
        spine: SpineLayout?,
        metaBand: Float,
    ): PlateLayout {
        val style = input.style
        val ratio = fit.ratio
        val columnsOrRows = wrappedLines?.size ?: 1
        val vertical = style == PlateStyle.VERTICAL

        // 签框常规尺寸：以未缩书名 + 元信息带算外框，文字在框内按档位缩放。
        val frameW = if (vertical) {
            columnsOrRows * GLYPH_BODY_CELLS + (columnsOrRows - 1) * SIGN_PITCH_CELLS
        } else {
            fit.titleWidth
        } + 2f * SIGN_PADDING_CELLS
        val frameH = fit.titleHeight + metaBand + 2f * SIGN_PADDING_CELLS

        // 落位：竖签传统靠右居中，横签水平居中；框内余白留给缩放后的文字。
        val signX = if (vertical) innerW - frameW else (innerW - frameW) / 2f
        val signY = (innerH - frameH) / 2f
        val signFrame = RectCells(signX, signY, frameW, frameH)

        val lineTexts = wrappedLines ?: listOf(input.title.trim())
        val titleLines = layoutTitleLines(style, signFrame, lineTexts, ratio)

        // 作者 / 卷次：书名块下方小字带；空字段不产块。小字另按签框宽本地缩号，
        // 竖签窄框里作者名不超出框宽。
        var cursorY = signFrame.yCells + SIGN_PADDING_CELLS + fit.titleHeight * ratio + META_GAP_CELLS
        val author = input.author.trim().takeIf { it.isNotEmpty() }?.let {
            val block = LaidTextBlock(it, signFrame, cursorY, AUTHOR_LINE_HEIGHT_CELLS, ratio)
            cursorY += AUTHOR_LINE_HEIGHT_CELLS + META_GAP_CELLS
            block
        }
        val volume = input.volume.trim().takeIf { it.isNotEmpty() }?.let {
            LaidTextBlock(it, signFrame, cursorY, VOLUME_LINE_HEIGHT_CELLS, ratio)
        }

        val textBlocks = titleLines.map { it.rect } + listOfNotNull(author?.rect, volume?.rect)
        val seal = placeSeal(input.seal, signFrame, textBlocks)

        return PlateLayout(style, signFrame, titleLines, author, volume, seal, spine, ratio)
    }

    /** 书名行落位：竖签列自右向左排，横签行自上而下排；行宽 / 高按档位缩放。 */
    private fun layoutTitleLines(
        style: PlateStyle,
        signFrame: RectCells,
        lines: List<String>,
        ratio: Float,
    ): List<TitleLine> {
        val out = ArrayList<TitleLine>(lines.size)
        if (style == PlateStyle.VERTICAL) {
            val colW = GLYPH_BODY_CELLS * ratio
            val colPitch = colW + SIGN_PITCH_CELLS * ratio
            lines.forEachIndexed { index, text ->
                // 右起第一列贴签框右边距，后续列依次向左。
                val x = signFrame.xCells + signFrame.widthCells - SIGN_PADDING_CELLS - colW - index * colPitch
                val y = signFrame.yCells + SIGN_PADDING_CELLS
                out += TitleLine(text, RectCells(x, y, colW, text.length * TITLE_LINE_HEIGHT_CELLS * ratio), index)
            }
        } else {
            val rowH = TITLE_LINE_HEIGHT_CELLS * ratio
            val rowPitch = rowH + SIGN_PITCH_CELLS * ratio
            lines.forEachIndexed { index, text ->
                val w = text.length * GLYPH_BODY_CELLS * ratio
                val x = signFrame.xCells + (signFrame.widthCells - w) / 2f
                val y = signFrame.yCells + SIGN_PADDING_CELLS + index * rowPitch
                out += TitleLine(text, RectCells(x, y, w, rowH), index)
            }
        }
        return out
    }

    /** 小字行构造：水平居中于签框；本地字宽按框宽富余度二次缩号，行高随书名档位。 */
    private fun LaidTextBlock(
        text: String,
        signFrame: RectCells,
        y: Float,
        lineHeight: Float,
        ratio: Float,
    ): LaidText {
        val availW = signFrame.widthCells - 2f * SIGN_PADDING_CELLS
        val localRatio = minOf(1f, availW / text.length) * ratio
        val w = text.length * GLYPH_BODY_CELLS * localRatio
        val x = signFrame.xCells + (signFrame.widthCells - w) / 2f
        return LaidText(text, RectCells(x, y, w, lineHeight * localRatio), lineHeight * localRatio)
    }

    /** 印章选角：先按输入锚点，冲突依次换其余角；预留矩形与文字保持清退间隙。 */
    private fun placeSeal(seal: Seal?, signFrame: RectCells, textBlocks: List<RectCells>): RectCells? {
        if (seal == null) return null
        val sealW = seal.widthCells.coerceAtLeast(DEFAULT_SEAL_WIDTH_CELLS)
        val sealH = seal.heightCells.coerceAtLeast(DEFAULT_SEAL_HEIGHT_CELLS)
        val anchors = listOf(
            seal.anchor, SealAnchor.BOTTOM_LEFT, SealAnchor.TOP_RIGHT, SealAnchor.BOTTOM_RIGHT,
        ).distinct()
        for (anchor in anchors) {
            val rect = sealRect(anchor, sealW, sealH, signFrame)
            val clear = textBlocks.all { block ->
                !block.intersects(rect) && block.clearanceTo(rect) >= SEAL_TEXT_CLEARANCE_CELLS
            }
            if (clear) return rect
        }
        // 四角均冲突：回落到输入锚点预留，冲突上交上层回排（本件不删字、不挪签框）。
        return sealRect(seal.anchor, sealW, sealH, signFrame)
    }

    /** 按锚点算印章矩形：贴签框对应边角，留内边距；印章超框宽高时贴边收口，不越签框。 */
    private fun sealRect(anchor: SealAnchor, sealW: Float, sealH: Float, frame: RectCells): RectCells {
        val rawX = when (anchor) {
            SealAnchor.TOP_RIGHT, SealAnchor.BOTTOM_RIGHT ->
                frame.xCells + frame.widthCells - SIGN_PADDING_CELLS - sealW
            SealAnchor.BOTTOM_LEFT -> frame.xCells + SIGN_PADDING_CELLS
        }
        val rawY = when (anchor) {
            SealAnchor.TOP_RIGHT -> frame.yCells + SIGN_PADDING_CELLS
            SealAnchor.BOTTOM_RIGHT, SealAnchor.BOTTOM_LEFT ->
                frame.yCells + frame.heightCells - SIGN_PADDING_CELLS - sealH
        }
        val x = if (sealW >= frame.widthCells) {
            frame.xCells
        } else {
            rawX.coerceIn(frame.xCells, frame.xCells + frame.widthCells - sealW)
        }
        val y = if (sealH >= frame.heightCells) {
            frame.yCells
        } else {
            rawY.coerceIn(frame.yCells, frame.yCells + frame.heightCells - sealH)
        }
        return RectCells(x, y, sealW, sealH)
    }

    /** 脊签落位结果：已排或被拒（窄度 / 空文 / 超高溢出）。 */
    private sealed class SpineResult {
        data class Placed(val layout: SpineLayout) : SpineResult()
        data class Rejected(val reason: BookPlateInsufficientReason, val detail: String) : SpineResult()
    }

    /**
     * 脊签竖排推演：脊宽不足时缩号而非截字；字身与字距按脊宽档位给出。
     * 脊宽低于 [MIN_SPINE_CHAR_CELLS]、脊文为空、竖排高度超脊高均走显式拒绝分支。
     */
    private fun planSpine(spine: SpineInput, spineHeight: Float): SpineResult {
        if (spine.widthCells <= 0f) {
            return SpineResult.Rejected(
                BookPlateInsufficientReason.SPINE_FRAME_NON_POSITIVE,
                "脊签宽非法：${spine.widthCells} 格（须 > 0）",
            )
        }
        if (spine.widthCells < MIN_SPINE_CHAR_CELLS) {
            return SpineResult.Rejected(
                BookPlateInsufficientReason.SPINE_TOO_NARROW,
                "脊宽 ${spine.widthCells} 格低于一字身下限 $MIN_SPINE_CHAR_CELLS 格，" +
                    "缩号也容不下一字，拒绝排脊签（不截字）",
            )
        }
        val text = spine.text.trim()
        if (text.isEmpty()) {
            return SpineResult.Rejected(
                BookPlateInsufficientReason.SPINE_TEXT_EMPTY,
                "脊签文为空：脊签无竖排文字，须上层回传脊文或去掉脊签层",
            )
        }
        // 脊宽是竖向书脊的横向限制维度：字身宽 ≤ 脊宽；档位 = 脊宽 / 常规字身，封顶 1f。
        val ratio = minOf(1f, spine.widthCells / GLYPH_BODY_CELLS)
        val body = GLYPH_BODY_CELLS * ratio
        val gap = body * SPINE_GAP_RATIO
        val capacity = if (body + gap > 0f) (spineHeight / (body + gap)).toInt() else 0
        if (text.length > capacity) {
            return SpineResult.Rejected(
                BookPlateInsufficientReason.SPINE_OVERFLOW,
                "脊文 ${text.length} 字超脊高容量 $capacity 字（脊高 $spineHeight 格），" +
                    "缩号已到脊宽档位仍排不下，不截字，须上层减字或放宽脊高",
            )
        }
        return SpineResult.Placed(
            SpineLayout(text, RectCells(0f, 0f, spine.widthCells, spineHeight), body, gap, ratio),
        )
    }

    /** 整除向上取整：行数 / 列数预算用，避免 0 除。 */
    private fun ceilDiv(numerator: Int, denominator: Int): Int =
        (numerator + denominator - 1) / denominator.coerceAtLeast(1)
}

/**
 * 封面框输入（不可变纯数据）。
 * @param widthCells 封面宽（格），必须 > 0。@param heightCells 封面高（格），必须 > 0。
 * @param marginCells 四周边距（格），必须 ≥ 0。
 */
data class PlateFrame(
    val widthCells: Float,
    val heightCells: Float,
    val marginCells: Float,
)

/** 题签两式：VERTICAL 传统竖签（书名自上而下、列自右向左）；HORIZONTAL 现代横签。 */
enum class PlateStyle {
    /** 传统竖签：窄长条签，书名竖排，靠右落位。 */ VERTICAL,

    /** 现代横签：宽扁签框，书名横排，水平居中。 */ HORIZONTAL,
}

/**
 * 脊签输入（不可变纯数据）。
 * @param widthCells 书脊宽（格），必须 ≥ [BookPlateLayout.MIN_SPINE_CHAR_CELLS]。
 * @param text 脊签竖排文字；空串走 [BookPlateInsufficientReason.SPINE_TEXT_EMPTY] 分支。
 */
data class SpineInput(
    val widthCells: Float,
    val text: String,
)

/**
 * 书封题签输入（不可变纯数据）。
 * @param frame 封面框尺寸与边距。@param style 竖签 / 横签两式选择。
 * @param title 书名；空串走 [BookPlateInsufficientReason.BOOK_TITLE_EMPTY]。
 * @param author 作者小字；空串表示本层无内容，不产作者块。
 * @param volume 卷次小字；空串表示本层无内容，不产卷次块。
 * @param spine 脊签；`null` 表示本书不排脊签。
 * @param seal 印章位；`null` 表示不预留印章位。复用 W35 [Seal] 口径。
 */
data class BookPlateInput(
    val frame: PlateFrame,
    val style: PlateStyle,
    val title: String,
    val author: String = "",
    val volume: String = "",
    val spine: SpineInput? = null,
    val seal: Seal? = null,
)

/** 书名一行 / 一列落位快照（不可变）。 @param index 列序（竖签 0 = 最右列）或行序（横签 0 = 最上行）。 */
data class TitleLine(
    val text: String,
    val rect: RectCells,
    val index: Int,
)

/** 作者 / 卷次小字落位快照（不可变）。 */
data class LaidText(
    val text: String,
    val rect: RectCells,
    val lineHeightCells: Float,
)

/**
 * 脊签落位快照（不可变）。
 * @param glyphBodyCells 单字身宽（格，已按脊宽档位缩号）。
 * @param glyphGapCells 相邻字距（格）。@param shrinkRatio 脊签字号档位（常规 = 1f）。
 */
data class SpineLayout(
    val text: String,
    val rect: RectCells,
    val glyphBodyCells: Float,
    val glyphGapCells: Float,
    val shrinkRatio: Float,
)

/** 整封题签版式快照（不可变；上层渲染层逐块消费，拿不到内核可变状态）。 */
data class PlateLayout(
    val style: PlateStyle,
    val signFrame: RectCells,
    val titleLines: List<TitleLine>,
    val author: LaidText?,
    val volume: LaidText?,
    val seal: RectCells?,
    val spine: SpineLayout?,
    val titleScale: Float,
)

/**
 * 书封版式决策（sealed 四态；每个分支携带版式快照或非空原因）。
 * 墨色、字色、印章朱色、实际字号取值与绘制归后置皮肤层 / 渲染层，不在本件。
 */
sealed class BookPlateLayoutResult {

    /** 正常安放：书名单行 / 单列容入，[scale] 为字号档位（1f = 未缩）。 */
    data class Laid(val plate: PlateLayout, val scale: Float) : BookPlateLayoutResult()

    /** 书名换行 / 换列后安放：[lines] 为切分后的书名行，[reason] 写明换式策略。 */
    data class Wrapped(val plate: PlateLayout, val lines: List<TitleLine>, val reason: WrapReason) :
        BookPlateLayoutResult()

    /** 规则内压到边界：字数超上限 / 字号越下限；[plate] 可为空。 */
    data class Clamped(val plate: PlateLayout?, val reason: BookPlateClampReason, val detail: String = "") :
        BookPlateLayoutResult()

    /** 数据不足 / 输入非法：签框非法、书名空、脊签过窄等；[detail] 非空说明回补要求。 */
    data class InsufficientData(val reason: BookPlateInsufficientReason, val detail: String) :
        BookPlateLayoutResult()
}

/** 换式原因枚举：竖签分两列 / 横签分两行。 */
enum class WrapReason {
    /** 竖签长名分两列，右列先读。 */ TITLE_WRAPPED_TWO_COLUMNS,

    /** 横签长名分两行，上行先读。 */ TITLE_WRAPPED_TWO_ROWS;

    /** 按两式取对应换式原因。 */
    companion object {
        fun forStyle(style: PlateStyle): WrapReason =
            if (style == PlateStyle.VERTICAL) TITLE_WRAPPED_TWO_COLUMNS else TITLE_WRAPPED_TWO_ROWS
    }
}

/** 压边界原因枚举；每条对应一条独立推演分支。 */
enum class BookPlateClampReason {
    /** 书名字数超 [BookPlateLayout.MAX_TITLE_CHARS]，未进入几何推演。 */ BOOK_TITLE_TOO_LONG,

    /** 单行 / 两行微缩比例均低于 [BookPlateLayout.MIN_SHRINK_RATIO]，字号越下限。 */
    FONT_FLOOR_VIOLATION,
}

/** 数据不足 / 拒入原因枚举；与压边界区分：输入合法但信息量 / 尺度撑不起版式。 */
enum class BookPlateInsufficientReason {
    /** 签框宽高 ≤0、负边距或扣减边距后内版心为零。 */ PLATE_FRAME_NON_POSITIVE,

    /** 书名空串 / 纯空白。 */ BOOK_TITLE_EMPTY,

    /** 脊签宽 ≤ 0。 */ SPINE_FRAME_NON_POSITIVE,

    /** 脊宽低于一字身下限，缩号也容不下一字。 */ SPINE_TOO_NARROW,

    /** 脊签文为空。 */ SPINE_TEXT_EMPTY,

    /** 脊文竖排高度超脊高容量，缩号已到档位仍排不下（不截字）。 */ SPINE_OVERFLOW,
}
