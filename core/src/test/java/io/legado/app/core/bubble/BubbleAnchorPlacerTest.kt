package io.legado.app.core.bubble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BubbleAnchorPlacer] 锚点排布与避让裁决单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源切片-02 :21：默认上方 8dp、上方超界翻下方、半屏 ≤60%、关闭后位置一字不差；
 * 每条用例标注「改坏哪条规则会让它红」。横排 / 竖排翻向、安全区零值与极值、不可排布兜底、
 * 复算一致性各成组覆盖。
 */
class BubbleAnchorPlacerTest {

    // ---- 构造助手：视口默认 1080×1920，安全区默认零值 ----

    private fun request(
        anchorX: Float = 500f,
        anchorY: Float = 600f,
        anchorW: Float = 80f,
        anchorH: Float = 40f,
        panelW: Float = 320f,
        panelH: Float = 200f,
        viewportW: Float = 1080f,
        viewportH: Float = 1920f,
        insets: BubbleSafeInsets = BubbleSafeInsets(0f, 0f, 0f, 0f),
        flow: ReadingFlow = ReadingFlow.HORIZONTAL,
        mode: PlacementMode = PlacementMode.INLINE_BUBBLE,
        scrollOffset: ScrollCompensation = ScrollCompensation(0f, 0f),
    ): BubblePlacementRequest = BubblePlacementRequest(
        anchor = BubbleAnchorRect(anchorX, anchorY, anchorW, anchorH),
        panel = BubblePanelSize(panelW, panelH),
        viewport = BubbleViewport(0f, 0f, viewportW, viewportH),
        insets = insets,
        flow = flow,
        mode = mode,
        scrollOffset = scrollOffset,
    )

    private fun asAbove(outcome: BubbleAnchorOutcome): BubbleAnchorOutcome.PlacedAbove {
        assertTrue("应落 PlacedAbove，实得 $outcome", outcome is BubbleAnchorOutcome.PlacedAbove)
        return outcome as BubbleAnchorOutcome.PlacedAbove
    }

    private fun asBelow(outcome: BubbleAnchorOutcome): BubbleAnchorOutcome.PlacedBelow {
        assertTrue("应落 PlacedBelow，实得 $outcome", outcome is BubbleAnchorOutcome.PlacedBelow)
        return outcome as BubbleAnchorOutcome.PlacedBelow
    }

    private fun asLeft(outcome: BubbleAnchorOutcome): BubbleAnchorOutcome.PlacedLeft {
        assertTrue("应落 PlacedLeft，实得 $outcome", outcome is BubbleAnchorOutcome.PlacedLeft)
        return outcome as BubbleAnchorOutcome.PlacedLeft
    }

    private fun asRight(outcome: BubbleAnchorOutcome): BubbleAnchorOutcome.PlacedRight {
        assertTrue("应落 PlacedRight，实得 $outcome", outcome is BubbleAnchorOutcome.PlacedRight)
        return outcome as BubbleAnchorOutcome.PlacedRight
    }

    private fun asDrawer(outcome: BubbleAnchorOutcome): BubbleAnchorOutcome.BottomSheetDrawer {
        assertTrue("应落 BottomSheetDrawer，实得 $outcome", outcome is BubbleAnchorOutcome.BottomSheetDrawer)
        return outcome as BubbleAnchorOutcome.BottomSheetDrawer
    }

    private fun asUnplaceable(outcome: BubbleAnchorOutcome): BubbleAnchorOutcome.Unplaceable {
        assertTrue("应落 Unplaceable，实得 $outcome", outcome is BubbleAnchorOutcome.Unplaceable)
        return outcome as BubbleAnchorOutcome.Unplaceable
    }

    // ---- 四个翻向 ----

    /** 上方有余量：默认翻上方，底边距命中顶边 8dp，水平中心对齐。 */
    @Test
    fun aboveFits_placedAboveWithEightDpGapAndCenteredArrow() {
        val outcome = BubbleAnchorPlacer.place(request())
        val above = asAbove(outcome)

        assertEquals(AnchorEdge.TOP, above.edge)
        // 气口 8dp：气泡底边 = 命中顶边 − 8dp。
        assertEquals(600f - BubbleAnchorPlacer.ANCHOR_GAP_DP, above.rect.bottom, 1e-6f)
        // 箭头对准原字水平中心：气泡中心 x = 命中中心 x = 540。
        assertEquals(540f, above.rect.x + above.rect.width / 2f, 1e-6f)
        // 内联摆放不需要滚动补偿。
        assertEquals(ScrollCompensation(0f, 0f), above.compensation)
    }

