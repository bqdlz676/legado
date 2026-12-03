package io.legado.app.core.compute

import io.legado.app.core.compute.LayoutPipelineDirector.BodyCondition
import io.legado.app.core.compute.LayoutPipelineDirector.ChapterDigest
import io.legado.app.core.compute.LayoutPipelineDirector.PipelineDisplay
import io.legado.app.core.compute.LayoutPipelineDirector.PipelineInput
import io.legado.app.core.compute.LayoutPipelineDirector.PipelineStage
import io.legado.app.core.compute.LayoutPipelineDirector.ParagraphDigest
import io.legado.app.core.compute.LayoutPipelineDirector.ParagraphKind
import io.legado.app.core.compute.LayoutPipelineDirector.TypographySnapshot
import io.legado.app.core.compute.LayoutReflowAdjudicator.ReflowLevel
import io.legado.app.core.compute.LayoutReflowAdjudicator.ReflowRequest
import io.legado.app.core.compute.LayoutReflowAdjudicator.ReflowTrigger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [LayoutPipelineDirector] 与 [LayoutReflowAdjudicator] 单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖口径（W20b 按覆盖面判）：七种触发各 ≥1、六种失败态各 ≥1、跳章与插图各 ≥1、
 * 不重排短路 ≥1、最小重排集可复算 ≥1；每条用例标注「改坏哪条生产规则会让它红」。
 */
class LayoutPipelineDirectorTest {

    // ── 夹具 ──

    private fun typography(
        fontSizePx: Float = 18f,
        lineSpacingRatio: Float = 1.8f,
        contentWidthPx: Float = 360f,
        contentHeightPx: Float = 640f,
        themeKey: String = "paper",
        contentVersion: Long = 1L,
    ): TypographySnapshot = TypographySnapshot(
        fontSizePx = fontSizePx,
        lineSpacingRatio = lineSpacingRatio,
        contentWidthPx = contentWidthPx,
        contentHeightPx = contentHeightPx,
        themeKey = themeKey,
        fontFamily = "NotoSerifSC",
        contentVersion = contentVersion,
    )

    private fun paragraph(
        offset: Int,
        charCount: Int,
        kind: ParagraphKind = ParagraphKind.TEXT,
        garbleRatio: Double = 0.0,
    ): ParagraphDigest = ParagraphDigest(
        offset = offset,
        charCount = charCount,
        kind = kind,
        garbleRatio = garbleRatio,
    )

    private fun chapter(
        chapterId: String = "ch-1",
        title: String = "第一章",
        level: Int = 0,
        paragraphs: List<ParagraphDigest> = listOf(paragraph(0, 100)),
        offsets: List<Int> = emptyList(),
    ): ChapterDigest = ChapterDigest(
        chapterId = chapterId,
        title = title,
        level = level,
        paragraphOffsets = offsets,
        paragraphs = paragraphs,
    )

    private fun input(chapters: List<ChapterDigest>, typography: TypographySnapshot = typography()): PipelineInput =
        PipelineInput(
            chapters = chapters,
            currentChapterId = chapters.firstOrNull()?.chapterId ?: "",
            currentPageIndex = 0,
            typography = typography,
        )

    // ── 阶段序列 ──

    @Test
    fun `阶段序列固定为章段行页可视页升序`() {
        // 红点：阶段次序被打乱 / 缺段，order 与序列断言会红。
        val sequence = LayoutPipelineDirector.stageSequence()
        assertEquals(
            listOf(
                PipelineStage.CHAPTER,
                PipelineStage.PARAGRAPH,
                PipelineStage.LINE,
                PipelineStage.PAGE,
                PipelineStage.VISIBLE_WINDOW,
            ),
            sequence,
        )
    }

    @Test
    fun `空目录出空态不造占位章`() {
        // 红点：空册被阻断态 / 就绪态顶替，display 类型断言会红。
        val outcome = LayoutPipelineDirector.direct(input(emptyList()))
        assertTrue(outcome.display is PipelineDisplay.Empty)
        assertTrue(outcome.conditions.isEmpty())
    }

    @Test
    fun `几何非法落阻断态定位到章阶段`() {
        // 红点：非正字号被放行到就绪，display 类型与 stage 断言会红。
        val bad = typography(fontSizePx = 0f)
        val outcome = LayoutPipelineDirector.direct(input(listOf(chapter()), bad))
        val blocked = outcome.display as PipelineDisplay.Blocked
        assertEquals(PipelineStage.CHAPTER, blocked.stage)
        assertTrue(blocked.summary.contains("字号"))
    }

