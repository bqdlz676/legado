package io.legado.app.core.compute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ViewportTurnArbiter] 可视页窗口与换页时机裁决单测（纯 JVM，只用 org.junit，
 * 不引 Android / ui 类型）。
 *
 * 覆盖面口径：单页 ≥1、双页 ≥1、竖排双列 ≥1、过阈值翻页 ≥2、未过回弹 ≥2、
 * 连翻合并 ≥2、跨章衔接 ≥2、下一页未就绪兜底 ≥1、空章空态 ≥1；每条用例标注
 * 「改坏哪条生产规则会让它红」。本文件不跑编译、不接渲染层、不读平台 API。
 *
 * 固定夹具口径：每页一条占位装配页（行清单 / 图版清单留空，本件不检视流带内容）；
 * 就绪态由章快照字段给出，预取结论集留空做兜底口径。
 */
class ViewportTurnArbiterTest {

    // ─────────────────────────── 夹具 ───────────────────────────

    private fun page(pageNumber: Int): LinePageAssembler.AssembledPage =
        LinePageAssembler.AssembledPage(
            pageNumber = pageNumber,
            lines = emptyList(),
            plates = emptyList(),
            startOffset = pageNumber * 10,
            endOffset = pageNumber * 10 + 10,
            orphanLine = false,
        )

    private fun chapter(
        id: String,
        pageCount: Int,
        readiness: ViewportTurnArbiter.ChapterReadiness = ViewportTurnArbiter.ChapterReadiness.READY,
        title: String = id,
        leadingBlankLines: Int = 0,
    ): ViewportTurnArbiter.ChapterSnapshot = ViewportTurnArbiter.ChapterSnapshot(
        chapterId = id,
        title = title,
        readiness = readiness,
        pages = List(pageCount) { page(it) },
        leadingBlankLines = leadingBlankLines,
    )

    private fun readiness(
        ready: Set<String> = emptySet(),
        pending: Set<String> = emptySet(),
    ): ViewportTurnArbiter.PrefetchReadiness =
        ViewportTurnArbiter.PrefetchReadiness(readyChapters = ready, pendingChapters = pending, abandoned = emptyMap())

    private fun position(chapterId: String, pageIndex: Int, offset: Int = 0) =
        ViewportTurnArbiter.ReadingPosition(chapterId, pageIndex, offset)

    private fun request(
        phase: ViewportTurnArbiter.GesturePhase,
        direction: ViewportTurnArbiter.TurnDirection,
        progress: Float = 1f,
        queuedForward: Int = 0,
        queuedBackward: Int = 0,
        column: ViewportTurnArbiter.ColumnTarget = ViewportTurnArbiter.ColumnTarget.BOTH,
    ) = ViewportTurnArbiter.TurnRequest(
        phase = phase,
        direction = direction,
        progress = progress,
        targetColumn = column,
        queuedForward = queuedForward,
        queuedBackward = queuedBackward,
    )

    /** 取 Mounted 分支；非 Mounted 态直接红，避免空断言。 */
    private fun asMounted(result: ViewportTurnArbiter.TurnVerdict): ViewportTurnArbiter.TurnVerdict.Mounted {
        assertTrue(result is ViewportTurnArbiter.TurnVerdict.Mounted)
        return result as ViewportTurnArbiter.TurnVerdict.Mounted
    }

    /** 取 Committed 分支；非 Committed 态直接红。 */
    private fun asCommitted(result: ViewportTurnArbiter.TurnVerdict): ViewportTurnArbiter.TurnVerdict.Committed {
        assertTrue(result is ViewportTurnArbiter.TurnVerdict.Committed)
        return result as ViewportTurnArbiter.TurnVerdict.Committed
    }

    /** 取 Bounced 分支；非 Bounced 态直接红。 */
    private fun asBounced(result: ViewportTurnArbiter.TurnVerdict): ViewportTurnArbiter.TurnVerdict.Bounced {
        assertTrue(result is ViewportTurnArbiter.TurnVerdict.Bounced)
        return result as ViewportTurnArbiter.TurnVerdict.Bounced
    }

    /** 取 Previewing 分支；非 Previewing 态直接红。 */
    private fun asPreviewing(result: ViewportTurnArbiter.TurnVerdict): ViewportTurnArbiter.TurnVerdict.Previewing {
        assertTrue(result is ViewportTurnArbiter.TurnVerdict.Previewing)
        return result as ViewportTurnArbiter.TurnVerdict.Previewing
    }

