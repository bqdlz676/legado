package io.legado.app.core.compute

import io.legado.app.core.compute.ChapterSplitContract.ChapterDecision.Keep
import io.legado.app.core.compute.ChapterSplitContract.ChapterDecision.MergeInto
import io.legado.app.core.compute.ChapterSplitContract.ChapterDecision.SplitAt
/**
 * 正文排版总调度（LayoutPipelineDirector，纯 JVM 内核，零平台依赖）。
 *
 * 〔定位〕本件是排版引擎柱的**调度与裁决层**：只编排「章 → 段 → 行 → 页 → 可视页」
 * 五段流水的次序、密封输入输出与失败态。具体度量算法（折行、标点禁则、列平衡、脚注
 * 续排、可视窗口挂载）一律调用 / 指派 `core/compute/` 已落件的公开 API，本件不复制
 * 其算法、不持有 `Paint`、不读时钟 / 网络 / 文件、不绑界面框架与图形栈；不 import
 * `android.*` 与 `io.legado.app.ui.*`（纯度闸 `data_scripts/check-core-purity.py`
 * 机械判红）。增量重排级别裁决与最小重排集归 [LayoutReflowAdjudicator]。
 *
 * 〔保留口径〕Legado 旧层只保留文本解析 / 分章 / 分页 / 翻页的**能力**，实现全部重写；
 * `app/` 下旧排版代码只读参考、不复用。本件输入由接线层从已落件结果装配，输出为不可变
 * 密封结论，禁 `null` 兜底、禁裸抛运行时异常。
 *
 * 〔阶段分工与既指派件锚点〕
 * - [PipelineStage.CHAPTER] 章：目录拓扑保留 / 并入 / 切分 / 无法处置，指派
 *   [ChapterSplitContract.decide]（`ChapterSplitContract.kt:158`）；章锚索引归
 *   [ChapterAnchorIndex.index]（`ChapterAnchorIndex.kt:145`）。
 * - [PipelineStage.PARAGRAPH] 段：对话归属 [DialogueTurnSplitter.split]
 *   （`DialogueTurnSplitter.kt:79`）、句读韵律 [ProsodySentenceSplitter.split]
 *   （`ProsodySentenceSplitter.kt:99`）、缩进层级 [IndentHierarchy.indentAll]
 *   （`IndentHierarchy.kt:55`）；原文 → 段落清单的通用切段件尚缺，见报告交接节。
 * - [PipelineStage.LINE] 行：折行 [LineBreakPolicy.plan]（`LineBreakPolicy.kt:112`）、
 *   竖排标点 [VerticalPunctuationPolicy.plan]（`VerticalPunctuationPolicy.kt:97`）、
 *   行距节奏 [TypographicRhythm.plan]（`TypographicRhythm.kt:120`）。
 * - [PipelineStage.PAGE] 页：横排预算 [PaginationBudget.capacity]:31 /
 *   [PaginationBudget.splitPages]:69、竖排预算 [VerticalPaginationBudget.plan]:65、
 *   横排分页 [HorizontalPaginationBudget.plan]:50、列流平衡 [ColumnFlowBalance.balance]:60、
 *   脚注续排 [FootnoteFlow.layout]:58。
 * - [PipelineStage.VISIBLE_WINDOW] 可视页：挂载 [VisibleWindowMount.mount]:65 /
 *   [VisibleWindowMount.rebase]:113 / [VisibleWindowMount.jumpTo]:175、缓存键与命中
 *   [LayoutCacheContract.buildKey]:40 / [LayoutCacheContract.resolve]:61 /
 *   [LayoutCacheContract.planEviction]:157、前后章预取 [ChapterPrefetchPolicy.evaluate]:149。
 */
object LayoutPipelineDirector {

    // ─────────────────────────── 一、规格锚定常量 ───────────────────────────

    /** 正文基准字号（px 口径锚点）。依据：切片-09 L7 / L12「字号 18sp」；sp→px 密度换算归接线层。 */
    const val BASE_BODY_FONT_SIZE_PX: Float = 18f

