package io.legado.app.core.bubble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BubbleTailOffsetFitter] 气泡尾尖水平偏移与对齐夹取单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖：居中不夹取、左侧边距夹取、右侧边距夹取、钉左内边线、钉右内边线、夹取量为零、
 * 压线内边线居中、压线右内边线居中、临界等宽可放下、拒绝九类（气泡宽非正 / 尖角宽非正 /
 * 尖角超气泡宽 / 可视区宽非正 / 边距为负 / 锚点出左 / 锚点出右 / 避让后仍越界）、字段回带、
 * 幂等、事件留痕、夹取事件留痕、钉侧别事件留痕、拒绝原因非空。每条用例标注「改坏哪条规则会让它红」。
 */
class BubbleTailOffsetFitterTest {

    /** 标准视口：宽 400dp、气泡宽 200dp、尖角宽 12dp、左右边距 12dp。 */
    private fun request(
        anchorCenterX: Float = 200f,
        bubbleWidth: Float = 200f,
        arrowWidth: Float = 12f,
        minMargin: Float = 12f,
        viewportWidth: Float = 400f,
    ) = BubbleTailOffsetRequest(
        anchorCenterX = anchorCenterX,
        bubbleWidth = bubbleWidth,
        arrowWidth = arrowWidth,
        minMargin = minMargin,
        viewportWidth = viewportWidth,
    )

    /** 取已计算态；非 Computed 直接判红，便于断言偏移与夹取标记。 */
    private fun computed(state: BubbleTailOffsetState): BubbleTailOffsetState.Computed {
        assertTrue("应为已计算态，实际 $state", state is BubbleTailOffsetState.Computed)
        return state as BubbleTailOffsetState.Computed
    }

    /** 取拒绝态；非 Rejected 直接判红，便于断言原因码。 */
    private fun rejected(state: BubbleTailOffsetState): BubbleTailOffsetState.Rejected {
        assertTrue("应为拒绝态，实际 $state", state is BubbleTailOffsetState.Rejected)
        return state as BubbleTailOffsetState.Rejected
    }

    /** 锚点居中、未触任何边距：气泡理想居中，尾尖居中对准，夹取量为零。改坏居中公式会让偏移或标记红。 */
    @Test
    fun `centered anchor no clamp`() {
        val state = computed(BubbleTailOffsetFitter.fit(request(anchorCenterX = 200f)))
        assertEquals(100f, state.bubbleLeft, EPS)
        assertEquals(300f, state.bubbleRight, EPS)
        assertEquals(100f, state.tailLocalX, EPS)
        assertEquals(200f, state.tailCenterX, EPS)
        assertEquals(BubbleTailSide.CENTER, state.tailSide)
        assertFalse("居中不应镜像", state.mirrored)
        assertFalse("居中不应被夹取", state.clamped)
        assertEquals(0f, state.clampDelta, EPS)
    }

    /** 锚点偏左：理想左边界越左边距，气泡夹回到左边距，尾尖仍在尖角内缩区间居中。改坏左夹取会让左边界红。 */
    @Test
    fun `anchor near left edge clamps bubble left`() {
        val state = computed(BubbleTailOffsetFitter.fit(request(anchorCenterX = 30f)))
        assertEquals(12f, state.bubbleLeft, EPS)
        assertEquals(188f, state.bubbleRight, EPS)
        assertEquals(18f, state.tailLocalX, EPS)
        assertEquals(30f, state.tailCenterX, EPS)
        assertEquals(BubbleTailSide.CENTER, state.tailSide)
        assertTrue("越左边距应被夹取", state.clamped)
        assertEquals(82f, state.clampDelta, EPS)
    }

