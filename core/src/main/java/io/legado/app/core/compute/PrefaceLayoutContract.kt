package io.legado.app.core.compute

/**
 * 卷首 / 回前题解与插图题跋的版式决策契约（纯 JVM 内核，零 Android 依赖）。
 *
 * 为什么归 core：题解块（标题 / 副题 / 落款 / 印章位）与插图题跋（图注 / 竖排短句 /
 * 引首章）落在哪格、可用宽多少、印章避不避字、题跋避不避图、题解与正文同页还是
 * 另页 / 跨页，都是给定版心尺寸与文本后的几何与规则判定；本件不触碰平台 `Paint` /
 * `View`、不读皮肤与字号谱系，墨色、字距、行距、实际字号取值整层后置。
 *
 * 〔口径〕单位为栅格格（一字身 = 1 格），与 [LineBreakPolicy] / [VerticalPunctuationPolicy]
 * 同口径；坐标原点为版心左上角，x 向右、y 向下，0 起始。决策数据不可变；无法合法落位
 * 的输入走 sealed 显式分支，禁 `null` 兜底、禁静默降级、禁空白态。阈值集中在本对象
 * 常量区，KDoc 写明依据与适用条件。
 */
object PrefaceLayoutContract {

    /** 标题行高：大号字单行，按两个字身预留上下余白；实际字号归皮肤层。 */
    const val TITLE_LINE_HEIGHT_CELLS: Float = 2f

    /** 副题行高：小字单行，一字身余半格。 */
    const val SUBTITLE_LINE_HEIGHT_CELLS: Float = 1.2f

    /** 落款行高：小字单行，同副题口径。 */
    const val SIGNATURE_LINE_HEIGHT_CELLS: Float = 1.2f

    /** 图注行高：图下小字单行。 */
    const val CAPTION_LINE_HEIGHT_CELLS: Float = 1.2f

    /** 竖排短句单列行高：一字一列，列内字身一字身余半格。 */
    const val VERTICAL_LINE_ROW_CELLS: Float = 1.2f

    /** 相邻题解行纵向间隙：标题与副题、副题与落款之间留半格透气。 */
    const val LINE_GAP_CELLS: Float = 0.5f

    /**
     * 题解块与正文之间的间距。传统卷首题解与正文须有明确分界；该间距计入同页高度
     * 预算，不足即触发另页 / 跨页重排。
     */
    const val PREFACE_BODY_GAP_CELLS: Float = 1.5f

    /**
     * 印章与文字最小避让间隙。引首 / 落款章不得压字；印章矩形与任何文字矩形至少留
     * 半格，相交或间隙不足即判冲突，须换角或交上层回排。
     */
    const val SEAL_TEXT_CLEARANCE_CELLS: Float = 0.5f

    /**
     * 题跋（竖排短句 / 图注）与插图最小避让间隙。题跋为图外附注不得压图，不足即判
     * 题跋避图失败，交上层挪位或回排。
     */
    const val ILLUSTRATION_GAP_CELLS: Float = 0.8f

    /**
     * 几何间隙比较容差：间隙由 `x + w + gap` 一类浮点加法推导，IEEE-754 单精度在
     * 0.8 附近有 ~1e-6 尾差，会把「恰好等于间隙」的贴合误判为不足间隙；比较侧统一
     * 留此容差，位置仍按名义间隙摆放。
     */
    const val GEOMETRY_EPSILON: Float = 1e-4f

    /**
     * 标题 / 图注字号微缩下限比例：实占宽不得低于常规宽 × 此比例；再低影响可读判不可
     * 安放。与 [LineBreakPolicy] 微缩下限同口径（80%），低于 80% 属排版事故。
     */
    const val MIN_SHRINK_RATIO: Float = 0.8f

    /** 印章默认宽：方形章一字半见方，调用方未给尺寸时用此预算。 */
    const val DEFAULT_SEAL_WIDTH_CELLS: Float = 1.5f

    /** 印章默认高：与宽同见方。 */
    const val DEFAULT_SEAL_HEIGHT_CELLS: Float = 1.5f