    /** 行距 = 字号 × 1.8。依据：切片-09 L7 / L12「行距 = 字号 × 1.8」。 */
    const val BASE_LINE_SPACING_RATIO: Float = 1.8f

    /** 列间距 = 字号 × 2.5。依据：切片-09 L7「列间距 = 字号 × 2.5」。 */
    const val COLUMN_GAP_RATIO: Float = 2.5f

    /**
     * 单页重排耗时上限（毫秒）。依据：切片-08 L9「翻页全程 16ms/帧」；规格未单列排版
     * 重排预算，兜底取同一帧预算线——单页重排不得挤占翻页帧，超出交接线层降档 / 预取，
     * 本件不做计时（不读时钟），只给裁决锚点。
     */
    const val PAGE_REFRESH_BUDGET_MS: Long = 16L

    /** 预载前后各一章的邻居章数。依据：切片-08 L12「预载前后各一章的排版缓存」。 */
    const val PREFETCH_NEIGHBOR_CHAPTERS: Int = 1

    /** 缓存保留前后各 3 章，其余释放。依据：切片-08 L62「只保留前后各 3 章排版缓存」。 */
    const val CACHE_NEIGHBOR_CHAPTERS: Int = 3

    /** 首次分页后字位缓存带来的重排加速口径（×3）。依据：切片-08 L11「重排速度 ×3」；
     *  本件只登记口径，字位缓存实现归 [LayoutCacheContract] / [VisibleWindowMount]。 */
    const val REFLOW_SPEEDUP_FACTOR: Int = 3

    /**
     * 超长段字符上限：超过即判 [BodyCondition.OversizedParagraph]。兜底取值：横排长段
     * 信号阈值参照 [HorizontalLayoutPolicy] 长段口径（200）；规格未给段落硬上限，本件只
     * 做路由裁决，不拆段（拆段归段落件）。
     */
    const val MAX_PARAGRAPH_CHARS: Int = 200

    /**
     * 乱码判定：不可识别字符占比达到此比例即判 [BodyCondition.GarbledText]。兜底取值：
     * 规格 / 切片均未给乱码阈值，取 0.30 作为「整段不可读」的可辨识下限；编码探测归
     * `core/charset/` 件，本件只按装配好的占比路由。
     */
    const val GARBLE_RATIO_THRESHOLD: Double = 0.30

    // ─────────────────────────── 二、阶段序列 ───────────────────────────

    /**
     * 排版五段流水；[order] 固定升序，重排集与阶段报告都按此次序排列，保证可复算。
     */
    enum class PipelineStage(val order: Int) {
        /** 章：目录拓扑决策（保留 / 并入 / 切分 / 无法处置）。 */
        CHAPTER(0),

        /** 段：段落归类与特殊块路由（正文 / 图版 / 脚注 / 空白 / 乱码 / 超长）。 */
        PARAGRAPH(1),

        /** 行：折行、标点禁则、行距节奏。 */
        LINE(2),

        /** 页：页容量、分页切点、列平衡、脚注续排。 */
        PAGE(3),

        /** 可视页：可视窗口挂载、缓存命中 / 淘汰、前后章预取。 */
        VISIBLE_WINDOW(4),
    }

    /** 完整阶段序列（升序不可变副本）；整书重排从 [PipelineStage.CHAPTER] 走到末段。 */
    fun stageSequence(): List<PipelineStage> = PipelineStage.entries.sortedBy { it.order }

    // ─────────────────────────── 三、输入密封类型 ───────────────────────────

    /** 段落性质：正文 / 图版块 / 注释脚注块 / 纯空白段；不可识别字符比例另由装配层给出。 */
    enum class ParagraphKind {
        /** 普通正文段。 */
        TEXT,

        /** 图片 / 图版块：独立占版位，不走逐字折行。 */
        IMAGE,

        /** 注释脚注块：走脚注续排件，不与正文同列流。 */
        FOOTNOTE,

        /** 纯空白段：仅空白 / 不可见字符，不参与分页。 */
        BLANK,
    }