    /** 锚点偏右：理想左边界越右边距，气泡夹回到右边距位，尾尖仍在尖角内缩区间居中。改坏右夹取会让右边界红。 */
    @Test
    fun `anchor near right edge clamps bubble right`() {
        val state = computed(BubbleTailOffsetFitter.fit(request(anchorCenterX = 380f)))
        assertEquals(188f, state.bubbleLeft, EPS)
        assertEquals(388f, state.bubbleRight, EPS)
        assertEquals(192f, state.tailLocalX, EPS)
        assertEquals(380f, state.tailCenterX, EPS)
        assertEquals(BubbleTailSide.CENTER, state.tailSide)
        assertTrue("越右边距应被夹取", state.clamped)
        assertEquals(-92f, state.clampDelta, EPS)
    }

    /** 尾尖越左内边线：钉到左侧尖角内边线并镜像；改坏左钉边线会让本地偏移或侧别红。 */
    @Test
    fun `tail pinned to left inset`() {
        val state = computed(
            BubbleTailOffsetFitter.fit(
                request(anchorCenterX = 20f, arrowWidth = 40f),
            ),
        )
        assertEquals(12f, state.bubbleLeft, EPS)
        assertEquals(20f, state.tailLocalX, EPS)
        assertEquals(32f, state.tailCenterX, EPS)
        assertEquals(BubbleTailSide.PINNED_LEFT, state.tailSide)
        assertTrue("钉左侧别应镜像", state.mirrored)
    }

    /** 尾尖越右内边线：钉到右侧尖角内边线并镜像；改坏右钉边线会让本地偏移或侧别红。 */
    @Test
    fun `tail pinned to right inset`() {
        val state = computed(
            BubbleTailOffsetFitter.fit(
                request(anchorCenterX = 380f, arrowWidth = 40f),
            ),
        )
        assertEquals(188f, state.bubbleLeft, EPS)
        assertEquals(180f, state.tailLocalX, EPS)
        assertEquals(368f, state.tailCenterX, EPS)
        assertEquals(BubbleTailSide.PINNED_RIGHT, state.tailSide)
        assertTrue("钉右侧别应镜像", state.mirrored)
    }

    /** 夹取量为零：未夹取时 clampDelta 必须逐位为零，不允许留下残留位移。改坏位移归零会让本测红。 */
    @Test
    fun `zero clamp delta leaves no residual shift`() {
        val state = computed(BubbleTailOffsetFitter.fit(request(anchorCenterX = 200f)))
        assertFalse(state.clamped)
        assertEquals(0f, state.clampDelta, EPS)
    }

    /** 压线左内边线：本地偏移恰等于半宽，临界不钉侧别，仍记居中。改坏临界判定会把居中误判成钉左。 */
    @Test
    fun `local x on left inset line stays centered`() {
        val state = computed(BubbleTailOffsetFitter.fit(request(anchorCenterX = 18f)))
        assertEquals(6f, state.tailLocalX, EPS)
        assertEquals(BubbleTailSide.CENTER, state.tailSide)
        assertFalse("压线不应镜像", state.mirrored)
    }

    /** 压线右内边线：本地偏移恰等于气泡宽减半宽，临界不钉侧别，仍记居中。改坏临界判定会误判成钉右。 */
    @Test
    fun `local x on right inset line stays centered`() {
        val state = computed(BubbleTailOffsetFitter.fit(request(anchorCenterX = 382f)))
        assertEquals(194f, state.tailLocalX, EPS)
        assertEquals(BubbleTailSide.CENTER, state.tailSide)
        assertFalse("压线不应镜像", state.mirrored)
    }

    /** 临界等宽：气泡宽加两边距恰等于可视区宽，区间缩到一点仍可放下。改坏临界越界判定会误拒。 */
    @Test
    fun `critical width plus margins equals viewport fits`() {
        val state = computed(
            BubbleTailOffsetFitter.fit(
                request(anchorCenterX = 112f, viewportWidth = 224f),
            ),
        )
        assertEquals(12f, state.bubbleLeft, EPS)
        assertEquals(212f, state.bubbleRight, EPS)
        assertEquals(100f, state.tailLocalX, EPS)
        assertEquals(BubbleTailSide.CENTER, state.tailSide)
    }