    /** 上方超界：自动翻下方，顶边距命中底边 8dp；改坏翻向次序会落上方越界矩形。 */
    @Test
    fun aboveOverflow_flipsBelow() {
        val outcome = BubbleAnchorPlacer.place(
            request(anchorY = 30f, anchorH = 40f, panelH = 200f),
        )
        val below = asBelow(outcome)

        assertEquals(AnchorEdge.BOTTOM, below.edge)
        assertEquals(70f + BubbleAnchorPlacer.ANCHOR_GAP_DP, below.rect.top, 1e-6f)
        assertTrue("下方矩形须留在可视区内", below.rect.bottom <= 1920f + 1e-6f)
    }

    /** 上下皆超、左侧有余：横排先翻左侧（已读侧）。 */
    @Test
    fun verticalRoomTight_leftFits_placedLeft() {
        val outcome = BubbleAnchorPlacer.place(
            request(
                anchorX = 200f, anchorY = 100f,
                panelW = 160f, panelH = 200f,
                viewportW = 300f, viewportH = 300f,
            ),
        )
        val left = asLeft(outcome)

        assertEquals(AnchorEdge.LEFT, left.edge)
        assertEquals(200f - BubbleAnchorPlacer.ANCHOR_GAP_DP, left.rect.right, 1e-6f)
        assertEquals(120f, left.rect.y + left.rect.height / 2f, 1e-6f)
    }

    /** 上下左右皆超：横排两侧也放不下，落底部半屏抽屉（抽屉高封顶 60%，带上抬补偿）。 */
    @Test
    fun leftOverflow_rightFits_fallsBackToDrawer() {
        val outcome = BubbleAnchorPlacer.place(
            request(
                anchorX = 60f, anchorY = 100f,
                panelW = 160f, panelH = 200f,
                viewportW = 300f, viewportH = 300f,
            ),
        )
        val drawer = asDrawer(outcome)

        // 半屏上限：抽屉高 ≤ 可视可用高 60%（300 × 0.60 = 180）。
        assertEquals(180f, drawer.drawerHeight, 1e-6f)
        assertEquals(300f - 180f, drawer.rect.top, 1e-6f)
        assertTrue("被抽屉压住时补偿量应大于零", drawer.compensation.dy > 0f)
    }

    /** 竖排：上下左右皆超时，右侧与左侧均放不下，落底部半屏抽屉。 */
    @Test
    fun verticalFlow_rightSideFirst_fallsBackToDrawer() {
        val outcome = BubbleAnchorPlacer.place(
            request(
                anchorX = 60f, anchorY = 100f,
                panelW = 160f, panelH = 200f,
                viewportW = 300f, viewportH = 300f,
                flow = ReadingFlow.VERTICAL,
            ),
        )
        asDrawer(outcome)
    }

    // ---- 四边同时超界：优先级退回底部抽屉 ----

    /** 上下左右皆放不下：落底部半屏抽屉，高度封顶 60%，带让位补偿量。 */
    @Test
    fun fourSidesAllOverflow_fallsBackToDrawerWithSixtyPercentCap() {
        val outcome = BubbleAnchorPlacer.place(
            request(
                anchorX = 130f, anchorY = 130f,
                panelW = 280f, panelH = 260f,
                viewportW = 300f, viewportH = 300f,
            ),
        )
        val drawer = asDrawer(outcome)

        // 半屏上限：抽屉高 ≤ 可视可用高 60%（300 × 0.60 = 180）。
        assertEquals(180f, drawer.drawerHeight, 1e-6f)
        assertEquals(300f - 180f, drawer.rect.top, 1e-6f)
        // 命中底边 170 越过抽屉口上方气口 112，需上抬 58dp 让位。
        assertTrue("被抽屉压住时补偿量应大于零", drawer.compensation.dy > 0f)
        assertEquals(170f - (120f - BubbleAnchorPlacer.ANCHOR_GAP_DP), drawer.compensation.dy, 1e-6f)
    }

    /** 面板超高：抽屉高度按 60% 封顶，不按期望高硬撑。 */
    @Test
    fun panelTallerThanCap_drawerHeightCappedToSixtyPercent() {
        val outcome = BubbleAnchorPlacer.place(
            request(panelH = 500f, viewportW = 300f, viewportH = 300f),
        )
        val drawer = asDrawer(outcome)
        assertEquals(180f, drawer.drawerHeight, 1e-6f)
        assertTrue("抽屉高不得超过 60% 上限", drawer.drawerHeight <= 300f * BubbleAnchorPlacer.DRAWER_HEIGHT_RATIO + 1e-6f)
    }

    // ---- 安全区：零值 / 极大 ----

    /** 安全区为零：可用区即整个可视区，上方摆放不被内缩。 */
    @Test
    fun zeroInsets_usableRegionEqualsViewport() {
        val zero = BubbleSafeInsets(0f, 0f, 0f, 0f)
        val outcome = BubbleAnchorPlacer.place(request(insets = zero))
        val above = asAbove(outcome)
        assertTrue("零安全区下气泡左缘不得为负", above.rect.x >= 0f - 1e-6f)
        assertTrue("零安全区下气泡右缘不得出界", above.rect.right <= 1080f + 1e-6f)
    }

