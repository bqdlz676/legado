package io.legado.app.core.bubble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BubbleSheetStint] 半屏抽屉态生命周期裁决单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源切片-02:21（关闭不留残余 / 半屏 ≤60% / 关闭一字不差）、:27（返回后位置不丢不重排）、
 * 切片-11:18（最大高度 60%）、:32（关闭后一字不差验收铁律）。每条用例标注「改坏哪条规则会
 * 让它红」。六种触发、两态往返、返回键对手势优先、横竖屏、朗读中关闭、切书强制还原、
 * 字段裁剪顺序各成组覆盖。
 */
class BubbleSheetStintTest {

    private val anchorA = AnchorKey(paragraphId = "p1", offset = 3, token = "晋")
    private val anchorB = AnchorKey(paragraphId = "p1", offset = 8, token = "郑庄公")

    /** 抽屉默认探测：标题 60dp + 详情 300dp；预算 = 1000 × 60% = 600dp，装得下。 */
    private fun fitSegments() = listOf(
        SegmentProbe(SheetSegment.HEADLINE, 60f, present = true),
        SegmentProbe(SheetSegment.DETAIL, 300f, present = true),
    )

    private fun req(
        current: SheetState = SheetState.CLOSED,
        trigger: SheetTrigger = SheetTrigger.TAP_SHORT_CONTENT,
        anchor: AnchorKey? = null,
        incoming: AnchorKey? = null,
        usableHeight: Float = 1000f,
        orientationChanged: Boolean = false,
        reading: Boolean = false,
        bookOrChapterChanged: Boolean = false,
        pageTurned: Boolean = false,
        gestureAlsoActive: Boolean = false,
        segments: List<SegmentProbe> = emptyList(),
    ) = StintRequest(
        current = current,
        trigger = trigger,
        anchor = anchor,
        incomingAnchor = incoming,
        usableHeight = usableHeight,
        scrollPosition = 0,
        orientationChanged = orientationChanged,
        reading = reading,
        bookOrChapterChanged = bookOrChapterChanged,
        pageTurned = pageTurned,
        gestureAlsoActive = gestureAlsoActive,
        segments = segments,
    )

    private fun asOpened(d: StintDecision): StintDecision.Opened {
        assertTrue("应落 Opened，实得 $d", d is StintDecision.Opened)
        return d as StintDecision.Opened
    }

    private fun asKept(d: StintDecision): StintDecision.Kept {
        assertTrue("应落 Kept，实得 $d", d is StintDecision.Kept)
        return d as StintDecision.Kept
    }

    private fun asExpanded(d: StintDecision): StintDecision.Expanded {
        assertTrue("应落 Expanded，实得 $d", d is StintDecision.Expanded)
        return d as StintDecision.Expanded
    }

    private fun asReanchored(d: StintDecision): StintDecision.Reanchored {
        assertTrue("应落 Reanchored，实得 $d", d is StintDecision.Reanchored)
        return d as StintDecision.Reanchored
    }

    private fun asClosed(d: StintDecision): StintDecision.Closed {
        assertTrue("应落 Closed，实得 $d", d is StintDecision.Closed)
        return d as StintDecision.Closed
    }

    private fun asForcedReset(d: StintDecision): StintDecision.ForcedReset {
        assertTrue("应落 ForcedReset，实得 $d", d is StintDecision.ForcedReset)
        return d as StintDecision.ForcedReset
    }

    // ---- 六种触发来源各至少一条 ----

    @Test
    fun `点短内容从关闭态开出贴字气泡`() {
        val d = BubbleSheetStint.arbitrate(
            req(trigger = SheetTrigger.TAP_SHORT_CONTENT, incoming = anchorA),
        )
        val opened = asOpened(d)
        assertEquals(SheetState.INLINE_BUBBLE, opened.next)
        assertEquals(anchorA, opened.anchor)
        assertTrue(opened.actions.isEmpty())
        assertFalse(opened.layout.applicable)
    }

    @Test
    fun `点长内容从关闭态进半屏抽屉并要滚动补偿`() {
        val d = BubbleSheetStint.arbitrate(
            req(
                trigger = SheetTrigger.TAP_LONG_CONTENT,
                incoming = anchorA,
                segments = fitSegments(),
            ),
        )
        val opened = asOpened(d)
        assertEquals(SheetState.DETAIL_SHEET, opened.next)
        assertTrue(opened.actions.contains(UpperAction.CompensateScroll))
        assertTrue(opened.layout.applicable)
        assertTrue(opened.layout.headlineKept)
    }