    @Test
    fun `正常章排出就绪态章数回填`() {
        // 红点：合规章被判降级 / 阻断，display 类型与章数断言会红。
        val outcome = LayoutPipelineDirector.direct(input(listOf(chapter())))
        val ready = outcome.display as PipelineDisplay.Ready
        assertEquals(1, ready.chapterCount)
    }

    // ── 六种失败态 ──

    @Test
    fun `空章识别为 EmptyChapter`() {
        // 红点：全非正文 + 空标题章被当正文段计入流，条件类型断言会红。
        val empty = chapter(
            chapterId = "ch-empty",
            title = "",
            paragraphs = listOf(
                paragraph(0, 0, ParagraphKind.BLANK),
                paragraph(1, 12, ParagraphKind.IMAGE),
            ),
        )
        val outcome = LayoutPipelineDirector.direct(input(listOf(empty)))
        assertTrue(outcome.conditions.any { it is BodyCondition.EmptyChapter && it.chapterId == "ch-empty" })
    }

    @Test
    fun `乱码段识别为 GarbledText 带占比留痕`() {
        // 红点：占比达阈值仍计入正文流，条件类型与 garbleRatio 断言会红。
        val garbled = chapter(paragraphs = listOf(paragraph(offset = 5, charCount = 80, garbleRatio = 0.5)))
        val outcome = LayoutPipelineDirector.direct(input(listOf(garbled)))
        val garble = outcome.conditions.single { it is BodyCondition.GarbledText } as BodyCondition.GarbledText
        assertEquals(5, garble.offset)
        assertEquals(0.5, garble.garbleRatio.toDouble(), 1e-9)
    }

    @Test
    fun `超长段识别为 OversizedParagraph 不拆段只路由`() {
        // 红点：超阈值段被折算成正常段，条件类型与字数断言会红。
        val long = chapter(paragraphs = listOf(paragraph(offset = 0, charCount = 300)))
        val outcome = LayoutPipelineDirector.direct(input(listOf(long)))
        val oversized = outcome.conditions.single { it is BodyCondition.OversizedParagraph } as BodyCondition.OversizedParagraph
        assertEquals(300, oversized.charCount)
    }

    @Test
    fun `图版块识别为 ImageBlock`() {
        // 红点：图版块走逐字折行计数，条件类型断言会红。
        val image = chapter(paragraphs = listOf(paragraph(0, 64, ParagraphKind.IMAGE)))
        val outcome = LayoutPipelineDirector.direct(input(listOf(image)))
        assertTrue(outcome.conditions.any { it is BodyCondition.ImageBlock })
    }

    @Test
    fun `脚注块识别为 FootnoteBlock`() {
        // 红点：脚注块混进正文列流，条件类型断言会红。
        val note = chapter(paragraphs = listOf(paragraph(0, 40, ParagraphKind.FOOTNOTE)))
        val outcome = LayoutPipelineDirector.direct(input(listOf(note)))
        assertTrue(outcome.conditions.any { it is BodyCondition.FootnoteBlock })
    }

    @Test
    fun `纯空白段识别为 BlankParagraph`() {
        // 红点：空白段占行入流，条件类型断言会红。
        val blank = chapter(paragraphs = listOf(paragraph(0, 0, ParagraphKind.BLANK)))
        val outcome = LayoutPipelineDirector.direct(input(listOf(blank)))
        assertTrue(outcome.conditions.any { it is BodyCondition.BlankParagraph })
    }

    @Test
    fun `段阶段多类非标准块逐条留痕不静默丢弃`() {
        // 红点：某一类块被合并计数 / 漏掉，条件条数断言会红。
        val mixed = chapter(
            paragraphs = listOf(
                paragraph(0, 100, ParagraphKind.TEXT),
                paragraph(1, 0, ParagraphKind.BLANK),
                paragraph(2, 64, ParagraphKind.IMAGE),
                paragraph(3, 40, ParagraphKind.FOOTNOTE),
                paragraph(4, 90, ParagraphKind.TEXT, garbleRatio = 0.6),
                paragraph(5, 260, ParagraphKind.TEXT),
            ),
        )
        val outcome = LayoutPipelineDirector.direct(input(listOf(mixed)))
        assertEquals(5, outcome.conditions.size)
    }

    // ── 增量重排：触发级别裁决 ──