    /** 取 Held 分支；非 Held 态直接红。 */
    private fun asHeld(result: ViewportTurnArbiter.TurnVerdict): ViewportTurnArbiter.TurnVerdict.Held {
        assertTrue(result is ViewportTurnArbiter.TurnVerdict.Held)
        return result as ViewportTurnArbiter.TurnVerdict.Held
    }

    /** 取 EmptyState 分支；非空态直接红。 */
    private fun asEmpty(result: ViewportTurnArbiter.TurnVerdict): ViewportTurnArbiter.TurnVerdict.EmptyState {
        assertTrue(result is ViewportTurnArbiter.TurnVerdict.EmptyState)
        return result as ViewportTurnArbiter.TurnVerdict.EmptyState
    }

    /** 取 Unacceptable 分支；非非法态直接红。 */
    private fun asUnacceptable(result: ViewportTurnArbiter.TurnVerdict): ViewportTurnArbiter.TurnVerdict.Unacceptable {
        assertTrue(result is ViewportTurnArbiter.TurnVerdict.Unacceptable)
        return result as ViewportTurnArbiter.TurnVerdict.Unacceptable
    }

    // ─────────────────────────── 一、可视窗装配：单 / 双 / 双列 ───────────────────────────

    /** 单页版式：主槽一张，锚点页即渲染页；改坏 SINGLE 槽位角色映射会让它红。 */
    @Test
    fun `single mode mounts main slot at anchor page`() {
        val chapters = listOf(chapter("A", 3))
        val result = ViewportTurnArbiter.resolveWindow(
            position("A", 1), chapters, ViewportTurnArbiter.ViewMode.SINGLE, readiness(),
        )
        val window = asMounted(result).window
        assertEquals(1, window.slots.size)
        val slot = window.slots.first()
        assertEquals(ViewportTurnArbiter.SlotRole.MAIN, slot.role)
        assertEquals("A", slot.chapterId)
        assertEquals(1, slot.pageIndex)
        assertTrue(slot.ready)
        assertFalse(slot.placeholder)
    }

    /** 双页版式：偶数章内页成对，第 0 页坐右槽、左槽留白；改坏成对 / 留白口径会让它红。 */
    @Test
    fun `dual mode pairs facing pages and recto placeholder`() {
        val chapters = listOf(chapter("A", 4))

        val spread = asMounted(
            ViewportTurnArbiter.resolveWindow(
                position("A", 2), chapters, ViewportTurnArbiter.ViewMode.DUAL, readiness(),
            ),
        ).window
        assertEquals(2, spread.slots.size)
        assertEquals(ViewportTurnArbiter.SlotRole.LEFT, spread.slots[0].role)
        assertEquals(1, spread.slots[0].pageIndex)
        assertEquals(ViewportTurnArbiter.SlotRole.RIGHT, spread.slots[1].role)
        assertEquals(2, spread.slots[1].pageIndex)

        val first = asMounted(
            ViewportTurnArbiter.resolveWindow(
                position("A", 0), chapters, ViewportTurnArbiter.ViewMode.DUAL, readiness(),
            ),
        ).window
        assertTrue(first.slots[0].placeholder)
        assertEquals(ViewportTurnArbiter.SlotRole.RIGHT, first.slots[1].role)
        assertEquals(0, first.slots[1].pageIndex)
    }

    /** 对照双列：左列原书锚点页、右列对照书伴生页；伴生缺失右槽留白。改坏双列分槽会让它红。 */
    @Test
    fun `dual column mounts left original and right companion independently`() {
        val chapters = listOf(chapter("A", 3), chapter("B", 3))
        val result = ViewportTurnArbiter.resolveWindow(
            position("A", 1),
            chapters,
            ViewportTurnArbiter.ViewMode.VERTICAL_DUAL_COLUMN,
            readiness(),
            companionPosition = position("B", 2),
        )
        val window = asMounted(result).window
        assertEquals(2, window.slots.size)
        assertEquals(ViewportTurnArbiter.SlotRole.LEFT_COLUMN, window.slots[0].role)
        assertEquals("A", window.slots[0].chapterId)
        assertEquals(1, window.slots[0].pageIndex)
        assertEquals(ViewportTurnArbiter.SlotRole.RIGHT_COLUMN, window.slots[1].role)
        assertEquals("B", window.slots[1].chapterId)
        assertEquals(2, window.slots[1].pageIndex)

        val noCompanion = asMounted(
            ViewportTurnArbiter.resolveWindow(
                position("A", 1), chapters, ViewportTurnArbiter.ViewMode.VERTICAL_DUAL_COLUMN, readiness(),
            ),
        ).window
        assertTrue(noCompanion.slots[1].placeholder)
    }

