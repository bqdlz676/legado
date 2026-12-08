package io.legado.app.core.compute

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min

/**
 * 横排版心预算与图文混排分页决策（纯函数内核，零 Android 依赖）。
 *
 * 为什么归 core：每页行数、每行字数、段落切点、插图绕排占位，都是给定版心宽高、字号、行距、
 * 段间距、图片尺寸后的几何与余量计算；不触碰平台 `Paint` / `View`、不读皮肤谱系，只出
 * 「每页几行、切点落在哪张块、是否挤压、是否不可解」的决策数据，供接线层逐行消费。
 *
 * 〔单位口径〕格（一字身 = 1 格），与 [LineBreakPolicy] 同口径，不做 px / dp / sp 换算；
 * 决策序列与原文逐字对齐，不静默丢字符，无法落位走 [HorizontalPaginationResult.Unresolvable]。
 *
 * 〔与 W33 竖排件 [VerticalPaginationBudget] 差异〕竖排按纵列算列高、插图只占格；横排按行
 * 算版心高、插图区分三种绕排并收窄侧栏行宽。两件共享字号锚点、浮点容差与四态结果形态。
 * 〔衔接点〕行内断点 / 避头尾归 W29 [LineBreakPolicy]；页序、插图框坐标、绕排基线归接线层另单。
 *
 * 〔与 [HorizontalPaginationPlan] 的分工边界〕两件不是重复实现，是同一分页问题的两级：
 * ① 本件（预算演算器）吃「整章块序列 + 完整版心规格」，出「每页几行、切点落哪块、插图三种
 *    绕排是否可行、是否挤压或不可解」的细粒度决策，服务的对象是需要图文混排与插图缩放的场景，
 *    也是 TableGridLayout / PlateTextFlowArbiter / LinePageAssembler 等件共同的单位与常量口径源。
 * ② [HorizontalPaginationPlan]（产品入口）吃「标题 + 段落字符串 + 预设结果」这类 app 侧轻量入参，
 *    内部按预设折行装箱，输出 PlanPage 列表供 ReadView 回绑；它不处理插图绕排，也不做挤压降级。
 * ③ 调用关系单向：产品链路只走 Plan（ReadView.kt 真调用），本件不反向引用 Plan，也不被 Plan 调用；
 *    若将来要让 Plan 支持图文混排，正确改法是让 Plan 委托本件，而不是在本件里再长一条 app 入参分支。
 */
object HorizontalPaginationBudget {

    /** 基准正文字号（px）：栅格一格对应的字身尺寸锚点；本内核不持 sp→px 换算，行高格数 = 字号 / 本基准 × 行距系数。 */
    const val REF_BODY_FONT_SIZE_PX: Float = 18f

    /** 浮点比较容差（行 / 格）：行高格数相除累计误差约 1e-6，留此容差避免「恰好塞下」被误判溢出。 */
    const val SQUEEZE_EPSILON: Float = 1e-6f

    /** CJK 单字占格：横排等宽一字一格；西文窄体收窄归度量端口，本内核按整格估算。 */
    const val CJK_CHAR_CELLS: Float = 1f

    /** 寡行 / 孤行最少保留行数：跨页拆分时次页（或本页）不得只剩此值以下的行；再压不下交上层重排。 */
    const val MIN_ORPHAN_LINES: Int = 2

    /** 插图缩放可读下限比例：图大于整页时等比缩图，低于 30% 细节不可读，截断交上层换图 / 改跨页。 */
    const val MIN_IMAGE_SCALE_RATIO: Float = 0.3f

    /** 绕排侧最少可容字数：左绕 / 右排后余出的行宽不足此值判不可绕排，不静默挤成单字窄栏。 */
    const val MIN_WRAP_CHARS: Int = 1