    /**
     * 对一卷卷首 / 回前内容出版式决策。
     *
     * @param page 版心尺寸与四周边距；版心 0 / 负值、负边距走 [PrefaceLayoutDecision.InsufficientData]。
     * @param preface 题解块输入；`null` 或四层全空视为空题解。
     * @param colophon 插图题跋输入；`null` 表示本卷无插图题跋。
     * @param bodyReservedHeightCells 正文同页预留高度（格），用于同页判定。
     */
    fun plan(
        page: PageBlock,
        preface: PrefaceBlockInput?,
        colophon: PrefaceColophonInput? = null,
        bodyReservedHeightCells: Float = 0f,
    ): PrefaceLayoutDecision {
        // 版心边界：宽 / 高 0 无法落格，负值属字段非法，分别写明原因，不按 0 宽兜底。
        if (page.widthCells <= 0f || page.heightCells <= 0f) {
            val reason = if (page.widthCells < 0f || page.heightCells < 0f) {
                "负版心：宽 ${page.widthCells} 格、高 ${page.heightCells} 格（含负值），字段非法"
            } else {
                "版心为 0：宽 ${page.widthCells} 格、高 ${page.heightCells} 格，块无法落格"
            }
            return PrefaceLayoutDecision.InsufficientData(reason)
        }
        // 负边距会把可用版心算成越界宽度，非法输入显式分支不收容。
        if (page.marginCells < 0f) {
            return PrefaceLayoutDecision.InsufficientData(
                "负边距：边距 ${page.marginCells} 格（< 0），须上层回传非负边距",
            )
        }
        // 正文预留高度负值没有几何意义，不按 0 静默兜底。
        if (bodyReservedHeightCells < 0f) {
            return PrefaceLayoutDecision.InsufficientData(
                "负正文预留高度：$bodyReservedHeightCells 格（< 0），须上层回传非负值",
            )
        }

        val innerWidth = page.widthCells - 2f * page.marginCells
        val innerHeight = page.heightCells - 2f * page.marginCells
        val prefaceBlank = preface == null ||
            preface.title.isBlank() && preface.subtitle.isBlank() &&
            preface.signature.isBlank() && preface.seal == null

        // 空题解：题解与题跋都无有效内容，无块可排，不产出空布局。
        if (prefaceBlank && colophon == null) {
            return PrefaceLayoutDecision.InsufficientData(
                "空题解：标题 / 副题 / 落款 / 印章全空且无插图题跋，无块可排",
            )
        }
        // 插图尺寸缺失：图宽 / 高缺失或非正，几何无法定位题跋，不猜图尺寸。
        if (colophon != null) {
            val w = colophon.illustrationWidthCells
            val h = colophon.illustrationHeightCells
            if (w == null || h == null || w <= 0f || h <= 0f) {
                return PrefaceLayoutDecision.InsufficientData(
                    "插图无尺寸：图宽 $w 格、图高 $h 格（缺失或非正），须上层回传有效尺寸",
                )
            }
        }

        val blocks = mutableListOf<LaidBlock>()
        var cursorY = 0f
        var prefaceBottom = 0f
        var relocated = false
        var relocateReason = ""

        // ---- 题解块竖向堆叠 ----
        if (preface != null && !prefaceBlank) {
            val title = preface.title.trim()
            if (title.isNotEmpty()) {
                val fit = fitOneLine(title, innerWidth, TITLE_LINE_HEIGHT_CELLS, "标题")
                if (fit is FitResult.Unresolvable) {
                    return PrefaceLayoutDecision.Unresolvable(fit.reason)
                }
                val fitted = fit as FitResult.Fitted
                if (fitted.shrinkRatio < 1f) {
                    relocated = true
                    relocateReason = "标题超宽：微缩至 ${pct(fitted.shrinkRatio)} 后容入版心"
                }
                blocks += textBlock(BlockKind.TITLE, title, (innerWidth - fitted.widthCells) / 2f,
                    cursorY, fitted.widthCells, TITLE_LINE_HEIGHT_CELLS, fitted.shrinkRatio)
                cursorY += TITLE_LINE_HEIGHT_CELLS + LINE_GAP_CELLS
            }

            val subtitle = preface.subtitle.trim()
            if (subtitle.isNotEmpty()) {
                val fit = fitOneLine(subtitle, innerWidth, SUBTITLE_LINE_HEIGHT_CELLS, "副题")
                if (fit is FitResult.Unresolvable) {
                    return PrefaceLayoutDecision.Unresolvable(fit.reason)
                }
                val fitted = fit as FitResult.Fitted
                blocks += textBlock(BlockKind.SUBTITLE, subtitle, (innerWidth - fitted.widthCells) / 2f,
                    cursorY, fitted.widthCells, SUBTITLE_LINE_HEIGHT_CELLS, fitted.shrinkRatio)
                cursorY += SUBTITLE_LINE_HEIGHT_CELLS + LINE_GAP_CELLS
            }

            val signature = preface.signature.trim()
            if (signature.isNotEmpty()) {
                val sigWidth = signature.length.toFloat()
                blocks += textBlock(BlockKind.SIGNATURE, signature, innerWidth - sigWidth,
                    cursorY, sigWidth, SIGNATURE_LINE_HEIGHT_CELLS, 1f)
                cursorY += SIGNATURE_LINE_HEIGHT_CELLS
            }
            prefaceBottom = cursorY

            // 印章位：按锚点落角与文字逐块避让；冲突换角，四角均冲突判不可安放。
            if (preface.seal != null) {
                when (val sealPlace = placeSeal(preface.seal, innerWidth, prefaceBottom,
                    blocks.filter { it.kind != BlockKind.SEAL })) {
                    is SealPlaceResult.Placed -> blocks += sealPlace.block
                    is SealPlaceResult.Conflict ->
                        return PrefaceLayoutDecision.Unresolvable(sealPlace.reason)
                }
            }

            // 同页判定：题解高 + 间距 + 正文预留超版心 → 先判跨页，再判另页。
            if (prefaceBottom + PREFACE_BODY_GAP_CELLS + bodyReservedHeightCells > innerHeight) {
                if (prefaceBottom > innerHeight) {
                    // 题解自身超一版心：标题 / 副题留首页，落款及印章落次页，跨页拆分。
                    val splitAt = blocks.indexOfLast { it.kind == BlockKind.SUBTITLE }
                    if (splitAt < 0) {
                        return PrefaceLayoutDecision.Unresolvable(
                            "题解高 $prefaceBottom 格超一版心 $innerHeight 格，且无副题以下块可拆，" +
                                "分页层须接管",
                        )
                    }
                    blocks.forEachIndexed { index, block ->
                        blocks[index] = block.copy(
                            pageIndex = if (index > splitAt) 1 else 0,
                            affinity = PageAffinity.CROSS_PAGE,
                        )
                    }
                    return PrefaceLayoutDecision.Relocated(
                        blocks.toList(),
                        "跨页拆分：题解高 $prefaceBottom 格超一版心 $innerHeight 格，" +
                            "首块留首页，落款及以后落次页",
                    )
                }
                // 题解自身一版心容得下，只是与正文挤同页不够：整块改另页，正文留原页。
                blocks.forEachIndexed { index, block ->
                    blocks[index] = block.copy(affinity = PageAffinity.SEPARATE_PAGE)
                }
                return PrefaceLayoutDecision.Relocated(
                    blocks.toList(),
                    "放不下改另页：题解高 $prefaceBottom 格 + 间距 $PREFACE_BODY_GAP_CELLS 格 + " +
                        "正文预留 $bodyReservedHeightCells 格超过版心 $innerHeight 格，题解整块移另页",
                )
            }
        }

        // ---- 插图题跋 ----
        if (colophon != null) {
            when (val laidColophon = layoutColophon(colophon, innerWidth, innerHeight,
                prefaceBottom, blocks.toList())) {
                is ColophonResult.Placed -> blocks += laidColophon.blocks
                is ColophonResult.Conflict ->
                    return PrefaceLayoutDecision.Unresolvable(laidColophon.reason)
                is ColophonResult.Shortage ->
                    return PrefaceLayoutDecision.InsufficientData(laidColophon.reason)
            }
        }

        return if (relocated) {
            PrefaceLayoutDecision.Relocated(blocks.toList(), relocateReason)
        } else {
            PrefaceLayoutDecision.Laid(blocks.toList())
        }
    }