    /**
     * 段落装配快照（不可变纯数据）。
     *
     * @param offset 段首字符下标（章内，0 起始）。
     * @param charCount 段字符数（不含标题）；负数属装配非法，裁决时按 0 收口。
     * @param kind 段落性质。
     * @param garbleRatio 不可识别字符占比 [0,1]；越界值按阈值比较前夹取到 [0,1]。
     */
    data class ParagraphDigest(
        val offset: Int,
        val charCount: Int,
        val kind: ParagraphKind,
        val garbleRatio: Double,
    )

    /**
     * 章节装配快照（不可变纯数据）。
     *
     * @param chapterId 章节标识；空白属键字段缺失，章阶段落阻断态。
     * @param title 章节标题原文。
     * @param level 目录层级；0 = 正文卷内章，≥1 = 卷 / 部 / 篇骨架标题（口径同
     *   [ChapterSplitContract]）。
     * @param paragraphOffsets 章内段落边界下标（升序），供章切分件吸附切点。
     * @param paragraphs 段装配清单；空清单且无标题正文即 [BodyCondition.EmptyChapter]。
     */
    data class ChapterDigest(
        val chapterId: String,
        val title: String,
        val level: Int,
        val paragraphOffsets: List<Int>,
        val paragraphs: List<ParagraphDigest>,
    )

    /**
     * 排版几何与主题快照（不可变；重排裁决逐字段比对前后两份）。
     *
     * @param fontSizePx 字号（px）；非正数几何非法。
     * @param lineSpacingRatio 行距系数（1.0 = 单倍字身高）；非正数非法。
     * @param contentWidthPx 版心宽（px）；非正数非法。
     * @param contentHeightPx 版心高（px）；非正数非法。
     * @param themeKey 主题标识；只影响配色 / 光影，不影响排版几何。
     * @param fontFamily 字体族标识；字形度量归字体回退链，本件只随快照留痕。
     * @param contentVersion 正文版本号；递增表示正文已改，变化即整书重排。
     */
    data class TypographySnapshot(
        val fontSizePx: Float,
        val lineSpacingRatio: Float,
        val contentWidthPx: Float,
        val contentHeightPx: Float,
        val themeKey: String,
        val fontFamily: String,
        val contentVersion: Long,
    )

    /**
     * 一次完整排版的输入（不可变）。
     *
     * @param chapters 章装配清单；空清单出空态，不造占位章。
     * @param currentChapterId 当前阅读章标识；裁决本页 / 本章重排时定位作用域。
     * @param currentPageIndex 当前页下标（0 起始）。
     * @param typography 排版几何与主题快照。
     */
    data class PipelineInput(
        val chapters: List<ChapterDigest>,
        val currentChapterId: String,
        val currentPageIndex: Int,
        val typography: TypographySnapshot,
    )

    // ─────────────────────────── 四、失败态密封集合 ───────────────────────────

    /**
     * 排版过程中的六种非标准输入 / 失败态；全部带章定位与原因短句，禁 `null` 兜底。
     * 图版块、脚注块不是错误，而是必须转出正文列流的特殊块，与异常态同册留痕。
     */
    sealed interface BodyCondition {

        /** 所属章标识。 */
        val chapterId: String

        /** 原因短句（中文，含判定口径，可直接展示核对）。 */
        val reason: String

        /** 空章：标题与正文皆空，或全部段落为非正文性质、正文字符数为 0。 */
        data class EmptyChapter(
            override val chapterId: String,
            override val reason: String,
        ) : BodyCondition

        /** 乱码：段内不可识别字符占比达到 [GARBLE_RATIO_THRESHOLD]，须走编码探测兜底。 */
        data class GarbledText(
            override val chapterId: String,
            val offset: Int,
            val garbleRatio: Double,
            override val reason: String,
        ) : BodyCondition

        /** 超长段：段字符数超过 [MAX_PARAGRAPH_CHARS]；本件只路由，不拆段。 */
        data class OversizedParagraph(
            override val chapterId: String,
            val offset: Int,
            val charCount: Int,
            override val reason: String,
        ) : BodyCondition