    /**
     * 对一段图文混排内容出横排分页决策。
     *
     * 校验顺序：空内容闸 → 几何闸（版心宽 / 高 / 字号）→ 规格闸（行距 / 段间距 / 省格）→
     * 插图尺寸与超页缩放闸 → 绕排宽闸 → 逐页走块。任一非法维度落 sealed 分支，禁 `null` 兜底。
     *
     * @param spec 版心宽高 / 字号 / 行距 / 段间距 / 标点省格 / 内容块序列规格。
     * @return 四态互斥结果：正常分页 / 挤压塞下 / 不可解 / 数据不足。
     */
    fun plan(spec: HorizontalPageSpec): HorizontalPaginationResult {
        if (spec.content.isEmpty()) {
            return HorizontalPaginationResult.InsufficientData(
                "正文为空：无段落 / 插图可分页，须上层先补章节正文后再排",
            )
        }
        val hasText = spec.content.any { it is ContentBlock.Paragraph && it.text.isNotBlank() }
        val hasFigure = spec.content.any { it is ContentBlock.Figure }
        if (!hasText && !hasFigure) {
            return HorizontalPaginationResult.InsufficientData(
                "正文为空：段落全为空白且无插图，折叠后无有效内容可排",
            )
        }
        if (spec.contentWidthCells <= 0) {
            return HorizontalPaginationResult.Unresolvable(
                offset = -1,
                reason = "版心宽为 ${spec.contentWidthCells} 格（≤ 0），几何非法；须上层回传有效版心宽",
            )
        }
        if (spec.contentHeightCells <= 0) {
            return HorizontalPaginationResult.Unresolvable(
                offset = -1,
                reason = "版心高为 ${spec.contentHeightCells} 格（≤ 0），版心无可用行位；须上层回传有效版心高",
            )
        }
        if (spec.fontSizePx <= 0f) {
            return HorizontalPaginationResult.Unresolvable(
                offset = -1,
                reason = "字号为 ${spec.fontSizePx}px（≤ 0），无法折算字身行高；须上层回传有效字号",
            )
        }
        if (spec.lineSpacingRatio <= 0f) {
            return HorizontalPaginationResult.InsufficientData(
                "行距系数为 ${spec.lineSpacingRatio}（≤ 0），规格数据非法；须上层回传正行距系数",
            )
        }
        if (spec.paragraphGapCells < 0f) {
            return HorizontalPaginationResult.Unresolvable(
                offset = -1,
                reason = "段间距为 ${spec.paragraphGapCells} 格（负），几何非法；段间距只允许非负",
            )
        }
        if (spec.punctuationSavedCells < 0f) {
            return HorizontalPaginationResult.InsufficientData(
                "标点挤压省格为 ${spec.punctuationSavedCells}（负），与断行层汇总口径不符；须上层回传非负省格数",
            )
        }

        // 单行实占格（纵向）：基准字号单倍行距记 1 格；字号放大、行距加宽按比例占更多格。
        val lineHeightCells = (spec.fontSizePx / REF_BODY_FONT_SIZE_PX) * spec.lineSpacingRatio
        val linesPerPage = floor(spec.contentHeightCells / lineHeightCells).toInt()
        if (linesPerPage <= 0) {
            return HorizontalPaginationResult.Unresolvable(
                offset = -1,
                reason = "版心高 ${spec.contentHeightCells} 格，单行占 $lineHeightCells 格，一页放不下一行；须上层缩字号 / 加版心高",
            )
        }

        val resolvedFigures = resolveFigures(spec, lineHeightCells, linesPerPage)
        if (resolvedFigures is FigureResolution.Rejected) return resolvedFigures.result
        val figures = (resolvedFigures as FigureResolution.Resolved).list

        return walkPages(
            spec = spec,
            linesPerPage = linesPerPage,
            lineHeightCells = lineHeightCells,
            figures = figures,
        )
    }