    // ---- 内部实现 ----

    /** 单行容纳结果：可容（含微缩比例）或不可安放。 */
    private sealed class FitResult {
        /** @param widthCells 微缩后实占宽；[shrinkRatio] 相对常规宽，1f 表示未缩。 */
        data class Fitted(val widthCells: Float, val shrinkRatio: Float) : FitResult()
        data class Unresolvable(val reason: String) : FitResult()
    }

    /** 单行容纳：常规宽 ≤ 可用宽直接容入；超宽按比例微缩，低于 [MIN_SHRINK_RATIO] 判不可安放。 */
    private fun fitOneLine(
        text: String,
        availableWidth: Float,
        lineHeight: Float,
        label: String,
    ): FitResult {
        val regular = text.length.toFloat()
        if (regular <= availableWidth) return FitResult.Fitted(regular, 1f)
        val ratio = availableWidth / regular
        if (ratio >= MIN_SHRINK_RATIO) return FitResult.Fitted(availableWidth, ratio)
        return FitResult.Unresolvable(
            "${label}超宽：常规 $regular 格，可用宽 $availableWidth 格，微缩比例 " +
                "${"%.2f".format(ratio)} 低于下限 $MIN_SHRINK_RATIO，须上层放宽或回排",
        )
    }

    /** 印章落位结果：落位成功（带块）或四角均与文字冲突。 */
    private sealed class SealPlaceResult {
        data class Placed(val block: LaidBlock) : SealPlaceResult()
        data class Conflict(val reason: String) : SealPlaceResult()
    }