        /** 图片 / 图版块：独立占版位，折行 / 分页件须按块高预留版位。 */
        data class ImageBlock(
            override val chapterId: String,
            val offset: Int,
            val label: String,
            override val reason: String,
        ) : BodyCondition

        /** 注释脚注块：转脚注续排件，不进正文列流。 */
        data class FootnoteBlock(
            override val chapterId: String,
            val offset: Int,
            val label: String,
            override val reason: String,
        ) : BodyCondition

        /** 纯空白段：仅空白 / 不可见字符，不占行、不参与分页。 */
        data class BlankParagraph(
            override val chapterId: String,
            val offset: Int,
            override val reason: String,
        ) : BodyCondition
    }

    // ─────────────────────────── 五、阶段结论与流水输出 ───────────────────────────

    /** 单步阶段结论封闭集合：完成 / 降级（带非标准块留痕）/ 阻断。 */
    sealed interface StageOutcome {

        /** 阶段完成；[routedCount] 为本阶段顺利入流的条目数。 */
        data class Completed(val routedCount: Int) : StageOutcome

        /** 阶段降级推进：有非标准块被路由出去，正文流未阻断；[conditions] 逐条留痕。 */
        data class Degraded(val conditions: List<BodyCondition>, val reason: String) : StageOutcome

        /** 阶段阻断：输入残缺 / 非法，后续阶段在空输入上收口，不出半成品页。 */
        data class Blocked(val reason: String) : StageOutcome
    }

    /** 单阶段报告：阶段、结论、指派件符号名（回源核对用，本件不持有指派件实例）。 */
    data class StageReport(
        val stage: PipelineStage,
        val outcome: StageOutcome,
        val assignedPart: String,
    )

    /** 流水可显示描述封闭集合：就绪 / 空 / 阻断三态，不抛异常、不出 `null`。 */
    sealed interface PipelineDisplay {

        /** 就绪：章数与估算页数已出；页数为 0 不阻断，交可视窗口件兜底。 */
        data class Ready(val chapterCount: Int, val estimatedPages: Int) : PipelineDisplay

        /** 空态：无章可排；给可展示的空态描述。 */
        data class Empty(val summary: String) : PipelineDisplay

        /** 阻断态：几何非法 / 键字段缺失 / 阶段异常；保留原因短句。 */
        data class Blocked(val summary: String, val stage: PipelineStage?) : PipelineDisplay
    }

    /** 一次排版流水的单一结果对象：逐阶段报告 + 非标准块清单 + 可显示描述。 */
    data class PipelineOutcome(
        val reports: List<StageReport>,
        val conditions: List<BodyCondition>,
        val display: PipelineDisplay,
    )

    // ─────────────────────────── 六、主流水：编排一次完整排版 ───────────────────────────

    /**
     * 跑章 → 段 → 行 → 页 → 可视页流水，逐步收口不中断。
     *
     * 校验顺序：输入空册闸 → 几何合法性闸 → 章阶段（指派 [ChapterSplitContract]）→
     * 段阶段（六种非标准块归类）→ 行 / 页 / 可视页阶段报告。本件不做度量；行及以下阶段
     * 的条目数由接线层从指派件结果回填，此处只登记阶段就绪与指派关系。
     */
    fun direct(input: PipelineInput): PipelineOutcome {
        if (input.chapters.isEmpty()) {
            return PipelineOutcome(
                reports = emptyList(),
                conditions = emptyList(),
                display = PipelineDisplay.Empty("目录为空：没有可排版的章节。"),
            )
        }

        val geometryFault = validateGeometry(input.typography)
        if (geometryFault != null) {
            return PipelineOutcome(
                reports = listOf(
                    StageReport(PipelineStage.CHAPTER, StageOutcome.Blocked(geometryFault), ASSIGNED_CHAPTER),
                ),
                conditions = emptyList(),
                display = PipelineDisplay.Blocked(geometryFault, PipelineStage.CHAPTER),
            )
        }

        val chapterVerdict = runChapterStage(input)
        val paragraphVerdict = runParagraphStage(input)

        val reports = listOf(
            StageReport(PipelineStage.CHAPTER, chapterVerdict, ASSIGNED_CHAPTER),
            StageReport(PipelineStage.PARAGRAPH, paragraphVerdict.outcome, ASSIGNED_PARAGRAPH),
            StageReport(PipelineStage.LINE, StageOutcome.Completed(0), ASSIGNED_LINE),
            StageReport(PipelineStage.PAGE, StageOutcome.Completed(0), ASSIGNED_PAGE),
            StageReport(PipelineStage.VISIBLE_WINDOW, StageOutcome.Completed(0), ASSIGNED_WINDOW),
        )

        val display = resolveDisplay(chapterVerdict, paragraphVerdict.outcome, input.chapters.size)
        return PipelineOutcome(reports, paragraphVerdict.conditions, display)
    }