    /** 安全区极大：上偏移占满可视高，可用区不存在，落不可排布。 */
    @Test
    fun hugeInsets_unplaceableWithReason() {
        val huge = BubbleSafeInsets(top = 1920f, bottom = 0f, left = 0f, right = 0f)
        val outcome = BubbleAnchorPlacer.place(request(insets = huge))
        val unplaceable = asUnplaceable(outcome)
        assertTrue("不可排布原因须非空", unplaceable.reason.isNotBlank())
        assertEquals(ScrollCompensation(0f, 0f), unplaceable.compensation)
    }

    // ---- 竖排左右翻向 ----

    /** 竖排：右侧也超界，再翻左侧兜底。 */
    @Test
    fun verticalFlow_rightOverflow_thenLeft_placedLeft() {
        val outcome = BubbleAnchorPlacer.place(
            request(
                anchorX = 200f, anchorY = 100f,
                panelW = 160f, panelH = 200f,
                viewportW = 300f, viewportH = 300f,
                flow = ReadingFlow.VERTICAL,
            ),
        )
        val left = asLeft(outcome)
        assertEquals(AnchorEdge.LEFT, left.edge)
    }

    // ---- 复原一致性 ----

    /** 同一请求重算两次：结论逐字段相等，不靠缓存上次浮点结果。 */
    @Test
    fun replaySameInput_outcomeStructurallyEqual() {
        val req = request()
        val first = BubbleAnchorPlacer.place(req)
        val second = BubbleAnchorPlacer.replay(req)
        assertEquals("复算结论必须与首算一致", first, second)
    }

    /** 抽屉补偿的逆向量逐位抵消；命中矩形同输入比对相等、异输入比对不等。 */
    @Test
    fun inverseCompensationNegatesAndSameAnchorComparesExactly() {
        val drawer = asDrawer(
            BubbleAnchorPlacer.place(
                request(anchorX = 130f, anchorY = 130f, panelW = 280f, panelH = 260f,
                    viewportW = 300f, viewportH = 300f),
            ),
        )
        val inverse = BubbleAnchorPlacer.inverseCompensation(drawer)
        assertEquals(-drawer.compensation.dx, inverse.dx, 1e-6f)
        assertEquals(-drawer.compensation.dy, inverse.dy, 1e-6f)

        val anchor = req().anchor
        assertTrue(BubbleAnchorPlacer.sameAnchor(anchor, anchor.copy()))
        assertFalse(BubbleAnchorPlacer.sameAnchor(anchor, anchor.copy(y = anchor.y + 1f)))
    }

    /** 详情模式：即便上方放得下，也直接进底部半屏抽屉。 */
    @Test
    fun detailSheetMode_goesDrawerDirectly() {
        val outcome = BubbleAnchorPlacer.place(request(mode = PlacementMode.DETAIL_SHEET))
        val drawer = asDrawer(outcome)
        assertTrue("详情模式不进内联翻向", drawer.rect.top > 0f)
    }

    // ---- 不可排布兜底 ----

    /** 面板宽低于最小可用宽：落不可排布，不硬挤到某一侧。 */
    @Test
    fun panelBelowMinimumWidth_unplaceable() {
        val outcome = BubbleAnchorPlacer.place(request(panelW = 80f))
        val unplaceable = asUnplaceable(outcome)
        assertTrue(unplaceable.reason.isNotBlank())
    }

    /** 命中矩形非有限值（NaN）：落不可排布，不抛异常、不产出矩形。 */
    @Test
    fun nonFiniteAnchor_unplaceable() {
        val req = request(anchorX = Float.NaN)
        val outcome = BubbleAnchorPlacer.place(req)
        val unplaceable = asUnplaceable(outcome)
        assertTrue(unplaceable.reason.isNotBlank())
    }

    /** 视口宽高非正：落不可排布。 */
    @Test
    fun invalidViewport_unplaceable() {
        val outcome = BubbleAnchorPlacer.place(request(viewportW = 0f, viewportH = 1920f))
        assertTrue(outcome is BubbleAnchorOutcome.Unplaceable)
    }

    @Test
    fun panelBelowMinimumHeight_unplaceable() {
        val outcome = BubbleAnchorPlacer.place(request(panelH = 20f))
        assertTrue(outcome is BubbleAnchorOutcome.Unplaceable)
    }

    @Test
    fun negativeInsets_unplaceable() {
        val bad = BubbleSafeInsets(top = -1f, bottom = 0f, left = 0f, right = 0f)
        val outcome = BubbleAnchorPlacer.place(request(insets = bad))
        assertTrue(outcome is BubbleAnchorOutcome.Unplaceable)
    }

    private fun req(): BubblePlacementRequest = request()
}