    /** 对照双列右列独立翻页：右列前进一步，左列原页不动；改坏按列走查会让它红。 */
    @Test
    fun `dual column right column turns independently leaving left column intact`() {
        val chapters = listOf(chapter("A", 3), chapter("B", 4))
        val current = asMounted(
            ViewportTurnArbiter.resolveWindow(
                position("A", 1),
                chapters,
                ViewportTurnArbiter.ViewMode.VERTICAL_DUAL_COLUMN,
                readiness(),
                companionPosition = position("B", 1),
            ),
        ).window

        val result = ViewportTurnArbiter.arbitrate(
            current,
            request(
                ViewportTurnArbiter.GesturePhase.BUTTON,
                ViewportTurnArbiter.TurnDirection.FORWARD,
                column = ViewportTurnArbiter.ColumnTarget.RIGHT,
            ),
            chapters,
            ViewportTurnArbiter.ViewMode.VERTICAL_DUAL_COLUMN,
            readiness(),
            companionPosition = position("B", 1),
        )
        val committed = asCommitted(result)
        assertEquals("A", committed.window.slots[0].chapterId)
        assertEquals(1, committed.window.slots[0].pageIndex)
        assertEquals("B", committed.window.slots[1].chapterId)
        assertEquals(2, committed.window.slots[1].pageIndex)
    }

    // ─────────────────────────── 二、阈值闸：过阈翻页 / 未过回弹 ───────────────────────────

    /** 松手过阈：进度 ≥ 阈值落地下一页；改坏阈值比较方向会让它红。 */
    @Test
    fun `released above threshold commits next page`() {
        val chapters = listOf(chapter("A", 3))
        val current = asMounted(
            ViewportTurnArbiter.resolveWindow(
                position("A", 0), chapters, ViewportTurnArbiter.ViewMode.SINGLE, readiness(),
            ),
        ).window

        val result = ViewportTurnArbiter.arbitrate(
            current,
            request(ViewportTurnArbiter.GesturePhase.RELEASED, ViewportTurnArbiter.TurnDirection.FORWARD, progress = 0.6f),
            chapters,
            ViewportTurnArbiter.ViewMode.SINGLE,
            readiness(),
        )
        val committed = asCommitted(result)
        assertEquals(ViewportTurnArbiter.TurnDirection.FORWARD, committed.direction)
        assertEquals(1, committed.steps)
        assertEquals("A", committed.window.anchor.chapterId)
        assertEquals(1, committed.window.anchor.pageIndex)
    }

    /** 按钮跳页：直接过阈，不走进度阈值；改坏按钮相位直通口径会让它红。 */
    @Test
    fun `button next commits directly without threshold`() {
        val chapters = listOf(chapter("A", 3))
        val current = asMounted(
            ViewportTurnArbiter.resolveWindow(
                position("A", 1), chapters, ViewportTurnArbiter.ViewMode.SINGLE, readiness(),
            ),
        ).window

        val result = ViewportTurnArbiter.arbitrate(
            current,
            request(ViewportTurnArbiter.GesturePhase.BUTTON, ViewportTurnArbiter.TurnDirection.FORWARD),
            chapters,
            ViewportTurnArbiter.ViewMode.SINGLE,
            readiness(),
        )
        val committed = asCommitted(result)
        assertEquals(2, committed.window.anchor.pageIndex)
    }

    /** 松手未过阈：回弹原页，锚点不变；改坏回弹分支会让它红。 */
    @Test
    fun `released below threshold bounces to original page`() {
        val chapters = listOf(chapter("A", 3))
        val current = asMounted(
            ViewportTurnArbiter.resolveWindow(
                position("A", 1), chapters, ViewportTurnArbiter.ViewMode.SINGLE, readiness(),
            ),
        ).window

        val result = ViewportTurnArbiter.arbitrate(
            current,
            request(ViewportTurnArbiter.GesturePhase.RELEASED, ViewportTurnArbiter.TurnDirection.FORWARD, progress = 0.3f),
            chapters,
            ViewportTurnArbiter.ViewMode.SINGLE,
            readiness(),
        )
        val bounced = asBounced(result)
        assertEquals("A", bounced.window.anchor.chapterId)
        assertEquals(1, bounced.window.anchor.pageIndex)
    }

