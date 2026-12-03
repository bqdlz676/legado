package io.legado.app.core.bubble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BubbleImageFitter] 气泡内图片占位尺寸计算单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖：常规比例不夹取、竖长图触最大高度、横宽图触容器宽、触最小高度托底、极端宽比标记、极端高比
 * 标记、恰为阈值不夹取、原始宽 0 拒绝、原始高 0 拒绝、容器宽非正拒绝、最大高度非正拒绝、最小高度
 * 为负拒绝、最小大于最大拒绝、超尺寸上限拒绝、取整 half-up 断言、幂等、事件留痕、窄图不放大、
 * 大样本 50 组比例抽样。每条用例标注「改坏哪条规则会让它红」。
 */
class BubbleImageFitterTest {

    /** 标准容器：可用宽 300px、最大高 400px、最小高 80px。 */
    private fun request(
        originalWidth: Int = 300,
        originalHeight: Int = 200,
        containerWidth: Int = 300,
        maxHeight: Int = 400,
        minHeight: Int = 80,
    ) = BubbleImageFitRequest(
        originalWidth = originalWidth,
        originalHeight = originalHeight,
        containerWidth = containerWidth,
        maxHeight = maxHeight,
        minHeight = minHeight,
    )

    /** 取已计算态；非 Computed 直接判红，便于断言占位宽高与夹取标记。 */
    private fun computed(state: BubbleImageFitState): BubbleImageFitState.Computed {
        assertTrue("应为已计算态，实际 $state", state is BubbleImageFitState.Computed)
        return state as BubbleImageFitState.Computed
    }

    /** 取拒绝态；非 Rejected 直接判红，便于断言原因码。 */
    private fun rejected(state: BubbleImageFitState): BubbleImageFitState.Rejected {
        assertTrue("应为拒绝态，实际 $state", state is BubbleImageFitState.Rejected)
        return state as BubbleImageFitState.Rejected
    }

    /** 常规比例、未触任何边界：占位保持等比原尺寸，不夹取、方向 NONE。改坏缩放宽高比会让宽高或标记红。 */
    @Test
    fun `normal ratio no clamp`() {
        val state = computed(BubbleImageFitter.fit(request(300, 200)))
        assertEquals(300, state.placeholderWidth)
        assertEquals(200, state.placeholderHeight)
        assertFalse("常规比例不应被夹取", state.clamped)
        assertEquals(BubbleImageClampDirection.NONE, state.direction)
    }

    /** 竖长图：换算高超最大高度，按最大高度反算宽度，高向夹取。改坏压限反算会让宽高或方向红。 */
    @Test
    fun `tall image hits max height`() {
        val state = computed(BubbleImageFitter.fit(request(200, 800, maxHeight = 400)))
        assertEquals(100, state.placeholderWidth)
        assertEquals(400, state.placeholderHeight)
        assertTrue("触最大高度应为夹取", state.clamped)
        assertEquals(BubbleImageClampDirection.BY_HEIGHT, state.direction)
    }

    /** 横宽图：原图宽于容器宽，等比缩到容器宽，宽向夹取。改坏容器宽压限会让宽或方向红。 */
    @Test
    fun `wide image hits container width`() {
        val state = computed(BubbleImageFitter.fit(request(900, 300, containerWidth = 300)))
        assertEquals(300, state.placeholderWidth)
        assertEquals(100, state.placeholderHeight)
        assertTrue("触容器宽应为夹取", state.clamped)
        assertEquals(BubbleImageClampDirection.BY_WIDTH, state.direction)
    }

    /** 矮图：换算高低于最小高度，按最小高度反算宽度托底，高向夹取。改坏托底反算会让高或方向红。 */
    @Test
    fun `short image hits min height`() {
        val state = computed(BubbleImageFitter.fit(request(200, 60, minHeight = 80)))
        assertEquals(80, state.placeholderHeight)
        assertTrue("触最小高度应为夹取", state.clamped)
        assertEquals(BubbleImageClampDirection.BY_HEIGHT, state.direction)
    }

    /** 极端宽比（20:1）：结果宽 / 高超阈值，记横宽长条方向 EXTREME_WIDE。改坏长条判定会让方向红。 */
    @Test
    fun `extreme wide ratio marked`() {
        val state = computed(
            BubbleImageFitter.fit(request(1600, 80, containerWidth = 400, maxHeight = 400, minHeight = 0)),
        )
        assertEquals(400, state.placeholderWidth)
        assertEquals(20, state.placeholderHeight)
        assertTrue("极端宽比应为夹取", state.clamped)
        assertEquals(BubbleImageClampDirection.EXTREME_WIDE, state.direction)
    }