    /** 气泡宽为零：没有宽度基准，拒绝 BUBBLE_WIDTH_NON_POSITIVE。改坏宽闸会放行零宽气泡。 */
    @Test
    fun `zero bubble width rejected`() {
        val state = rejected(BubbleTailOffsetFitter.fit(request(bubbleWidth = 0f)))
        assertEquals(BubbleTailOffsetRejectReason.BUBBLE_WIDTH_NON_POSITIVE, state.reasonCode)
    }

    /** 气泡宽为负：拒绝 BUBBLE_WIDTH_NON_POSITIVE。 */
    @Test
    fun `negative bubble width rejected`() {
        val state = rejected(BubbleTailOffsetFitter.fit(request(bubbleWidth = -10f)))
        assertEquals(BubbleTailOffsetRejectReason.BUBBLE_WIDTH_NON_POSITIVE, state.reasonCode)
    }

    /** 尖角宽为零：没有内缩半宽基准，拒绝 ARROW_WIDTH_NON_POSITIVE。 */
    @Test
    fun `zero arrow width rejected`() {
        val state = rejected(BubbleTailOffsetFitter.fit(request(arrowWidth = 0f)))
        assertEquals(BubbleTailOffsetRejectReason.ARROW_WIDTH_NON_POSITIVE, state.reasonCode)
    }

    /** 尖角宽超气泡宽：内缩区间为空，拒绝 ARROW_WIDTH_EXCEEDS_BUBBLE。 */
    @Test
    fun `arrow wider than bubble rejected`() {
        val state = rejected(
            BubbleTailOffsetFitter.fit(request(bubbleWidth = 120f, arrowWidth = 200f)),
        )
        assertEquals(BubbleTailOffsetRejectReason.ARROW_WIDTH_EXCEEDS_BUBBLE, state.reasonCode)
    }

    /** 可视区宽为零：拒绝 VIEWPORT_WIDTH_NON_POSITIVE。 */
    @Test
    fun `zero viewport width rejected`() {
        val state = rejected(BubbleTailOffsetFitter.fit(request(viewportWidth = 0f)))
        assertEquals(BubbleTailOffsetRejectReason.VIEWPORT_WIDTH_NON_POSITIVE, state.reasonCode)
    }

    /** 最小边距为负：拒绝 MIN_MARGIN_NEGATIVE。 */
    @Test
    fun `negative min margin rejected`() {
        val state = rejected(BubbleTailOffsetFitter.fit(request(minMargin = -1f)))
        assertEquals(BubbleTailOffsetRejectReason.MIN_MARGIN_NEGATIVE, state.reasonCode)
    }

    /** 锚点越出左边界：拒绝 ANCHOR_OUTSIDE_VIEWPORT。 */
    @Test
    fun `anchor left of viewport rejected`() {
        val state = rejected(BubbleTailOffsetFitter.fit(request(anchorCenterX = -1f)))
        assertEquals(BubbleTailOffsetRejectReason.ANCHOR_OUTSIDE_VIEWPORT, state.reasonCode)
    }

    /** 锚点越出右边界：拒绝 ANCHOR_OUTSIDE_VIEWPORT。 */
    @Test
    fun `anchor right of viewport rejected`() {
        val state = rejected(BubbleTailOffsetFitter.fit(request(anchorCenterX = 401f)))
        assertEquals(BubbleTailOffsetRejectReason.ANCHOR_OUTSIDE_VIEWPORT, state.reasonCode)
    }

    /** 左右避让后仍越界：气泡宽加两边距超可视区宽，拒绝 UNFITTABLE_AFTER_MARGIN_FIT。 */
    @Test
    fun `unfittable after margin fit rejected`() {
        val state = rejected(
            BubbleTailOffsetFitter.fit(request(viewportWidth = 200f, bubbleWidth = 200f)),
        )
        assertEquals(BubbleTailOffsetRejectReason.UNFITTABLE_AFTER_MARGIN_FIT, state.reasonCode)
    }