    /** 章阶段：把装配快照映射进 [ChapterSplitContract] 公开入参并调用其裁决公开 API；
     *  不复制其保留 / 并入 / 切分算法。无法处置结论转阻断留痕，其余结论按入流计数。 */
    private fun runChapterStage(input: PipelineInput): StageOutcome {
        val entries = input.chapters.map { digest ->
            ChapterSplitContract.ChapterEntry(
                title = digest.title,
                bodyLength = digest.paragraphs.sumOf { it.charCount.coerceAtLeast(0) },
                level = digest.level,
                paragraphOffsets = digest.paragraphOffsets,
            )
        }
        val decisions = ChapterSplitContract.decide(entries)

        val unresolvable = decisions.filterIsInstance<ChapterSplitContract.ChapterDecision.Unresolvable>()
        if (unresolvable.isNotEmpty()) {
            val reason = unresolvable.joinToString("；") { it.reason }
            return StageOutcome.Blocked("章阶段存在无法处置条目：$reason")
        }
        val kept = decisions.count {
            it is ChapterSplitContract.ChapterDecision.Keep ||
                it is ChapterSplitContract.ChapterDecision.MergeInto ||
                it is ChapterSplitContract.ChapterDecision.SplitAt
        }
        return StageOutcome.Completed(kept)
    }

    /** 段阶段：逐段归类六种非标准块；正文段计入流，特殊块与异常态留痕不阻断整章。 */
    private fun runParagraphStage(input: PipelineInput): ParagraphStageResult {
        val conditions = mutableListOf<BodyCondition>()
        var routedCount = 0

        input.chapters.forEach { chapter ->
            val textChars = chapter.paragraphs
                .filter { it.kind == ParagraphKind.TEXT }
                .sumOf { it.charCount.coerceAtLeast(0) }

            if (chapter.chapterId.isBlank() || textChars == 0 && chapter.title.isBlank()) {
                conditions += BodyCondition.EmptyChapter(
                    chapterId = chapter.chapterId.ifBlank { "<未命名章>" },
                    reason = "标题与正文皆空，或全部段落为图版 / 脚注 / 空白等非正文性质，正文字符数为 0",
                )
            }

            chapter.paragraphs.forEach { paragraph ->
                when (paragraph.kind) {
                    ParagraphKind.BLANK -> conditions += BodyCondition.BlankParagraph(
                        chapterId = chapter.chapterId,
                        offset = paragraph.offset,
                        reason = "纯空白段（仅空白 / 不可见字符），不占行、不参与分页",
                    )

                    ParagraphKind.IMAGE -> conditions += BodyCondition.ImageBlock(
                        chapterId = chapter.chapterId,
                        offset = paragraph.offset,
                        label = "图版块",
                        reason = "图片 / 图版块独立占版位，须按块高预留版位，不走逐字折行",
                    )

                    ParagraphKind.FOOTNOTE -> conditions += BodyCondition.FootnoteBlock(
                        chapterId = chapter.chapterId,
                        offset = paragraph.offset,
                        label = "脚注块",
                        reason = "注释脚注块转脚注续排件，不进正文列流",
                    )

                    ParagraphKind.TEXT -> {
                        val ratio = paragraph.garbleRatio.coerceIn(0.0, 1.0)
                        when {
                            ratio >= GARBLE_RATIO_THRESHOLD -> conditions += BodyCondition.GarbledText(
                                chapterId = chapter.chapterId,
                                offset = paragraph.offset,
                                garbleRatio = ratio,
                                reason = "不可识别字符占比 ${"%.2f".format(ratio)} 达乱码阈值 $GARBLE_RATIO_THRESHOLD，须走编码探测兜底",
                            )

                            paragraph.charCount > MAX_PARAGRAPH_CHARS -> conditions += BodyCondition.OversizedParagraph(
                                chapterId = chapter.chapterId,
                                offset = paragraph.offset,
                                charCount = paragraph.charCount,
                                reason = "段长 ${paragraph.charCount} 字超过超长段上限 $MAX_PARAGRAPH_CHARS，交段落件切分，本件不拆段",
                            )

                            else -> routedCount += 1
                        }
                    }
                }
            }
        }

        val outcome = if (conditions.isEmpty()) {
            StageOutcome.Completed(routedCount)
        } else {
            StageOutcome.Degraded(conditions.toList(), "段阶段路由出 ${conditions.size} 个非标准块，正文流未阻断")
        }
        return ParagraphStageResult(outcome, conditions.toList())
    }