    /** 贴线未过阈（0.49）：仍回弹；改坏容差 / 阈值边界会让它红。 */
    @Test
    fun `released just below threshold still bounces`() {
        val chapters = listOf(chapter("A", 3))
        val current = asMounted(
            ViewportTurnArbiter.resolveWindow(
                position("A", 1), chapters, ViewportTurnArbiter.ViewMode.SINGLE, readiness(),
            ),
        ).window

        val result = ViewportTurnArbiter.arbitrate(
            current,
            request(ViewportTurnArbiter.GesturePhase.RELEASED, ViewportTurnArbiter.TurnDirection.BACKWARD, progress = 0.49f),
            chapters,
            ViewportTurnArbiter.ViewMode.SINGLE,
            readiness(),
        )
        asBounced(result)
        assertEquals(1, current.anchor.pageIndex)
    }

    /** 拖拽中未过阈：只出预览、不落地，窗保持原窗；改坏预览态窗保持口径会让它红。 */
    @Test
    fun `dragging below threshold previews without commit`() {
        val chapters = listOf(chapter("A", 3))
        val current = asMounted(
            ViewportTurnArbiter.resolveWindow(
                position("A", 1), chapters, ViewportTurnArbiter.ViewMode.SINGLE, readiness(),
            ),
        ).window

        val result = ViewportTurnArbiter.arbitrate(
            current,
            request(ViewportTurnArbiter.GesturePhase.DRAGGING, ViewportTurnArbiter.TurnDirection.FORWARD, progress = 0.4f),
            chapters,
            ViewportTurnArbiter.ViewMode.SINGLE,
            readiness(),
        )
        val preview = asPreviewing(result)
        assertFalse(preview.thresholdPassed)
        assertEquals(1, preview.window.anchor.pageIndex)
    }

    /** 拖拽中已过阈：预览标记过阈，松手将吸附；改坏过阈标记会让它红。 */
    @Test
    fun `dragging above threshold marks preview passed`() {
        val chapters = listOf(chapter("A", 3))
        val current = asMounted(
            ViewportTurnArbiter.resolveWindow(
                position("A", 1), chapters, ViewportTurnArbiter.ViewMode.SINGLE, readiness(),
            ),
        ).window

        val result = ViewportTurnArbiter.arbitrate(
            current,
            request(ViewportTurnArbiter.GesturePhase.DRAGGING, ViewportTurnArbiter.TurnDirection.FORWARD, progress = 0.7f),
            chapters,
            ViewportTurnArbiter.ViewMode.SINGLE,
            readiness(),
        )
        assertTrue(asPreviewing(result).thresholdPassed)
    }

    // ─────────────────────────── 三、快速连翻合并：不丢页不跳页 ───────────────────────────

    /** 连翻 3 次合并为一次三步跳转，落点恰为第 4 页（下标 3），中间页不丢不跳。 */
    @Test
    fun `coalesced three fast turns land exact third next page`() {
        val chapters = listOf(chapter("A", 6))
        val current = asMounted(
            ViewportTurnArbiter.resolveWindow(
                position("A", 0), chapters, ViewportTurnArbiter.ViewMode.SINGLE, readiness(),
            ),
        ).window

        val result = ViewportTurnArbiter.arbitrate(
            current,
            request(
                ViewportTurnArbiter.GesturePhase.TAP,
                ViewportTurnArbiter.TurnDirection.FORWARD,
                queuedForward = 2,
            ),
            chapters,
            ViewportTurnArbiter.ViewMode.SINGLE,
            readiness(),
        )
        val committed = asCommitted(result)
        assertEquals(3, committed.steps)
        assertEquals(3, committed.window.anchor.pageIndex)
    }

    /** 后向连翻合并：一次意图 + 队列后向 1，回退两页；改坏反向合并步数会让它红。 */
    @Test
    fun `coalesced backward turns land exact previous second page`() {
        val chapters = listOf(chapter("A", 6))
        val current = asMounted(
            ViewportTurnArbiter.resolveWindow(
                position("A", 3), chapters, ViewportTurnArbiter.ViewMode.SINGLE, readiness(),
            ),
        ).window

        val result = ViewportTurnArbiter.arbitrate(
            current,
            request(
                ViewportTurnArbiter.GesturePhase.BUTTON,
                ViewportTurnArbiter.TurnDirection.BACKWARD,
                queuedBackward = 1,
            ),
            chapters,
            ViewportTurnArbiter.ViewMode.SINGLE,
            readiness(),
        )
        val committed = asCommitted(result)
        assertEquals(-2, committed.steps)
        assertEquals(1, committed.window.anchor.pageIndex)
    }