    @Test
    fun `关闭态二次点上滑无对象保持关闭`() {
        val d = BubbleSheetStint.arbitrate(req(trigger = SheetTrigger.SECONDARY_TAP_EXPAND))
        val kept = asKept(d)
        assertEquals(SheetState.CLOSED, kept.next)
        assertTrue(kept.actions.isEmpty())
    }

    @Test
    fun `关闭态返回键不吞并交还宿主`() {
        val d = BubbleSheetStint.arbitrate(req(trigger = SheetTrigger.BACK_PRESSED))
        val closed = asClosed(d)
        assertEquals(SheetState.CLOSED, closed.next)
        assertFalse(closed.consumeBack)
        assertTrue(closed.actions.isEmpty())
    }

    @Test
    fun `关闭态下滑手势保持关闭`() {
        val d = BubbleSheetStint.arbitrate(req(trigger = SheetTrigger.SWIPE_DOWN))
        val closed = asClosed(d)
        assertEquals(SheetState.CLOSED, closed.next)
        assertFalse(closed.consumeBack)
    }

    @Test
    fun `关闭态点空白保持关闭`() {
        val d = BubbleSheetStint.arbitrate(req(trigger = SheetTrigger.TAP_SCRIM))
        val closed = asClosed(d)
        assertEquals(SheetState.CLOSED, closed.next)
        assertTrue(closed.actions.isEmpty())
    }

    // ---- 两态往返 ----

    @Test
    fun `贴字气泡二次点上滑升级半屏抽屉`() {
        val d = BubbleSheetStint.arbitrate(
            req(
                current = SheetState.INLINE_BUBBLE,
                trigger = SheetTrigger.SECONDARY_TAP_EXPAND,
                anchor = anchorA,
                segments = fitSegments(),
            ),
        )
        val expanded = asExpanded(d)
        assertEquals(SheetState.DETAIL_SHEET, expanded.next)
        assertEquals(anchorA, expanded.anchor)
        assertTrue(expanded.actions.contains(UpperAction.CompensateScroll))
    }

    @Test
    fun `抽屉内点另一短词先还原旧锚点再回落贴字气泡`() {
        val d = BubbleSheetStint.arbitrate(
            req(
                current = SheetState.DETAIL_SHEET,
                trigger = SheetTrigger.TAP_SHORT_CONTENT,
                anchor = anchorA,
                incoming = anchorB,
            ),
        )
        val reanchored = asReanchored(d)
        assertEquals(SheetState.INLINE_BUBBLE, reanchored.next)
        assertEquals(anchorB, reanchored.anchor)
        assertTrue(reanchored.actions.contains(UpperAction.RestoreOriginal))
        assertTrue(reanchored.actions.contains(UpperAction.CompensateScroll))
    }

    @Test
    fun `抽屉返回键关闭并还原一字不差`() {
        val d = BubbleSheetStint.arbitrate(
            req(current = SheetState.DETAIL_SHEET, trigger = SheetTrigger.BACK_PRESSED, anchor = anchorA),
        )
        val closed = asClosed(d)
        assertEquals(SheetState.CLOSED, closed.next)
        assertTrue(closed.actions.contains(UpperAction.RestoreOriginal))
        assertEquals(AnchorRetention.RELEASED, closed.retention)
        assertNull(closed.anchor)
    }

    // ---- 返回键与手势冲突：返回键优先并吞并 ----

    @Test
    fun `同帧另有下滑手势时返回键分支优先吞并`() {
        val d = BubbleSheetStint.arbitrate(
            req(
                current = SheetState.INLINE_BUBBLE,
                trigger = SheetTrigger.BACK_PRESSED,
                anchor = anchorA,
                gestureAlsoActive = true,
            ),
        )
        val closed = asClosed(d)
        assertEquals(SheetState.CLOSED, closed.next)
        assertTrue(closed.consumeBack)
        assertTrue(closed.actions.contains(UpperAction.RestoreOriginal))
    }

    @Test
    fun `下滑手势关闭不吞并返回栈`() {
        val d = BubbleSheetStint.arbitrate(
            req(current = SheetState.DETAIL_SHEET, trigger = SheetTrigger.SWIPE_DOWN, anchor = anchorA),
        )
        val closed = asClosed(d)
        assertFalse(closed.consumeBack)
        assertTrue(closed.actions.contains(UpperAction.RestoreOriginal))
    }