    /** 插图归一：尺寸非正 → 数据不足；超页等比缩放，比例低于下限 / 超高整页 / 绕排宽不足一行 → 不可解。 */
    private fun resolveFigures(
        spec: HorizontalPageSpec,
        lineHeightCells: Float,
        linesPerPage: Int,
    ): FigureResolution {
        val resolved = mutableListOf<ResolvedFigure>()
        spec.content.forEachIndexed { index, block ->
            if (block !is ContentBlock.Figure) return@forEachIndexed
            val img = block.image
            if (img.widthCells <= 0f || img.heightCells <= 0f) {
                return FigureResolution.Rejected(
                    HorizontalPaginationResult.InsufficientData(
                        "第 $index 张插图尺寸 ${img.widthCells}×${img.heightCells} 格非正；须上层回传非负尺寸",
                    ),
                )
            }
            val scaleW = spec.contentWidthCells / img.widthCells
            val scaleH = spec.contentHeightCells / img.heightCells
            val scale = min(scaleW, scaleH)
            var scaledWidth = img.widthCells
            var scaledHeight = img.heightCells
            val overflowsPage = img.widthCells > spec.contentWidthCells + SQUEEZE_EPSILON ||
                img.heightCells > spec.contentHeightCells + SQUEEZE_EPSILON
            if (overflowsPage) {
                if (scale < MIN_IMAGE_SCALE_RATIO) {
                    return FigureResolution.Rejected(
                        HorizontalPaginationResult.Unresolvable(
                            offset = index,
                            reason = "第 $index 张插图 ${img.widthCells}×${img.heightCells} 格大于整页 " +
                                "${spec.contentWidthCells}×${spec.contentHeightCells}，缩放比 $scale 低于下限 " +
                                "$MIN_IMAGE_SCALE_RATIO；须上层换图 / 改跨页插图后再排",
                        ),
                    )
                }
                scaledWidth = img.widthCells * scale
                scaledHeight = img.heightCells * scale
            }
            val bandHeightLines = ceil(scaledHeight / lineHeightCells).toInt()
            if (bandHeightLines > linesPerPage) {
                return FigureResolution.Rejected(
                    HorizontalPaginationResult.Unresolvable(
                        offset = index,
                        reason = "第 $index 张插图占 $bandHeightLines 行超过整页 $linesPerPage 行；须上层缩图 / 拆分跨页",
                    ),
                )
            }
            val wrapChars = if (img.wrap == ImageWrap.FullWidth) {
                spec.contentWidthCells
            } else {
                floor((spec.contentWidthCells - scaledWidth) / CJK_CHAR_CELLS).toInt()
            }
            if (img.wrap != ImageWrap.FullWidth && wrapChars < MIN_WRAP_CHARS) {
                return FigureResolution.Rejected(
                    HorizontalPaginationResult.Unresolvable(
                        offset = index,
                        reason = "第 $index 张插图绕排侧余 $wrapChars 字宽，不足一行（≥ $MIN_WRAP_CHARS 字）；须上层缩图 / 改通栏",
                    ),
                )
            }
            resolved += ResolvedFigure(bandLines = bandHeightLines, wrapChars = wrapChars, wrap = img.wrap)
        }
        return FigureResolution.Resolved(resolved)
    }