    /** 印章选角：先按输入锚点，冲突依次换其余三角；四角都压字才判冲突。 */
    private fun placeSeal(
        seal: Seal,
        innerWidth: Float,
        stackBottom: Float,
        textBlocks: List<LaidBlock>,
    ): SealPlaceResult {
        val sealW = seal.widthCells.coerceAtLeast(DEFAULT_SEAL_WIDTH_CELLS)
        val sealH = seal.heightCells.coerceAtLeast(DEFAULT_SEAL_HEIGHT_CELLS)
        val anchors = listOf(seal.anchor, SealAnchor.TOP_RIGHT, SealAnchor.BOTTOM_RIGHT,
            SealAnchor.BOTTOM_LEFT).distinct()
        for (anchor in anchors) {
            val rect = sealRect(anchor, sealW, sealH, innerWidth, stackBottom)
            val clear = textBlocks.all { block ->
                !block.rect.intersects(rect) &&
                    block.rect.clearanceTo(rect) >= SEAL_TEXT_CLEARANCE_CELLS
            }
            if (clear) {
                return SealPlaceResult.Placed(
                    LaidBlock(BlockKind.SEAL, "", rect, PageAffinity.SAME_PAGE, 1f, 0),
                )
            }
        }
        return SealPlaceResult.Conflict(
            "印章位与文字冲突：印章在四角均与文字相交或间隙不足 $SEAL_TEXT_CLEARANCE_CELLS 格，" +
                "须上层调整印章尺寸或文字排布",
        )
    }

    /** 按锚点算印章矩形：上两角贴版心顶，下两角贴堆叠底部，左右贴版心侧边。 */
    private fun sealRect(
        anchor: SealAnchor,
        sealW: Float,
        sealH: Float,
        innerWidth: Float,
        stackBottom: Float,
    ): RectCells {
        val x = when (anchor) {
            SealAnchor.TOP_RIGHT, SealAnchor.BOTTOM_RIGHT -> innerWidth - sealW
            SealAnchor.BOTTOM_LEFT -> 0f
        }
        val y = when (anchor) {
            SealAnchor.TOP_RIGHT -> 0f
            SealAnchor.BOTTOM_RIGHT, SealAnchor.BOTTOM_LEFT -> stackBottom - sealH
        }
        return RectCells(x, y, sealW, sealH)
    }

