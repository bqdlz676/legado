package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * B-S7 render 槽四内核静态回归：内容层栈 / 度量缓存银行 / 阶段记账 / 文本边界裁决。
 * 纯 JVM，不触 Android 与 ui；断言只钉公开结论与可度量计数，不绑平台类型。
 */
class RenderSlotKernelTest {

    // ---------- 内容层栈 ----------

    @Test
    fun `层序按固定 zOrder 输出，与入参次序无关`() {
        val requests = listOf(
            ContentLayerRequest(ContentLayerRole.PROGRESS_LINE, 1f),
            ContentLayerRequest(ContentLayerRole.BODY_TEXT, 0.9f),
            ContentLayerRequest(ContentLayerRole.PAPER_BASE, 1f),
        )
        val state = PageLayerStackPlanner.plan(requests)
        assertTrue(state is PageLayerStackState.Assembled)
        val assembled = state as PageLayerStackState.Assembled
        assertEquals(
            listOf(
                ContentLayerRole.PAPER_BASE,
                ContentLayerRole.BODY_TEXT,
                ContentLayerRole.PROGRESS_LINE,
            ),
            assembled.layers.map { it.role },
        )
        assertEquals(3, assembled.retainedCount)
    }

    @Test
    fun `预算跳过角色进跳过清单且不进保留层`() {
        val requests = listOf(
            ContentLayerRequest(ContentLayerRole.BODY_TEXT, 1f),
            ContentLayerRequest(ContentLayerRole.ANNOTATION, 0.8f),
        )
        val state = PageLayerStackPlanner.plan(
            requests,
            skipRoles = setOf(ContentLayerRole.ANNOTATION),
        )
        val assembled = state as PageLayerStackState.Assembled
        assertEquals(listOf(ContentLayerRole.BODY_TEXT), assembled.layers.map { it.role })
        assertEquals(listOf(ContentLayerRole.ANNOTATION), assembled.skipped)
    }

    @Test
    fun `重复角色与越界不透明度落拒绝`() {
        val duplicate = PageLayerStackPlanner.plan(
            listOf(
                ContentLayerRequest(ContentLayerRole.BODY_TEXT, 1f),
                ContentLayerRequest(ContentLayerRole.BODY_TEXT, 0.7f),
            ),
        )
        assertTrue(duplicate is PageLayerStackState.Rejected)

        val badOpacity = PageLayerStackPlanner.plan(
            listOf(ContentLayerRequest(ContentLayerRole.BODY_TEXT, 1.4f)),
        )
        assertTrue(badOpacity is PageLayerStackState.Rejected)
    }

    // ---------- 度量缓存银行 ----------

    @Test
    fun `未命中后入库再命中，旧版本条目被修剪`() {
        val bank = MeasureCacheBank(capacity = 4)
        val keyV1 = MeasureKey("ch-1", pageIndex = 0, fontSpecHash = 11, layoutSpecHash = 22, textVersion = 1)
        val keyV2 = keyV1.copy(textVersion = 2)

        assertTrue(bank.obtain(keyV1) is CacheQueryResult.Miss)

        val placements = listOf(CharPlacement(codePoint = 0x4E2D, column = 0, xCells = 1f, yCells = 2f))
        val storedV1 = bank.store(keyV1, placements)
        assertTrue(storedV1 is CacheStoreResult.Stored)

        val storedV2 = bank.store(keyV2, placements)
        assertTrue(storedV2 is CacheStoreResult.Stored)
        assertEquals(1, (storedV2 as CacheStoreResult.Stored).stalePruned)
        assertTrue(bank.obtain(keyV1) is CacheQueryResult.Miss)
        assertTrue(bank.obtain(keyV2) is CacheQueryResult.Hit)
    }

    @Test
    fun `超容量按 LRU 淘汰，章节失效计数如实`() {
        val bank = MeasureCacheBank(capacity = 2)
        val placements = listOf(CharPlacement(1, 0, 1f, 1f))
        repeat(3) { index ->
            val key = MeasureKey("ch-$index", pageIndex = 0, fontSpecHash = 1, layoutSpecHash = 1, textVersion = 0)
            bank.store(key, placements)
        }
        val stats = bank.snapshot()
        assertEquals(2, stats.storedSize)
        assertEquals(1, stats.evictedLru)

        val removed = bank.invalidateChapter("ch-1")
        assertEquals(1, removed)
        assertEquals(1, bank.snapshot().storedSize)
    }

    // ---------- 阶段记账 ----------