    /** 超出合并硬顶的余量保留待翻队列，不丢请求；改坏余量截留会让它红。 */
    @Test
    fun `coalesce overflow retained as pending when blocked`() {
        val chapters = listOf(
            chapter("A", 2),
            chapter("B", 2, ViewportTurnArbiter.ChapterReadiness.PENDING),
        )
        val current = asMounted(
            ViewportTurnArbiter.resolveWindow(
                position("A", 1), chapters, ViewportTurnArbiter.ViewMode.SINGLE, readiness(),
            ),
        ).window

        val result = ViewportTurnArbiter.arbitrate(
            current,
            request(
                ViewportTurnArbiter.GesturePhase.TAP,
                ViewportTurnArbiter.TurnDirection.FORWARD,
                queuedForward = 5,
            ),
            chapters,
            ViewportTurnArbiter.ViewMode.SINGLE,
            readiness(),
        )
        val held = asHeld(result)
        // 原始 6 步：合并硬顶内 3 步 + 顶外余量 3；跨章即被 B 阻断，6 步全部保留待翻不丢页。
        assertEquals(6, held.pending.steps)
        assertEquals("B", held.pending.targetHint)
        assertEquals("A", held.window.anchor.chapterId)
    }

    /** 就绪章内超硬顶余量随 Committed 带回队列，不丢请求；改坏余量留痕会让它红。 */
    @Test
    fun `coalesce overflow retained in committed queue when pages ready`() {
        val chapters = listOf(chapter("A", 12))
        val current = asMounted(
            ViewportTurnArbiter.resolveWindow(
                position("A", 0), chapters, ViewportTurnArbiter.ViewMode.SINGLE, readiness(),
            ),
        ).window

        val result = ViewportTurnArbiter.arbitrate(
            current,
            request(
                ViewportTurnArbiter.GesturePhase.TAP,
                ViewportTurnArbiter.TurnDirection.FORWARD,
                queuedForward = 5,
            ),
            chapters,
            ViewportTurnArbiter.ViewMode.SINGLE,
            readiness(),
        )
        val committed = asCommitted(result)
        assertEquals(3, committed.steps)
        assertEquals(3, committed.queuedOverflow)
        assertEquals(3, committed.window.anchor.pageIndex)
    }

    // ─────────────────────────── 四、跨章衔接：不重复渲染同一页 ───────────────────────────

    /** 本章末页前向翻到下一章首页：crossed 留痕离开章，目标章首页不与离开页重复。 */
    @Test
    fun `forward last page hands off to next chapter first page`() {
        val chapters = listOf(chapter("A", 2), chapter("B", 3))
        val current = asMounted(
            ViewportTurnArbiter.resolveWindow(
                position("A", 1), chapters, ViewportTurnArbiter.ViewMode.SINGLE, readiness(),
            ),
        ).window

        val result = ViewportTurnArbiter.arbitrate(
            current,
            request(ViewportTurnArbiter.GesturePhase.BUTTON, ViewportTurnArbiter.TurnDirection.FORWARD),
            chapters,
            ViewportTurnArbiter.ViewMode.SINGLE,
            readiness(),
        )
        val committed = asCommitted(result)
        assertEquals("B", committed.window.anchor.chapterId)
        assertEquals(0, committed.window.anchor.pageIndex)
        assertTrue(committed.crossedChapters.contains("A"))
        // 衔接不重复：目标窗槽位不含离开页 A/1。
        assertFalse(committed.window.slots.any { it.chapterId == "A" })
    }

    /** 本章首页后向翻到上一章末页：落点为上一章末页，不重复渲染当前章首页。 */
    @Test
    fun `backward first page hands off to previous chapter last page`() {
        val chapters = listOf(chapter("A", 2), chapter("B", 3))
        val current = asMounted(
            ViewportTurnArbiter.resolveWindow(
                position("B", 0), chapters, ViewportTurnArbiter.ViewMode.SINGLE, readiness(),
            ),
        ).window

        val result = ViewportTurnArbiter.arbitrate(
            current,
            request(ViewportTurnArbiter.GesturePhase.BUTTON, ViewportTurnArbiter.TurnDirection.BACKWARD),
            chapters,
            ViewportTurnArbiter.ViewMode.SINGLE,
            readiness(),
        )
        val committed = asCommitted(result)
        assertEquals("A", committed.window.anchor.chapterId)
        assertEquals(1, committed.window.anchor.pageIndex)
        assertTrue(committed.crossedChapters.contains("B"))
        assertFalse(committed.window.slots.any { it.chapterId == "B" })
    }