    /** 题跋落位结果：落位成功（带块）/ 避图冲突 / 高度数据不足。 */
    private sealed class ColophonResult {
        data class Placed(val blocks: List<LaidBlock>) : ColophonResult()
        data class Conflict(val reason: String) : ColophonResult()
        data class Shortage(val reason: String) : ColophonResult()
    }

    /**
     * 插图题跋落位：图居中，竖排短句优先图右侧、次选图左侧，图注居图下；题跋与图须留
     * [ILLUSTRATION_GAP_CELLS]，引首章不得压短句与图注。
     */
    private fun layoutColophon(
        colophon: PrefaceColophonInput,
        innerWidth: Float,
        innerHeight: Float,
        topY: Float,
        existing: List<LaidBlock>,
    ): ColophonResult {
        val illuW = colophon.illustrationWidthCells!!
        val illuH = colophon.illustrationHeightCells!!
        if (topY + illuH > innerHeight) {
            return ColophonResult.Shortage(
                "插图高度不足：图高 $illuH 格 + 题解已占 $topY 格超过版心 $innerHeight 格",
            )
        }
        val illuRect = RectCells((innerWidth - illuW) / 2f, topY, illuW, illuH)
        val out = mutableListOf<LaidBlock>()
        out += LaidBlock(BlockKind.ILLUSTRATION, "", illuRect, PageAffinity.SAME_PAGE, 1f, 0)

        val verticalLine = colophon.verticalLine.trim()
        if (verticalLine.isNotEmpty()) {
            val bandW = verticalLine.length.toFloat()
            val rightX = illuRect.xCells + illuW + ILLUSTRATION_GAP_CELLS
            val leftX = illuRect.xCells - ILLUSTRATION_GAP_CELLS - bandW
            val bandRect = when {
                rightX + bandW <= innerWidth -> RectCells(rightX, topY, bandW, VERTICAL_LINE_ROW_CELLS)
                leftX >= 0f -> RectCells(leftX, topY, bandW, VERTICAL_LINE_ROW_CELLS)
                else -> return ColophonResult.Conflict(
                    "题跋避图失败：竖排短句宽 $bandW 格，图左右均无 $ILLUSTRATION_GAP_CELLS 格以上" +
                        "余白，须上层放宽版心或挪图",
                )
            }
            if (bandRect.clearanceTo(illuRect) < ILLUSTRATION_GAP_CELLS - GEOMETRY_EPSILON) {
                return ColophonResult.Conflict(
                    "题跋避图失败：竖排短句与插图间隙不足 $ILLUSTRATION_GAP_CELLS 格",
                )
            }
            out += LaidBlock(BlockKind.VERTICAL_LINE, verticalLine, bandRect,
                PageAffinity.SAME_PAGE, 1f, 0)

            // 引首章：落短句列首上方，与短句、图互不相交。
            val seal = colophon.leadingSeal
            if (seal != null) {
                val sealW = seal.widthCells.coerceAtLeast(DEFAULT_SEAL_WIDTH_CELLS)
                val sealH = seal.heightCells.coerceAtLeast(DEFAULT_SEAL_HEIGHT_CELLS)
                val sealRect = RectCells(bandRect.xCells, (topY - sealH).coerceAtLeast(0f),
                    sealW, sealH)
                if (sealRect.intersects(bandRect) || sealRect.intersects(illuRect)) {
                    return ColophonResult.Conflict("引首章与题跋 / 插图冲突：印章压到短句或插图")
                }
                out += LaidBlock(BlockKind.LEADING_SEAL, "", sealRect,
                    PageAffinity.SAME_PAGE, 1f, 0)
            }
        }

        val caption = colophon.caption.trim()
        if (caption.isNotEmpty()) {
            val fit = fitOneLine(caption, innerWidth, CAPTION_LINE_HEIGHT_CELLS, "图注")
            if (fit is FitResult.Unresolvable) return ColophonResult.Conflict(fit.reason)
            val fitted = fit as FitResult.Fitted
            val captionRect = RectCells((innerWidth - fitted.widthCells) / 2f,
                illuRect.yCells + illuH + ILLUSTRATION_GAP_CELLS, fitted.widthCells,
                CAPTION_LINE_HEIGHT_CELLS)
            if (captionRect.clearanceTo(illuRect) < ILLUSTRATION_GAP_CELLS - GEOMETRY_EPSILON) {
                return ColophonResult.Conflict("题跋避图失败：图注与插图间隙不足 " +
                    "$ILLUSTRATION_GAP_CELLS 格")
            }
            if (captionRect.yCells + captionRect.heightCells > innerHeight) {
                return ColophonResult.Shortage(
                    "图注高度不足：图注底边 ${captionRect.yCells + captionRect.heightCells} 格" +
                        "超过版心 $innerHeight 格",
                )
            }
            out += LaidBlock(BlockKind.CAPTION, caption, captionRect,
                PageAffinity.SAME_PAGE, fitted.shrinkRatio, 0)
        }

        // 题跋块与既有题解块二次核对：同页叠放不得相交。
        for (block in out) {
            if (existing.any { it.rect.intersects(block.rect) }) {
                return ColophonResult.Conflict(
                    "题跋与题解块相交：${block.kind} 矩形压到既有题解块，须上层调整排布",
                )
            }
        }
        return ColophonResult.Placed(out)
    }