    /** 输入字段原样回带：结论 Computed 须带回锚点、宽、尖角宽、边距与视口宽。改坏回带会让字段比对红。 */
    @Test
    fun `request fields echoed back`() {
        val state = computed(
            BubbleTailOffsetFitter.fit(
                request(anchorCenterX = 60f, bubbleWidth = 180f, arrowWidth = 10f, minMargin = 8f),
            ),
        )
        assertEquals(60f, state.anchorCenterX, EPS)
        assertEquals(180f, state.bubbleWidth, EPS)
        assertEquals(10f, state.arrowWidth, EPS)
        assertEquals(8f, state.minMargin, EPS)
        assertEquals(400f, state.viewportWidth, EPS)
    }

    /** 幂等：同一请求两次计算，状态字段与事件清单逐项相等。改坏纯函数性（残留跨调用状态）会让本测红。 */
    @Test
    fun `repeated fit is identical`() {
        val req = request(anchorCenterX = 77f)
        val first = BubbleTailOffsetFitter.fitWithEvents(req)
        val second = BubbleTailOffsetFitter.fitWithEvents(req)
        assertEquals(first.state, second.state)
        assertEquals(first.events, second.events)
    }

    /** 事件留痕：清单非空且末条为落定记录；改坏事件收口会让末条类型红。 */
    @Test
    fun `events end with recorded state`() {
        val outcome = BubbleTailOffsetFitter.fitWithEvents(request())
        assertTrue("事件清单不应为空", outcome.events.isNotEmpty())
        val last = outcome.events.last()
        assertTrue("末条应为 OffsetRecorded，实际 $last", last is BubbleTailOffsetEvent.OffsetRecorded)
    }

    /** 夹取事件留痕：被边距夹取时清单须含 BubbleClamped 节点，记录夹取前后左边界与夹取量。 */
    @Test
    fun `clamped outcome records clamp event`() {
        val outcome = BubbleTailOffsetFitter.fitWithEvents(request(anchorCenterX = 30f))
        val clampEvent = outcome.events.filterIsInstance<BubbleTailOffsetEvent.BubbleClamped>()
        assertEquals("应恰有一条夹取事件", 1, clampEvent.size)
        assertEquals(-70f, clampEvent.first().beforeLeft, EPS)
        assertEquals(12f, clampEvent.first().afterLeft, EPS)
        assertEquals(82f, clampEvent.first().clampDelta, EPS)
    }

    /** 钉侧别事件留痕：钉左时清单须含 TailPinnedLeft 节点；改坏事件分支会让节点类型红。 */
    @Test
    fun `pinned left outcome records pin event`() {
        val outcome = BubbleTailOffsetFitter.fitWithEvents(
            request(anchorCenterX = 20f, arrowWidth = 40f),
        )
        val pinEvent = outcome.events.filterIsInstance<BubbleTailOffsetEvent.TailPinnedLeft>()
        assertEquals("应恰有一条钉左事件", 1, pinEvent.size)
        assertEquals(20f, pinEvent.first().localX, EPS)
    }

    /** 拒绝原因非空：拒绝态须回源到非法维度与实测取值，不允许空串冒充原因。改坏原因留痕会让本测红。 */
    @Test
    fun `rejected reason is non-empty`() {
        val state = rejected(BubbleTailOffsetFitter.fit(request(bubbleWidth = 0f)))
        assertTrue("拒绝原因不应为空", state.reason.isNotBlank())
    }

    private companion object {
        /** 浮点断言容差（dp）：与计算器内 [BubbleTailOffsetBudget.FIT_EPSILON] 同量级。 */
        const val EPS: Float = 1e-4f
    }
}