    // ─────────────────────────── 五、未就绪兜底 / 空章空态 ───────────────────────────

    /** 下一章尚未装好：停留原页、给可读提示，待翻请求保留；改坏未就绪兜底会让它红（白屏）。 */
    @Test
    fun `next chapter pending holds original page with retained pending`() {
        val chapters = listOf(
            chapter("A", 2),
            chapter("B", 2, ViewportTurnArbiter.ChapterReadiness.PENDING),
        )
        val current = asMounted(
            ViewportTurnArbiter.resolveWindow(
                position("A", 1), chapters, ViewportTurnArbiter.ViewMode.SINGLE, readiness(),
            ),
        ).window

        val result = ViewportTurnArbiter.arbitrate(
            current,
            request(ViewportTurnArbiter.GesturePhase.RELEASED, ViewportTurnArbiter.TurnDirection.FORWARD, progress = 0.8f),
            chapters,
            ViewportTurnArbiter.ViewMode.SINGLE,
            readiness(),
        )
        val held = asHeld(result)
        assertEquals("A", held.window.anchor.chapterId)
        assertEquals(1, held.window.anchor.pageIndex)
        assertEquals(1, held.pending.steps)
        assertTrue(held.reason.contains("尚未装好"))
    }

    /** 空章跳过：锚点落在下一非空就绪章，空章记入 crossed 留痕；改坏空章跳过会让它红。 */
    @Test
    fun `empty chapter skipped to next non-empty chapter`() {
        val chapters = listOf(
            chapter("A", 0, ViewportTurnArbiter.ChapterReadiness.EMPTY),
            chapter("B", 3),
        )
        val result = ViewportTurnArbiter.resolveWindow(
            position("A", 0), chapters, ViewportTurnArbiter.ViewMode.SINGLE, readiness(),
        )
        val window = asMounted(result).window
        assertEquals("B", window.anchor.chapterId)
        assertEquals(0, window.anchor.pageIndex)
        assertTrue(window.crossedChapters.contains("A"))
    }

    /** 全书皆空：明确空态，不造占位页；改坏空态收口会让它红。 */
    @Test
    fun `all empty chapters resolve to explicit empty state`() {
        val chapters = listOf(
            chapter("A", 0, ViewportTurnArbiter.ChapterReadiness.EMPTY),
            chapter("B", 0, ViewportTurnArbiter.ChapterReadiness.EMPTY),
        )
        val result = ViewportTurnArbiter.resolveWindow(
            position("A", 0), chapters, ViewportTurnArbiter.ViewMode.SINGLE, readiness(),
        )
        val empty = asEmpty(result)
        assertTrue(empty.summary.isNotBlank())
    }

    // ─────────────────────────── 六、非法输入闸 ───────────────────────────

    /** 进度非有限值：拒入，不猜默认进度；改坏进度闸会让它红。 */
    @Test
    fun `non-finite progress rejected`() {
        val chapters = listOf(chapter("A", 3))
        val current = asMounted(
            ViewportTurnArbiter.resolveWindow(
                position("A", 0), chapters, ViewportTurnArbiter.ViewMode.SINGLE, readiness(),
            ),
        ).window
        val result = ViewportTurnArbiter.arbitrate(
            current,
            request(ViewportTurnArbiter.GesturePhase.BUTTON, ViewportTurnArbiter.TurnDirection.FORWARD, progress = Float.NaN),
            chapters,
            ViewportTurnArbiter.ViewMode.SINGLE,
            readiness(),
        )
        assertTrue(asUnacceptable(result).reason.isNotBlank())
    }

    /** 章标识重复：目录拓扑不唯一，拒入；改坏重复闸会让它红。 */
    @Test
    fun `duplicate chapter id rejected`() {
        val chapters = listOf(chapter("A", 2), chapter("A", 2))
        val result = ViewportTurnArbiter.resolveWindow(
            position("A", 0), chapters, ViewportTurnArbiter.ViewMode.SINGLE, readiness(),
        )
        assertTrue(asUnacceptable(result).reason.contains("重复"))
    }
}