    /** 文本块构造助手：居中 / 右对齐由调用方给 x，此处只填公共字段。 */
    private fun textBlock(
        kind: BlockKind,
        text: String,
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        shrinkRatio: Float,
    ) = LaidBlock(kind, text, RectCells(x, y, width, height),
        PageAffinity.SAME_PAGE, shrinkRatio, 0)

    /** 比例格式化：仅用于原因文案，不参与几何判定。 */
    private fun pct(ratio: Float): String = "${"%.0f".format(ratio * 100)}%"
}

/**
 * 版心输入（不可变纯数据）。
 *
 * @param widthCells 版心宽（格），必须 > 0。
 * @param heightCells 版心高（格），必须 > 0。
 * @param marginCells 四周边距（格），必须 ≥ 0，负值走 [PrefaceLayoutDecision.InsufficientData]。
 */
data class PageBlock(
    val widthCells: Float,
    val heightCells: Float,
    val marginCells: Float,
)

/** 印章锚点：靠版心 / 堆叠的哪一角落位。 */
enum class SealAnchor {
    /** 右上角：引首章常用位。 */ TOP_RIGHT,
    /** 右下角：落款章常用位。 */ BOTTOM_RIGHT,
    /** 左下角：备用落角。 */ BOTTOM_LEFT,
}

/**
 * 印章位输入（不可变纯数据）。
 *
 * @param anchor 落角锚点；与文字冲突时内核依次换角。
 * @param widthCells 印章宽（格），非正按 [PrefaceLayoutContract.DEFAULT_SEAL_WIDTH_CELLS] 预算。
 * @param heightCells 印章高（格），非正按 [PrefaceLayoutContract.DEFAULT_SEAL_HEIGHT_CELLS] 预算。
 */
data class Seal(
    val anchor: SealAnchor,
    val widthCells: Float,
    val heightCells: Float,
)

/**
 * 题解块输入（标题 / 副题 / 落款 / 印章位）。空串表示该层无内容；全部为空按空题解处理。
 */
data class PrefaceBlockInput(
    val title: String,
    val subtitle: String = "",
    val signature: String = "",
    val seal: Seal? = null,
)

/**
 * 插图题跋输入（图注 / 竖排短句 / 引首章 + 插图尺寸）。
 *
 * @param illustrationWidthCells 插图宽（格），`null` 或非正触发插图无尺寸分支。
 * @param illustrationHeightCells 插图高（格），`null` 或非正触发插图无尺寸分支。
 */
data class PrefaceColophonInput(
    val caption: String,
    val verticalLine: String = "",
    val illustrationWidthCells: Float?,
    val illustrationHeightCells: Float?,
    val leadingSeal: Seal? = null,
)