    /** 段阶段内部留痕：结论 + 条件清单一并带回，避免二次遍历装配。 */
    private data class ParagraphStageResult(
        val outcome: StageOutcome,
        val conditions: List<BodyCondition>,
    )

    /** 描述收口：章阻断优先；段降级不阻断；就绪态按章数出估算页位（页数回填归页件）。 */
    private fun resolveDisplay(
        chapterOutcome: StageOutcome,
        paragraphOutcome: StageOutcome,
        chapterCount: Int,
    ): PipelineDisplay {
        (chapterOutcome as? StageOutcome.Blocked)?.let {
            return PipelineDisplay.Blocked(it.reason, PipelineStage.CHAPTER)
        }
        if (chapterCount == 0) {
            return PipelineDisplay.Empty("目录为空：没有可排版的章节。")
        }
        if (paragraphOutcome is StageOutcome.Blocked) {
            return PipelineDisplay.Blocked(paragraphOutcome.reason, PipelineStage.PARAGRAPH)
        }
        return PipelineDisplay.Ready(chapterCount, estimatedPages = 0)
    }

    /** 几何合法性闸：字号 / 行距 / 版心宽高任一非正即非法；返回原因短句，合法返回 null。 */
    private fun validateGeometry(snapshot: TypographySnapshot): String? {
        if (snapshot.fontSizePx <= 0f) return "字号为 ${snapshot.fontSizePx}（≤ 0），字身占格无定义"
        if (snapshot.lineSpacingRatio <= 0f) return "行距系数为 ${snapshot.lineSpacingRatio}（≤ 0），行高无定义"
        if (snapshot.contentWidthPx <= 0f) return "版心宽为 ${snapshot.contentWidthPx}（≤ 0），横向无可用版心"
        if (snapshot.contentHeightPx <= 0f) return "版心高为 ${snapshot.contentHeightPx}（≤ 0），纵向无可用版心"
        return null
    }

    // ─────────────────────────── 七、指派件符号名（回源核对，不持实例） ───────────────────────────

    private const val ASSIGNED_CHAPTER = "ChapterSplitContract.decide / ChapterAnchorIndex.index"
    private const val ASSIGNED_PARAGRAPH = "DialogueTurnSplitter.split / ProsodySentenceSplitter.split / IndentHierarchy.indentAll"
    private const val ASSIGNED_LINE = "LineBreakPolicy.plan / VerticalPunctuationPolicy.plan / TypographicRhythm.plan"
    private const val ASSIGNED_PAGE = "PaginationBudget.capacity / splitPages / VerticalPaginationBudget.plan / ColumnFlowBalance.balance / FootnoteFlow.layout"
    private const val ASSIGNED_WINDOW = "VisibleWindowMount.mount / rebase / jumpTo / LayoutCacheContract.resolve / ChapterPrefetchPolicy.evaluate"
}