    @Test
    fun `字号变化裁决本章重排`() {
        // 红点：字号变化被抬到整书 / 压到仅重绘，级别与阶段集断言会红。
        val plan = LayoutReflowAdjudicator.planReflow(
            ReflowRequest(
                trigger = ReflowTrigger.FONT_SIZE,
                before = typography(fontSizePx = 18f),
                after = typography(fontSizePx = 20f),
                currentChapterId = "ch-1",
                currentPageIndex = 2,
            ),
        )
        assertEquals(ReflowLevel.CURRENT_CHAPTER, plan.level)
        assertEquals(listOf(PipelineStage.LINE, PipelineStage.PAGE, PipelineStage.VISIBLE_WINDOW), plan.reflowStages)
        assertEquals(listOf("ch-1"), plan.scopeChapterIds)
        assertFalse(plan.noReflow)
    }

    @Test
    fun `行距变化裁决本章重排`() {
        // 红点：行距变化动到每行字数口径 / 级别判错，级别断言会红。
        val plan = LayoutReflowAdjudicator.planReflow(
            ReflowRequest(
                trigger = ReflowTrigger.LINE_SPACING,
                before = typography(lineSpacingRatio = 1.8f),
                after = typography(lineSpacingRatio = 1.6f),
                currentChapterId = "ch-1",
                currentPageIndex = 0,
            ),
        )
        assertEquals(ReflowLevel.CURRENT_CHAPTER, plan.level)
        assertEquals(listOf("ch-1"), plan.scopeChapterIds)
    }

    @Test
    fun `屏宽变化裁决本章重排`() {
        // 红点：屏宽变化被当作仅重绘（几何未变口径），级别断言会红。
        val plan = LayoutReflowAdjudicator.planReflow(
            ReflowRequest(
                trigger = ReflowTrigger.SCREEN_WIDTH,
                before = typography(contentWidthPx = 360f),
                after = typography(contentWidthPx = 320f),
                currentChapterId = "ch-1",
                currentPageIndex = 0,
            ),
        )
        assertEquals(ReflowLevel.CURRENT_CHAPTER, plan.level)
        assertTrue(plan.reflowStages.contains(PipelineStage.LINE))
    }

    @Test
    fun `主题变化仅重绘不碰几何阶段`() {
        // 红点：主题变化触发折行 / 分页重排，级别与阶段集断言会红。
        val plan = LayoutReflowAdjudicator.planReflow(
            ReflowRequest(
                trigger = ReflowTrigger.THEME,
                before = typography(themeKey = "paper"),
                after = typography(themeKey = "night"),
                currentChapterId = "ch-1",
                currentPageIndex = 0,
            ),
        )
        assertEquals(ReflowLevel.REDRAW_ONLY, plan.level)
        assertEquals(listOf(PipelineStage.VISIBLE_WINDOW), plan.reflowStages)
        assertTrue(plan.scopeChapterIds.isEmpty())
        assertNull(plan.scopePageIndex)
    }

    @Test
    fun `插图插入裁决本章重排并回炉段阶段`() {
        // 红点：插图漏回段落归类，或作用域跑到整书，阶段集与作用域断言会红。
        val plan = LayoutReflowAdjudicator.planReflow(
            ReflowRequest(
                trigger = ReflowTrigger.IMAGE_INSERTION,
                before = typography(),
                after = typography(),
                currentChapterId = "ch-1",
                currentPageIndex = 0,
                insertedChapterId = "ch-2",
            ),
        )
        assertEquals(ReflowLevel.CURRENT_CHAPTER, plan.level)
        assertEquals(
            listOf(PipelineStage.PARAGRAPH, PipelineStage.LINE, PipelineStage.PAGE, PipelineStage.VISIBLE_WINDOW),
            plan.reflowStages,
        )
        assertEquals(listOf("ch-2"), plan.scopeChapterIds)
    }

    @Test
    fun `用户跳章仅重绘不重排旧章`() {
        // 红点：跳章被裁决成重排当前章，级别与作用域断言会红。
        val plan = LayoutReflowAdjudicator.planReflow(
            ReflowRequest(
                trigger = ReflowTrigger.CHAPTER_JUMP,
                before = typography(),
                after = typography(),
                currentChapterId = "ch-1",
                currentPageIndex = 0,
                jumpedChapterId = "ch-2",
            ),
        )
        assertEquals(ReflowLevel.REDRAW_ONLY, plan.level)
        assertTrue(plan.scopeChapterIds.isEmpty())
        assertFalse(plan.noReflow)
    }