/** 块种类：题解三层 + 印章 + 题跋三类 + 插图本体。 */
enum class BlockKind {
    /** 题解标题。 */ TITLE,
    /** 题解副题。 */ SUBTITLE,
    /** 落款。 */ SIGNATURE,
    /** 题解印章（落款章 / 闲章）。 */ SEAL,
    /** 插图图注。 */ CAPTION,
    /** 竖排短句题跋。 */ VERTICAL_LINE,
    /** 引首章。 */ LEADING_SEAL,
    /** 插图本体：仅落位矩形入决策，图面渲染归后置皮肤层。 */ ILLUSTRATION,
}

/** 页内关系：同页 / 另页 / 跨页。 */
enum class PageAffinity {
    /** 与正文同页安放。 */ SAME_PAGE,
    /** 整块移另页。 */ SEPARATE_PAGE,
    /** 拆分到两页。 */ CROSS_PAGE,
}

/**
 * 轴对齐矩形（格坐标，不可变）。
 *
 * @param xCells 左上角 x（格）。
 * @param yCells 左上角 y（格）。
 * @param widthCells 宽（格）。
 * @param heightCells 高（格）。
 */
data class RectCells(
    val xCells: Float,
    val yCells: Float,
    val widthCells: Float,
    val heightCells: Float,
) {
    /** 是否与另一矩形相交（边贴合不算相交，避让按间隙判定）。 */
    fun intersects(other: RectCells): Boolean =
        xCells < other.xCells + other.widthCells &&
            xCells + widthCells > other.xCells &&
            yCells < other.yCells + other.heightCells &&
            yCells + heightCells > other.yCells

    /**
     * 与另一矩形最小轴对齐间隙（格）。两轴都相交时返回负的最小重叠量；其余情形返回未
     * 相交那一轴的间隙（另一轴相叠记 0），贴合边为 0。
     */
    fun clearanceTo(other: RectCells): Float {
        val xOverlap = minOf(xCells + widthCells, other.xCells + other.widthCells) -
            maxOf(xCells, other.xCells)
        val yOverlap = minOf(yCells + heightCells, other.yCells + other.heightCells) -
            maxOf(yCells, other.yCells)
        if (xOverlap > 0f && yOverlap > 0f) return -minOf(xOverlap, yOverlap)
        val xGap = if (xOverlap <= 0f) {
            if (xCells + widthCells <= other.xCells) other.xCells - (xCells + widthCells)
            else xCells - (other.xCells + other.widthCells)
        } else 0f
        val yGap = if (yOverlap <= 0f) {
            if (yCells + heightCells <= other.yCells) other.yCells - (yCells + heightCells)
            else yCells - (other.yCells + other.heightCells)
        } else 0f
        return maxOf(xGap, yGap)
    }
}

/**
 * 已落位块（不可变；决策数据供分页 / 渲染层逐块消费）。
 *
 * @param shrinkRatio 微缩比例，1f 表示未缩。
 * @param pageIndex 所在页序号（0 起始；跨页拆分次页为 1）。
 */
data class LaidBlock(
    val kind: BlockKind,
    val text: String,
    val rect: RectCells,
    val affinity: PageAffinity,
    val shrinkRatio: Float,
    val pageIndex: Int,
)

/**
 * 题解 / 题跋版式决策（sealed 四态；每个分支携带块列表或非空原因）。
 * 视觉样式不在本件：墨色、字距、行距、微缩后实际字号、印章朱色由后置皮肤层取值。
 */
sealed class PrefaceLayoutDecision {

    /** 正常安放：全部块同页容入，未做另页 / 跨页重排。 */
    data class Laid(val blocks: List<LaidBlock>) : PrefaceLayoutDecision()

    /** 重排后安放：另页 / 跨页拆分 / 超宽缩排后容入；[reason] 写明重排原因。 */
    data class Relocated(val blocks: List<LaidBlock>, val reason: String) : PrefaceLayoutDecision()

    /** 不可安放：印章压字 / 题跋压图 / 超宽低于微缩下限，避让规则内无解，须上层回排。 */
    data class Unresolvable(val reason: String) : PrefaceLayoutDecision()

    /** 数据不足 / 输入非法：版心 0 或负值、负边距、空题解、插图缺尺寸；[reason] 非空。 */
    data class InsufficientData(val reason: String) : PrefaceLayoutDecision()
}