    // ---- 横竖屏切换：态保留，锚点身份待复算 ----

    @Test
    fun `贴字气泡态横竖屏切换保持待复算`() {
        val d = BubbleSheetStint.arbitrate(
            req(
                current = SheetState.INLINE_BUBBLE,
                trigger = SheetTrigger.TAP_SHORT_CONTENT,
                anchor = anchorA,
                orientationChanged = true,
            ),
        )
        val kept = asKept(d)
        assertEquals(SheetState.INLINE_BUBBLE, kept.next)
        assertEquals(anchorA, kept.anchor)
        assertEquals(AnchorRetention.REPLAYABLE, kept.retention)
        assertTrue(kept.actions.isEmpty())
    }

    @Test
    fun `半屏抽屉态横竖屏切换保留待复算`() {
        val d = BubbleSheetStint.arbitrate(
            req(
                current = SheetState.DETAIL_SHEET,
                trigger = SheetTrigger.SWIPE_DOWN,
                anchor = anchorA,
                orientationChanged = true,
                segments = fitSegments(),
            ),
        )
        val kept = asKept(d)
        assertEquals(SheetState.DETAIL_SHEET, kept.next)
        assertEquals(AnchorRetention.REPLAYABLE, kept.retention)
        assertTrue(kept.layout.applicable)
    }

    // ---- 朗读中关闭：先暂停朗读 ----

    @Test
    fun `朗读中按返回键关闭并暂停朗读`() {
        val d = BubbleSheetStint.arbitrate(
            req(
                current = SheetState.DETAIL_SHEET,
                trigger = SheetTrigger.BACK_PRESSED,
                anchor = anchorA,
                reading = true,
            ),
        )
        val closed = asClosed(d)
        assertTrue(closed.actions.contains(UpperAction.PauseReading))
        assertTrue(closed.actions.contains(UpperAction.RestoreOriginal))
    }

    @Test
    fun `朗读中进抽屉先暂停朗读`() {
        val d = BubbleSheetStint.arbitrate(
            req(
                trigger = SheetTrigger.TAP_LONG_CONTENT,
                incoming = anchorA,
                reading = true,
                segments = fitSegments(),
            ),
        )
        val opened = asOpened(d)
        assertEquals(SheetState.DETAIL_SHEET, opened.next)
        assertTrue(opened.actions.contains(UpperAction.PauseReading))
    }

    // ---- 切书 / 切章：强制还原，不许残留 ----

    @Test
    fun `切章从抽屉态强制关闭并释放旧锚点`() {
        val d = BubbleSheetStint.arbitrate(
            req(
                current = SheetState.DETAIL_SHEET,
                trigger = SheetTrigger.SWIPE_DOWN,
                anchor = anchorA,
                bookOrChapterChanged = true,
                reading = true,
            ),
        )
        val reset = asForcedReset(d)
        assertEquals(SheetState.CLOSED, reset.next)
        assertEquals(AnchorRetention.RELEASED, reset.retention)
        assertNull(reset.anchor)
        assertTrue(reset.actions.contains(UpperAction.RestoreOriginal))
        assertTrue(reset.actions.contains(UpperAction.PauseReading))
    }

    @Test
    fun `切书覆盖优先于一切触发与态`() {
        val d = BubbleSheetStint.arbitrate(
            req(
                current = SheetState.INLINE_BUBBLE,
                trigger = SheetTrigger.TAP_LONG_CONTENT,
                anchor = anchorA,
                incoming = anchorB,
                bookOrChapterChanged = true,
            ),
        )
        assertTrue(d is StintDecision.ForcedReset)
        assertEquals(SheetState.CLOSED, d.next)
    }

    // ---- 字段放不下：裁剪顺序唯一 ----