    @Test
    fun `正文版本变化裁决整书重排`() {
        // 红点：版本变化只回炉本章，级别与阶段集断言会红。
        val plan = LayoutReflowAdjudicator.planReflow(
            ReflowRequest(
                trigger = ReflowTrigger.CONTENT_VERSION,
                before = typography(contentVersion = 1L),
                after = typography(contentVersion = 2L),
                currentChapterId = "ch-1",
                currentPageIndex = 0,
                scopeChapterIds = listOf("ch-1", "ch-2"),
            ),
        )
        assertEquals(ReflowLevel.WHOLE_BOOK, plan.level)
        assertEquals(LayoutPipelineDirector.stageSequence(), plan.reflowStages)
        assertEquals(listOf("ch-1", "ch-2"), plan.scopeChapterIds)
    }

    // ── 不重排短路 ──

    @Test
    fun `字号前后相等短路不重排`() {
        // 红点：相等字号仍排重阶段，noReflow 与阶段集断言会红。
        val plan = LayoutReflowAdjudicator.planReflow(
            ReflowRequest(
                trigger = ReflowTrigger.FONT_SIZE,
                before = typography(fontSizePx = 18f),
                after = typography(fontSizePx = 18f),
                currentChapterId = "ch-1",
                currentPageIndex = 0,
            ),
        )
        assertTrue(plan.noReflow)
        assertTrue(plan.reflowStages.isEmpty())
        assertEquals(ReflowLevel.REDRAW_ONLY, plan.level)
        assertTrue(plan.reason.contains("字号前后相等"))
    }

    @Test
    fun `主题前后相等短路不重排`() {
        val plan = LayoutReflowAdjudicator.planReflow(
            ReflowRequest(
                trigger = ReflowTrigger.THEME,
                before = typography(themeKey = "paper"),
                after = typography(themeKey = "paper"),
                currentChapterId = "ch-1",
                currentPageIndex = 0,
            ),
        )
        assertTrue(plan.noReflow)
        assertTrue(plan.reason.contains("主题标识前后相等"))
    }

    @Test
    fun `跳回同章短路不重排`() {
        // 红点：同章跳转被当作换章重排，noReflow 断言会红。
        val plan = LayoutReflowAdjudicator.planReflow(
            ReflowRequest(
                trigger = ReflowTrigger.CHAPTER_JUMP,
                before = typography(),
                after = typography(),
                currentChapterId = "ch-1",
                currentPageIndex = 0,
                jumpedChapterId = "ch-1",
            ),
        )
        assertTrue(plan.noReflow)
        assertTrue(plan.reason.contains("同章"))
    }

    @Test
    fun `插图未指明章短路不重排`() {
        val plan = LayoutReflowAdjudicator.planReflow(
            ReflowRequest(
                trigger = ReflowTrigger.IMAGE_INSERTION,
                before = typography(),
                after = typography(),
                currentChapterId = "ch-1",
                currentPageIndex = 0,
                insertedChapterId = null,
            ),
        )
        assertTrue(plan.noReflow)
        assertTrue(plan.reason.contains("未指明插入章"))
    }

    // ── 最小重排集可复算 ──

    @Test
    fun `各级别最小重排集与 stagesFor 逐位相等且升序`() {
        // 红点：同一级别两次裁决阶段集不一致 / 次序倒挂，集合断言会红。
        for (level in ReflowLevel.entries) {
            val stages = LayoutReflowAdjudicator.stagesFor(level)
            assertEquals(stages.sortedBy { it.order }, stages)
            assertEquals(stages, LayoutReflowAdjudicator.stagesFor(level))
        }
    }

    @Test
    fun `裁决出的阶段集等于对应级别最小集`() {
        val plan = LayoutReflowAdjudicator.planReflow(
            ReflowRequest(
                trigger = ReflowTrigger.SCREEN_WIDTH,
                before = typography(contentWidthPx = 360f),
                after = typography(contentWidthPx = 300f),
                currentChapterId = "ch-1",
                currentPageIndex = 3,
            ),
        )
        assertEquals(LayoutReflowAdjudicator.stagesFor(plan.level), plan.reflowStages)
        assertEquals(3, plan.scopePageIndex ?: -1)
    }

    @Test
    fun `行距相等屏宽不等时按屏宽触发裁决`() {
        // 红点：多字段比对时被无关相等字段短路，级别断言会红。
        val plan = LayoutReflowAdjudicator.planReflow(
            ReflowRequest(
                trigger = ReflowTrigger.SCREEN_WIDTH,
                before = typography(lineSpacingRatio = 1.8f, contentWidthPx = 360f),
                after = typography(lineSpacingRatio = 1.8f, contentWidthPx = 300f),
                currentChapterId = "ch-1",
                currentPageIndex = 0,
            ),
        )
        assertFalse(plan.noReflow)
        assertEquals(ReflowLevel.CURRENT_CHAPTER, plan.level)
    }
}