    /** 逐页走块：自然容量放段 / 图；缺口在标点省格池覆盖内则吃池挤回本页，救不回自然折页。空页放不下整段时跨页拆分并按寡行控制回退末行；图带放不下剩余高度则移下页；绕排图激活窄栏，带耗尽恢复全宽。 */
    private fun walkPages(
        spec: HorizontalPageSpec,
        linesPerPage: Int,
        lineHeightCells: Float,
        figures: List<ResolvedFigure>,
    ): HorizontalPaginationResult {
        val breaks = mutableListOf<Int>()
        val squeezedPages = mutableListOf<Int>()
        var savedPool = spec.punctuationSavedCells
        var used = 0f
        var page = 0
        var bandLeft = 0
        var wrapChars = spec.contentWidthCells
        var figureIndex = 0
        var blockIndex = 0
        var pendingLines = 0

        fun fullChars(): Int = spec.contentWidthCells

        fun consumeBand(lines: Int) {
            if (bandLeft <= 0) return
            bandLeft = (bandLeft - lines).coerceAtLeast(0)
            if (bandLeft == 0) wrapChars = fullChars()
        }

        fun flushPage() {
            breaks += blockIndex
            page += 1
            used = 0f
            bandLeft = 0
            wrapChars = fullChars()
        }

        while (blockIndex < spec.content.size || pendingLines > 0) {
            if (pendingLines > 0) {
                // 上一段跨页拆分后的剩余行：先在当前页排，放不下则翻页。
                val chars = if (bandLeft > 0) wrapChars else fullChars()
                if (used + pendingLines <= linesPerPage + SQUEEZE_EPSILON) {
                    used += pendingLines
                    consumeBand(pendingLines)
                    pendingLines = 0
                    continue
                }
                if (used <= SQUEEZE_EPSILON) {
                    val take = min(pendingLines, linesPerPage)
                    used += take
                    pendingLines -= take
                    consumeBand(take)
                    if (pendingLines > 0) flushPage()
                    continue
                }
                flushPage()
                continue
            }

            when (val block = spec.content[blockIndex]) {
                is ContentBlock.Paragraph -> {
                    val chars = if (bandLeft > 0) wrapChars else fullChars()
                    val totalLines = if (block.text.isBlank()) {
                        0
                    } else {
                        ceil(block.text.length / chars.toFloat()).toInt()
                    }
                    if (totalLines == 0) {
                        blockIndex += 1
                        continue
                    }
                    val gapLines = ceil(spec.paragraphGapCells / lineHeightCells).toFloat()
                    val need = totalLines + gapLines

                    if (used + need <= linesPerPage + SQUEEZE_EPSILON) {
                        used += need
                        consumeBand(totalLines)
                        blockIndex += 1
                        continue
                    }

                    // 挤压救援：标点省格折算成当前行宽下可多排的行数；池耗尽即自然折页。
                    val shortfall = used + need - linesPerPage
                    val savedLines = savedPool / chars
                    if (used > SQUEEZE_EPSILON && shortfall <= savedLines + SQUEEZE_EPSILON) {
                        savedPool -= shortfall * chars
                        squeezedPages += page
                        used += need
                        consumeBand(totalLines)
                        blockIndex += 1
                        continue
                    }

                    if (used <= SQUEEZE_EPSILON) {
                        // 空页跨页拆分；寡行控制——次页只剩 1 行时回退一行，让次页至少两行。
                        var take = linesPerPage
                        val leftover = totalLines - take
                        if (leftover == 1 && take > MIN_ORPHAN_LINES - 1) take -= 1
                        if (take <= 0) take = 1
                        used += take + gapLines
                        consumeBand(take)
                        pendingLines = totalLines - take
                        breaks += blockIndex
                        page += 1
                        used = 0f
                        bandLeft = 0
                        wrapChars = fullChars()
                        blockIndex += 1
                        continue
                    }

                    flushPage()
                }
                is ContentBlock.Figure -> {
                    val figure = figures[figureIndex]
                    // 通栏 / 绕排同一判据：当前页剩余高度放不下整图带则移到下页，不留半图占位。
                    // 翻页后本块仍需重排，figureIndex 延迟到确认落位后再自增，避免重入越界。
                    if (used > SQUEEZE_EPSILON &&
                        used + figure.bandLines > linesPerPage + SQUEEZE_EPSILON
                    ) {
                        flushPage()
                        continue
                    }
                    figureIndex += 1
                    if (figure.wrap == ImageWrap.FullWidth) {
                        used += figure.bandLines
                    } else {
                        bandLeft = figure.bandLines
                        wrapChars = figure.wrapChars
                        used += figure.bandLines
                    }
                    blockIndex += 1
                }
            }
        }
        breaks += spec.content.size

        return if (squeezedPages.isEmpty()) {
            HorizontalPaginationResult.Paged(pages = breaks.size, breaks = breaks)
        } else {
            HorizontalPaginationResult.Squeezed(
                pages = breaks.size,
                reason = "第 ${squeezedPages.joinToString("、")} 页动用标点挤压省格塞下；可读性已逼近下限，上层应记录挤压档位",
            )
        }
    }

    /** 插图归一结果：全部合法入列，或被显式边界分支驳回。 */
    private sealed class FigureResolution {
        /** 全部插图归一完成，按出现顺序入列。 */
        data class Resolved(val list: List<ResolvedFigure>) : FigureResolution()

        /** 命中不可解 / 数据不足分支，结果直接上抛。 */
        data class Rejected(val result: HorizontalPaginationResult) : FigureResolution()
    }

    /**
     * 归一后的插图占位（不可变纯数据）。
     *
     * @param bandLines 插图纵向占行（整图高度折算成行，通栏与绕排同口径）。
     * @param wrapChars 绕排侧每行可容字数；通栏记整行宽。
     * @param wrap 绕排方式（通栏 / 左绕 / 右绕）。
     */
    private data class ResolvedFigure(
        val bandLines: Int,
        val wrapChars: Int,
        val wrap: ImageWrap,
    )
}

/** 插图绕排方式：通栏占整行宽；左绕 = 图在左、文字绕右侧；右绕 = 图在右、文字绕左侧。 */
enum class ImageWrap {
    /** 通栏：插图独占一整条横带，文字在图上下分段。 */
    FullWidth,

    /** 左绕：图置左侧，文字在图右侧窄栏内并排。 */
    WrapLeft,

    /** 右绕：图置右侧，文字在图左侧窄栏内并排。 */
    WrapRight,
}