    /** 极端高比（20:1）：结果高 / 宽超阈值，记竖长长条方向 EXTREME_TALL。改坏长条判定会让方向红。 */
    @Test
    fun `extreme tall ratio marked`() {
        val state = computed(
            BubbleImageFitter.fit(request(80, 1600, containerWidth = 400, maxHeight = 600, minHeight = 0)),
        )
        assertEquals(30, state.placeholderWidth)
        assertEquals(600, state.placeholderHeight)
        assertTrue("极端高比应为夹取", state.clamped)
        assertEquals(BubbleImageClampDirection.EXTREME_TALL, state.direction)
    }

    /** 恰为 16:1 阈值：严格大于才算极端，临界不记长条、不夹取。改坏阈值口径（≥ 判极端）会让本测红。 */
    @Test
    fun `exact threshold ratio not extreme`() {
        val state = computed(
            BubbleImageFitter.fit(request(160, 10, containerWidth = 400, maxHeight = 400, minHeight = 0)),
        )
        assertEquals(160, state.placeholderWidth)
        assertEquals(10, state.placeholderHeight)
        assertFalse("恰为阈值不应判极端夹取", state.clamped)
        assertEquals(BubbleImageClampDirection.NONE, state.direction)
    }

    /** 原始宽为 0：拒绝，原因码 ORIGIN_WIDTH_NON_POSITIVE。改坏宽闸会让非法宽落进几何分支。 */
    @Test
    fun `origin width zero rejected`() {
        val state = rejected(BubbleImageFitter.fit(request(originalWidth = 0, originalHeight = 200)))
        assertEquals(BubbleImageFitRejectReason.ORIGIN_WIDTH_NON_POSITIVE, state.reasonCode)
        assertTrue(state.reason.isNotBlank())
    }

    /** 原始高为 0：拒绝，原因码 ORIGIN_HEIGHT_NON_POSITIVE。 */
    @Test
    fun `origin height zero rejected`() {
        val state = rejected(BubbleImageFitter.fit(request(originalWidth = 200, originalHeight = 0)))
        assertEquals(BubbleImageFitRejectReason.ORIGIN_HEIGHT_NON_POSITIVE, state.reasonCode)
        assertTrue(state.reason.isNotBlank())
    }

    /** 容器宽非正（0 与 -1 各一）：拒绝，原因码 CONTAINER_WIDTH_NON_POSITIVE。 */
    @Test
    fun `container width non positive rejected`() {
        val zero = rejected(BubbleImageFitter.fit(request(containerWidth = 0)))
        assertEquals(BubbleImageFitRejectReason.CONTAINER_WIDTH_NON_POSITIVE, zero.reasonCode)
        val negative = rejected(BubbleImageFitter.fit(request(containerWidth = -4)))
        assertEquals(BubbleImageFitRejectReason.CONTAINER_WIDTH_NON_POSITIVE, negative.reasonCode)
    }

    /** 最大高度非正：拒绝，原因码 MAX_HEIGHT_NON_POSITIVE。 */
    @Test
    fun `max height non positive rejected`() {
        val state = rejected(BubbleImageFitter.fit(request(maxHeight = 0)))
        assertEquals(BubbleImageFitRejectReason.MAX_HEIGHT_NON_POSITIVE, state.reasonCode)
        assertTrue(state.reason.isNotBlank())
    }

    /** 最小高度为负：拒绝，原因码 MIN_HEIGHT_NON_POSITIVE。 */
    @Test
    fun `min height negative rejected`() {
        val state = rejected(BubbleImageFitter.fit(request(minHeight = -1)))
        assertEquals(BubbleImageFitRejectReason.MIN_HEIGHT_NON_POSITIVE, state.reasonCode)
        assertTrue(state.reason.isNotBlank())
    }

    /** 最小高度大于最大高度：高度区间为空，拒绝，原因码 MIN_HEIGHT_EXCEEDS_MAX。 */
    @Test
    fun `min height exceeds max rejected`() {
        val state = rejected(BubbleImageFitter.fit(request(maxHeight = 80, minHeight = 120)))
        assertEquals(BubbleImageFitRejectReason.MIN_HEIGHT_EXCEEDS_MAX, state.reasonCode)
        assertTrue(state.reason.isNotBlank())
    }