    @Test
    fun `各阶段守线整帧 OnTrack`() {
        val state = RenderStageAccountant.assess(
            listOf(
                StageSample(RenderStage.MEASURE, allottedMs = 4.0, elapsedMs = 3.0),
                StageSample(RenderStage.LAYOUT, allottedMs = 8.0, elapsedMs = 7.0),
            ),
            budgetMs = 16.0,
        )
        assertTrue(state is FrameAccountState.OnTrack)
    }

    @Test
    fun `单阶段超支整帧守线为 StageOverrun，合计超预算为 FrameOverrun`() {
        val stageOver = RenderStageAccountant.assess(
            listOf(
                StageSample(RenderStage.MEASURE, allottedMs = 4.0, elapsedMs = 5.5),
                StageSample(RenderStage.LAYOUT, allottedMs = 8.0, elapsedMs = 4.0),
            ),
            budgetMs = 16.0,
        )
        assertTrue(stageOver is FrameAccountState.StageOverrun)

        val frameOver = RenderStageAccountant.assess(
            listOf(
                StageSample(RenderStage.MEASURE, allottedMs = 6.0, elapsedMs = 9.0),
                StageSample(RenderStage.LAYOUT, allottedMs = 6.0, elapsedMs = 9.0),
            ),
            budgetMs = 16.0,
        )
        assertTrue(frameOver is FrameAccountState.FrameOverrun)
    }

    @Test
    fun `非正预算落数据不足`() {
        val state = RenderStageAccountant.assess(
            listOf(StageSample(RenderStage.MEASURE, allottedMs = 4.0, elapsedMs = 3.0)),
            budgetMs = 0.0,
        )
        assertTrue(state is FrameAccountState.InsufficientData)
    }

    // ---------- 文本边界 ----------

    @Test
    fun `零长度与纯空白落空态`() {
        val zero = TextBoundaryResolver.resolve("", emptyList(), columnWidthCells = 10f, fontSizeSp = 18f)
        assertTrue(zero is BoundaryState.Empty)

        val blank = TextBoundaryResolver.resolve("   \n ", emptyList(), columnWidthCells = 10f, fontSizeSp = 18f)
        assertTrue(blank is BoundaryState.Empty)
    }

    @Test
    fun `词超列宽走裁切标记，CJK 超列宽按字硬断`() {
        val word = TextBoundaryResolver.resolve(
            "hello",
            listOf(BoundaryToken("hello", widthCells = 12f, breakKind = BreakKind.LATIN_WORD)),
            columnWidthCells = 10f,
            fontSizeSp = 18f,
        )
        assertTrue(word is BoundaryState.OverflowUnbreakable)
        assertEquals(OverflowPolicy.CLIP_MARK, (word as BoundaryState.OverflowUnbreakable).policy)

        val cjk = TextBoundaryResolver.resolve(
            "甲乙丙",
            listOf(BoundaryToken("甲乙丙", widthCells = 12f, breakKind = BreakKind.CJK_CHAR)),
            columnWidthCells = 10f,
            fontSizeSp = 18f,
        )
        assertTrue(cjk is BoundaryState.OverflowUnbreakable)
        assertEquals(OverflowPolicy.HARD_BREAK_CHAR, (cjk as BoundaryState.OverflowUnbreakable).policy)
    }

    @Test
    fun `令牌均不超列宽可移交断行，越界字号夹取并带回原值`() {
        val outcome = TextBoundaryResolver.resolveWithEvents(
            "甲乙",
            listOf(
                BoundaryToken("甲", widthCells = 3f, breakKind = BreakKind.CJK_CHAR),
                BoundaryToken("乙", widthCells = 3f, breakKind = BreakKind.CJK_CHAR),
            ),
            columnWidthCells = 10f,
            fontSizeSp = 30f,
        )
        assertTrue(outcome.state is BoundaryState.ClearToBreak)
        assertTrue(outcome.font is FontGuard.Clamped)
        val clamped = outcome.font as FontGuard.Clamped
        assertEquals(30f, clamped.originalSp, 1e-6f)
        assertEquals(TextBoundaryThresholds.FONT_SIZE_MAX, clamped.effectiveSp, 1e-6f)
    }

    @Test
    fun `非有限字号落拒绝`() {
        val state = TextBoundaryResolver.resolve(
            "甲乙",
            listOf(BoundaryToken("甲", 3f, BreakKind.CJK_CHAR)),
            columnWidthCells = 10f,
            fontSizeSp = Float.NaN,
        )
        assertTrue(state is BoundaryState.Rejected)
    }
}