/**
 * 混排插图规格（不可变纯数据；判定函数只读它）。
 *
 * @param widthCells 图宽（格，一字身宽为一格）；非正数属数据非法。
 * @param heightCells 图高（格，一字身高为一格）；非正数属数据非法。
 * @param wrap 绕排方式；通栏不占窄栏，左绕 / 右绕收窄同行文字行宽。
 */
data class InlineImage(
    val widthCells: Float,
    val heightCells: Float,
    val wrap: ImageWrap,
)

/**
 * 混排内容块（不可变；序列顺序即正文出现顺序）。分页切点按块下标记录；段内跨页拆分时切点
 * 重复落在同一段下标，剩余行由走块循环续排。
 */
sealed class ContentBlock {

    /**
     * 正文段落；空白段折叠后不占行，但仍保留在序列内供块下标对齐。
     *
     * @param text 段落原文；断行 / 避头尾归 [LineBreakPolicy]，本件只按字数估行。
     */
    data class Paragraph(val text: String) : ContentBlock()

    /**
     * 插图块；尺寸与绕排方式由 [InlineImage] 携带，归一后的占行在预算内核内部计算。
     *
     * @param image 插图尺寸与绕排方式。
     */
    data class Figure(val image: InlineImage) : ContentBlock()
}

/**
 * 横排分页规格（不可变纯数据；判定函数只读它）。
 *
 * @param contentWidthCells 版心宽（格，一行可容字数）；非正数属非法几何。
 * @param contentHeightCells 版心高（格，已扣页面外框）；非正数属非法几何。
 * @param fontSizePx 正文字号（px）；非正数属非法几何。
 * @param lineSpacingRatio 行距系数（1.0 = 单倍字身高）；非正数属规格数据非法。
 * @param paragraphGapCells 段间距（格，段与段之间纵向留白）；负值属非法几何。
 * @param punctuationSavedCells 本段悬挂 / 压缩标点累计省下的格数（断行层汇总，非负）。
 * @param content 正文块序列（段落与插图按出现顺序排列）；空序列属数据不足。
 */
data class HorizontalPageSpec(
    val contentWidthCells: Int,
    val contentHeightCells: Int,
    val fontSizePx: Float,
    val lineSpacingRatio: Float,
    val paragraphGapCells: Float,
    val punctuationSavedCells: Float,
    val content: List<ContentBlock>,
)

/**
 * 横排分页决策封闭结果：正常分页 / 挤压塞下 / 不可解 / 数据不足 四态互斥，禁 `null`。
 *
 * 视觉样式不在本件：挤压后行距、绕排栏宽、插图占位框由后置皮肤 / 接线层按决策类型取值。
 */
sealed class HorizontalPaginationResult {

    /**
     * 正常分页：自然容量即可塞下，未动用标点挤压省格。
     *
     * @param pages 总页数（≥ 1）。
     * @param breaks 逐页结束块下标（不含）；相邻切点首尾相接、不漏块，末点 = 块总数；段内
     *   跨页拆分时切点重复落在该段下标。
     */
    data class Paged(
        val pages: Int,
        val breaks: List<Int>,
    ) : HorizontalPaginationResult()

    /**
     * 挤压塞下：部分页溢出量经标点挤压省格后塞下；可读性已逼近下限，上层应记录挤压档位。
     *
     * @param pages 总页数（≥ 1）。
     * @param reason 挤压成因与涉及页（中文短句，可直接展示核对）。
     */
    data class Squeezed(
        val pages: Int,
        val reason: String,
    ) : HorizontalPaginationResult()

    /**
     * 不可解：几何非法、插图超页且缩放低于下限、绕排宽不足一行；上层必须走提示 / 人工回排
     * 分支，不得把本态解释为「已分页」。
     *
     * @param offset 问题定位下标：几何全局问题记 -1；插图问题记插图所在块下标。
     * @param reason 不可解原因（中文短句，含数值与处置方向，可直接展示核对）。
     */
    data class Unresolvable(
        val offset: Int,
        val reason: String,
    ) : HorizontalPaginationResult()

    /**
     * 数据不足 / 规格非法：空正文、行距系数非正、段间距省格为负、插图尺寸非正；上层须先补
     * 数据再排，不得猜默认位置兜底。
     */
    data class InsufficientData(
        val reason: String,
    ) : HorizontalPaginationResult()
}