    /** 原始单边超尺寸上限（5000 > 4096）：拒绝，原因码 SIZE_EXCEEDS_LIMIT，不在内核压缩放行。 */
    @Test
    fun `size exceeds limit rejected`() {
        val state = rejected(BubbleImageFitter.fit(request(originalWidth = 5000, originalHeight = 200)))
        assertEquals(BubbleImageFitRejectReason.SIZE_EXCEEDS_LIMIT, state.reasonCode)
        assertTrue(state.reason.isNotBlank())
    }

    /** 取整规则：62.5 四舍五入进一为 63（half-up，非截断到 62）；33.33 舍为 33（非进一到 34）。 */
    @Test
    fun `rounding half up rule`() {
        val tieUp = computed(
            BubbleImageFitter.fit(request(160, 100, containerWidth = 100, maxHeight = 400, minHeight = 0)),
        )
        assertEquals(100, tieUp.placeholderWidth)
        assertEquals(63, tieUp.placeholderHeight)

        val truncateDown = computed(
            BubbleImageFitter.fit(request(300, 100, containerWidth = 100, maxHeight = 400, minHeight = 0)),
        )
        assertEquals(100, truncateDown.placeholderWidth)
        assertEquals(33, truncateDown.placeholderHeight)
    }

    /** 幂等：同一请求连算两次，状态逐项相等、事件清单逐项相等；不依赖调用次序与可变状态。 */
    @Test
    fun `fit is idempotent`() {
        val req = request(200, 60, minHeight = 80)
        val first = BubbleImageFitter.fitWithEvents(req)
        val second = BubbleImageFitter.fitWithEvents(req)
        assertEquals(first.state, second.state)
        assertEquals(first.events, second.events)
    }

    /** 事件留痕：已计算态事件首条为请求收到、末条为落定记录，且含等比换算节点；拒绝态末条亦为落定记录。 */
    @Test
    fun `events recorded in order`() {
        val outcome = BubbleImageFitter.fitWithEvents(request(300, 200))
        assertTrue(outcome.events.first() is BubbleImageFitEvent.RequestReceived)
        assertTrue(outcome.events.any { it is BubbleImageFitEvent.ProportionalFit })
        assertTrue(outcome.events.last() is BubbleImageFitEvent.FitRecorded)

        val rejectedOutcome = BubbleImageFitter.fitWithEvents(request(originalWidth = 0))
        assertTrue(rejectedOutcome.events.last() is BubbleImageFitEvent.FitRecorded)
    }

    /** 窄于容器的图不放大：占位宽高保持原始等比，不因容器宽而拉伸。改坏「只缩不放」口径会让宽红。 */
    @Test
    fun `narrow image not upscaled`() {
        val state = computed(BubbleImageFitter.fit(request(120, 80, containerWidth = 300)))
        assertEquals(120, state.placeholderWidth)
        assertEquals(80, state.placeholderHeight)
        assertFalse(state.clamped)
        assertEquals(BubbleImageClampDirection.NONE, state.direction)
    }

    /** 大样本抽样：50 组固定比例网格，已计算态占位宽 ≤ 容器宽、占位高 ≤ 最大高、边长均为正；夹取必带方向。 */
    @Test
    fun `large sample fifty ratios`() {
        var computedCount = 0
        for (w in 10..59) {
            val h = (w * 2 / 3).coerceAtLeast(1)
            val outcome = BubbleImageFitter.fitWithEvents(
                request(originalWidth = w, originalHeight = h, containerWidth = 300, maxHeight = 400, minHeight = 0),
            )
            val state = computed(outcome.state)
            computedCount++
            assertTrue("占位宽应 ≤ 容器宽", state.placeholderWidth <= 300)
            assertTrue("占位高应 ≤ 最大高", state.placeholderHeight <= 400)
            assertTrue("占位宽应为正", state.placeholderWidth > 0)
            assertTrue("占位高应为正", state.placeholderHeight > 0)
            if (state.clamped) {
                assertTrue("夹取必带非 NONE 方向", state.direction != BubbleImageClampDirection.NONE)
            }
        }
        assertEquals("样本应覆盖 50 组比例", 50, computedCount)
    }
}
