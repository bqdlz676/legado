package io.legado.app.core.bubble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BubbleImageFitter] / [BubbleImageFitState] 回归 pin2 契约测试（决策表钉既有行为；纯 JVM，
 * 只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义，只把图片占位尺寸计算既有公开入口的分支行为逐条钉死：
 * 每条断言注释标注被 pin 的源码文件与行号；单边上限 / 极端比阈值沿用 [BubbleImageFitBudget]
 * 当前取值，常量无规格口径处写「沿用既有实现，不新增口径」。
 *
 * 〔覆盖〕正常路径（等比换算不夹取）、边界值（单边上限 / 最大高 / 最小高等值放行）、
 * 拒绝分支（原宽负 / 原高负 / 超单边上限）、托底后宽度二次压回容器宽、拒绝态事件序列、
 * 同输入幂等与事件逐项相等。与既有 [BubbleImageFitterTest] 的分工：既有件覆盖七类拒绝码、
 * 极端双向、half-up 取整与 50 组抽样，本件补各闸等值边界、负向输入、二次压宽事件与拒绝事件序。
 */
class BubblePin2ImageFitContractTest {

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

    /** 取已计算态；非 Computed 直接判红。 */
    private fun computed(state: BubbleImageFitState): BubbleImageFitState.Computed {
        assertTrue("应落 Computed，实得 $state", state is BubbleImageFitState.Computed)
        return state as BubbleImageFitState.Computed
    }

    /** 取拒绝态；非 Rejected 直接判红。 */
    private fun rejected(state: BubbleImageFitState): BubbleImageFitState.Rejected {
        assertTrue("应落 Rejected，实得 $state", state is BubbleImageFitState.Rejected)
        return state as BubbleImageFitState.Rejected
    }

    // ---- 拒绝分支：既有件只钉零值，本件补负值 ----

    /** 原始宽度为负：[BubbleImageFitter.kt:42] 判定为 originalWidth <= 0，落 ORIGIN_WIDTH_NON_POSITIVE。 */
    @Test
    fun pin_originWidthNegative_rejected() {
        // BubbleImageFitter.kt:42 originalWidth <= 0 → reject(ORIGIN_WIDTH_NON_POSITIVE)
        val state = rejected(BubbleImageFitter.fit(request(originalWidth = -3, originalHeight = 200)))
        assertEquals(BubbleImageFitRejectReason.ORIGIN_WIDTH_NON_POSITIVE, state.reasonCode)
        assertTrue(state.reason.isNotBlank())
    }

    /** 原始高度为负：[BubbleImageFitter.kt:51] 判定为 originalHeight <= 0，落 ORIGIN_HEIGHT_NON_POSITIVE。 */
    @Test
    fun pin_originHeightNegative_rejected() {
        // BubbleImageFitter.kt:51 originalHeight <= 0 → reject(ORIGIN_HEIGHT_NON_POSITIVE)
        val state = rejected(BubbleImageFitter.fit(request(originalWidth = 200, originalHeight = -3)))
        assertEquals(BubbleImageFitRejectReason.ORIGIN_HEIGHT_NON_POSITIVE, state.reasonCode)
        assertTrue(state.reason.isNotBlank())
    }

    // ---- 上限边界：等值放行 / 超一拒绝 ----

    /** 原始单边恰为上限等值：[BubbleImageFitter.kt:96] 判定为 > MAX_SIDE_PX（等值不触发），正常计算。 */
    @Test
    fun pin_sideExactlyMax_allowedNotRejected() {
        // BubbleImageFitState.kt:23 MAX_SIDE_PX = 4096（兜底：移动端缩略占位常见长边档；沿用既有实现，不新增口径）
        // BubbleImageFitter.kt:96 尺寸上限闸为 originalWidth > MAX_SIDE_PX || originalHeight > MAX_SIDE_PX
        val state = computed(
            BubbleImageFitter.fit(request(originalWidth = 4096, originalHeight = 200, containerWidth = 4096)),
        )
        assertEquals(4096, state.placeholderWidth)
        assertEquals(200, state.placeholderHeight)
    }

    /** 原始单边超上限一字：[BubbleImageFitter.kt:96-105] 落 SIZE_EXCEEDS_LIMIT，不在内核压缩放行。 */
    @Test
    fun pin_sideOneOverMax_rejected() {
        // BubbleImageFitter.kt:96-97 单边 > MAX_SIDE_PX → reject(SIZE_EXCEEDS_LIMIT)
        val state = rejected(BubbleImageFitter.fit(request(originalWidth = 4097, originalHeight = 200)))
        assertEquals(BubbleImageFitRejectReason.SIZE_EXCEEDS_LIMIT, state.reasonCode)
        assertTrue(state.reason.isNotBlank())
    }

    // ---- 高度边界：等值不夹取 ----