    @Test
    fun `抽屉预算不足先砍注音再砍出处最后砍候选行`() {
        // 预算 = 200 × 60% = 120dp；标题 60 + 详情 60 正好占满，其余段依次被裁。
        val probes = listOf(
            SegmentProbe(SheetSegment.HEADLINE, 60f, present = true),
            SegmentProbe(SheetSegment.DETAIL, 60f, present = true),
            SegmentProbe(SheetSegment.CANDIDATES, 30f, present = true),
            SegmentProbe(SheetSegment.SOURCE, 30f, present = true),
            SegmentProbe(SheetSegment.PHONETIC, 30f, present = true),
        )
        val d = BubbleSheetStint.arbitrate(
            req(
                trigger = SheetTrigger.TAP_LONG_CONTENT,
                incoming = anchorA,
                usableHeight = 200f,
                segments = probes,
            ),
        )
        val opened = asOpened(d)
        assertEquals(listOf(SheetSegment.HEADLINE, SheetSegment.DETAIL), opened.layout.retained)
        assertEquals(
            listOf(SheetSegment.PHONETIC, SheetSegment.SOURCE, SheetSegment.CANDIDATES),
            opened.layout.pruned,
        )
        assertTrue(opened.layout.headlineKept)
    }

    @Test
    fun `标题段放不下不开抽屉降级贴字气泡`() {
        val probes = listOf(
            SegmentProbe(SheetSegment.HEADLINE, 0f, present = false),
            SegmentProbe(SheetSegment.DETAIL, 300f, present = true),
        )
        val d = BubbleSheetStint.arbitrate(
            req(trigger = SheetTrigger.TAP_LONG_CONTENT, incoming = anchorA, segments = probes),
        )
        val opened = asOpened(d)
        assertEquals(SheetState.INLINE_BUBBLE, opened.next)
        assertFalse(opened.layout.headlineKept)
    }

    // ---- 同词重复点：不叠加第二个半屏 ----

    @Test
    fun `抽屉内重复点同一词保持抽屉不叠加`() {
        val d = BubbleSheetStint.arbitrate(
            req(
                current = SheetState.DETAIL_SHEET,
                trigger = SheetTrigger.TAP_SHORT_CONTENT,
                anchor = anchorA,
                incoming = anchorA,
                segments = fitSegments(),
            ),
        )
        val kept = asKept(d)
        assertEquals(SheetState.DETAIL_SHEET, kept.next)
        assertEquals(anchorA, kept.anchor)
        assertTrue(kept.actions.isEmpty())
    }

    @Test
    fun `贴字气泡重复点同一词原位保持`() {
        val d = BubbleSheetStint.arbitrate(
            req(
                current = SheetState.INLINE_BUBBLE,
                trigger = SheetTrigger.TAP_SHORT_CONTENT,
                anchor = anchorA,
                incoming = anchorA,
            ),
        )
        val kept = asKept(d)
        assertEquals(SheetState.INLINE_BUBBLE, kept.next)
    }

    // ---- 翻页 / 滚动：关闭不留残余 ----

    @Test
    fun `翻页后气泡关闭且不回滚旧位置`() {
        val d = BubbleSheetStint.arbitrate(
            req(current = SheetState.INLINE_BUBBLE, trigger = SheetTrigger.TAP_SCRIM, anchor = anchorA, pageTurned = true),
        )
        val closed = asClosed(d)
        assertEquals(SheetState.CLOSED, closed.next)
        assertFalse(closed.actions.contains(UpperAction.RestoreOriginal))
        assertEquals(AnchorRetention.RELEASED, closed.retention)
    }

    // ---- 确定性与非法输入 ----

    @Test
    fun `同输入两次裁决逐字段相等`() {
        val request = req(
            current = SheetState.DETAIL_SHEET,
            trigger = SheetTrigger.BACK_PRESSED,
            anchor = anchorA,
            reading = true,
        )
        assertEquals(BubbleSheetStint.arbitrate(request), BubbleSheetStint.arbitrate(request))
    }

    @Test
    fun `可用高度非法落 Invalid 不补默认态`() {
        val d = BubbleSheetStint.arbitrate(
            req(trigger = SheetTrigger.TAP_LONG_CONTENT, incoming = anchorA, usableHeight = -1f),
        )
        assertTrue(d is StintDecision.Invalid)
        assertEquals(SheetState.CLOSED, d.next)
        assertTrue(d.actions.isEmpty())
        assertEquals(AnchorRetention.RELEASED, d.retention)
    }

    @Test
    fun `点按触发缺新锚点落 Invalid`() {
        val d = BubbleSheetStint.arbitrate(req(trigger = SheetTrigger.TAP_SHORT_CONTENT, incoming = null))
        assertTrue(d is StintDecision.Invalid)
    }
}