    /** 换算高超最大高度等值：[BubbleImageFitter.kt:118] 判定为 > maxHeight + EPSILON（等值不压限），方向 NONE。 */
    @Test
    fun pin_heightEqualityMax_notCapped() {
        // BubbleImageFitter.kt:118 fitHeight > maxHeight + FIT_EPSILON 才压到最大高度
        // BubbleImageFitter.kt:183-185 未触界且非极端 → NONE
        val state = computed(BubbleImageFitter.fit(request(300, 400, maxHeight = 400, minHeight = 0)))
        assertEquals(300, state.placeholderWidth)
        assertEquals(400, state.placeholderHeight)
        assertFalse("恰为最大高度不应压限夹取", state.clamped)
        assertEquals(BubbleImageClampDirection.NONE, state.direction)
    }

    /** 换算高低于最小高度等值：[BubbleImageFitter.kt:127] 判定为 < minHeight - EPSILON（等值不托底）。 */
    @Test
    fun pin_heightEqualityMin_notRaised() {
        // BubbleImageFitter.kt:127 fitHeight < minHeight - FIT_EPSILON 才托底到最小高度
        val state = computed(BubbleImageFitter.fit(request(300, 80, minHeight = 80)))
        assertEquals(300, state.placeholderWidth)
        assertEquals(80, state.placeholderHeight)
        assertFalse("恰为最小高度不应托底夹取", state.clamped)
        assertEquals(BubbleImageClampDirection.NONE, state.direction)
    }

    // ---- 几何路径：托底后宽度二次压回容器宽 ----

    /** 矮宽图托底到最小高度后宽度超容器宽：[BubbleImageFitter.kt:136-142] 第四步压回容器宽并重算高度。 */
    @Test
    fun pin_minRaisedThenWidthCapped_secondPassEvent() {
        // BubbleImageFitter.kt:127-133 低于最小高度 → HeightRaisedToMin，fitWidth = minHeight × 宽高比
        // BubbleImageFitter.kt:136-142 宽度再超容器宽 → WidthCappedToContainer，按宽高比重算高度
        val outcome = BubbleImageFitter.fitWithEvents(
            request(originalWidth = 400, originalHeight = 100, containerWidth = 300, maxHeight = 400, minHeight = 150),
        )
        val state = computed(outcome.state)
        assertEquals(300, state.placeholderWidth)
        assertEquals(75, state.placeholderHeight)
        assertTrue("托底后二次压宽应为夹取", state.clamped)
        assertTrue(outcome.events.any { it is BubbleImageFitEvent.HeightRaisedToMin })
        assertTrue(outcome.events.any { it is BubbleImageFitEvent.WidthCappedToContainer })
    }

    // ---- 事件序列：拒绝路径不发等比换算节点 ----

    /** 拒绝态事件序列：首条请求收到、末条落定记录，中间不发 ProportionalFit 几何节点。 */
    @Test
    fun pin_rejectedEventSequence_noProportionalFit() {
        // BubbleImageFitter.kt:39 RequestReceived 首条；BubbleImageFitter.kt:42-48 拒绝分支不经 :112 等比换算
        // BubbleImageFitter.kt:189-197 reject 收口补 FitRecorded 末条
        val outcome = BubbleImageFitter.fitWithEvents(request(originalWidth = 0))
        assertTrue(outcome.events.first() is BubbleImageFitEvent.RequestReceived)
        assertTrue(outcome.events.last() is BubbleImageFitEvent.FitRecorded)
        assertFalse(outcome.events.any { it is BubbleImageFitEvent.ProportionalFit })
        assertEquals(2, outcome.events.size)
    }

    // ---- 幂等 ----

    /** 同请求连算两次：状态逐项相等、事件清单逐项相等；不依赖调用次序与跨图可变状态。 */
    @Test
    fun pin_idempotent_stateAndEventsEqual() {
        // BubbleImageFitter.kt:16-17 纯函数；同一请求重复计算，状态字段与事件序列逐项相等
        val req = request(400, 100, containerWidth = 300, maxHeight = 400, minHeight = 150)
        val first = BubbleImageFitter.fitWithEvents(req)
        val second = BubbleImageFitter.fitWithEvents(req)
        assertEquals(first.state, second.state)
        assertEquals(first.events, second.events)
    }

    // ---- 冻结常量 ----

    /** 三项预算阈值沿用既有实现，不新增口径；钉当前取值防漂移。 */
    @Test
    fun pin_frozenBudgetConstants() {
        // BubbleImageFitState.kt:23 MAX_SIDE_PX = 4096（兜底：参照移动端缩略占位常见长边档）
        assertEquals(4096, BubbleImageFitBudget.MAX_SIDE_PX)
        // BubbleImageFitState.kt:33 EXTREME_RATIO = 16.0f（兜底：按任务书示例「16:1 以上」取 16.0）
        assertEquals(16.0f, BubbleImageFitBudget.EXTREME_RATIO, 0.0f)
        // BubbleImageFitState.kt:36 FIT_EPSILON = 1e-6f（浮点累计误差容差；沿用既有实现，不新增口径）
        assertEquals(1e-6f, BubbleImageFitBudget.FIT_EPSILON, 0.0f)
    }
}
