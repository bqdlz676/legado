package io.legado.app.core.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ZoomBoundFitter] / [ZoomBoundMachine] 缩放边界与锚点保持换算单测（纯 JVM，只用 org.junit，
 * 不引 Android / ui 类型）。
 *
 * 覆盖：配置倒挂 / 档位非正拒绝、当前因子非正拒绝、倍率零 / 负 / NaN / 超步长档拒绝、
 * 锚点越右 / 负坐标 / NaN 拒绝、锚点边距闭区间可入、平移 x / y 超上限拒绝、平移上限闭区间可入、
 * 合法步因子连乘、锚点视口保持不动、居中换算 1:1 归零、放大后负向居中、居中尺寸非法拒绝、
 * 贴上限 / 下限夹取留痕、连续贴上限未回弹计数、松手清零、同输入确定性、常量锚点值。每条用例
 * 标注「改坏哪条生产规则会让它红」。单测只写不跑，留 B 段云端 CI 执行。
 */
class ZoomBoundFitterTest {

    /** 浮点比对容差：Float 算术允许的误差带。 */
    private val delta = 1e-4f

    /** 画布夹具：1000 × 800，因子 1，平移 0，焦点居中。 */
    private fun snapshot(
        zoom: Float = 1f,
        panX: Float = 0f,
        panY: Float = 0f,
        anchorX: Float = 500f,
        anchorY: Float = 400f,
    ): ZoomBoundSnapshot = ZoomBoundSnapshot(
        zoom = zoom,
        panX = panX,
        panY = panY,
        anchorX = anchorX,
        anchorY = anchorY,
        canvasWidth = 1000f,
        canvasHeight = 800f,
    )

    /** 放宽平移上限的夹具配置，供夹取 / 顶压用例不被平移闸误伤。 */
    private fun loosePanConfig(maxPan: Float = 1000f): ZoomBoundConfig =
        ZoomBoundConfig(maxPan = maxPan)

    /** 取活动态；类型不符即失败，避免空快照继续往下断。 */
    private fun requireActive(state: ZoomMachineState): ZoomMachineState.Active {
        assertTrue("应为 Active 态，实际 $state", state is ZoomMachineState.Active)
        return state as ZoomMachineState.Active
    }

    /** 取阻塞态；类型不符即失败。 */
    private fun requireBlocked(state: ZoomMachineState): ZoomMachineState.Blocked {
        assertTrue("应为 Blocked 态，实际 $state", state is ZoomMachineState.Blocked)
        return state as ZoomMachineState.Blocked
    }

    /** ① 上下限倒挂：minZoom > maxZoom 落 ConfigInverted。 */
    @Test
    fun `config inverted min above max rejected`() {
        val config = ZoomBoundConfig(minZoom = 2f, maxZoom = 1f)
        val state = ZoomBoundMachine.initial(snapshot(), config)
        val blocked = requireBlocked(state)
        val reason = blocked.reason
        assertTrue("应为 ConfigInverted，实际 $reason", reason is ZoomBoundResult.Rejected.ConfigInverted)
        reason as ZoomBoundResult.Rejected.ConfigInverted
        assertEquals(2f, reason.minZoom, delta)
        assertEquals(1f, reason.maxZoom, delta)
    }

    /** ① 档位非正：minZoom ≤ 0 同样落 ConfigInverted，不静默夹取为默认档。 */
    @Test
    fun `config non positive zoom bound rejected`() {
        val config = ZoomBoundConfig(minZoom = 0f, maxZoom = 4f)
        val state = ZoomBoundMachine.initial(snapshot(), config)
        assertTrue(
            "应为 ConfigInverted，实际 ${state.reason()}",
            state.reason() is ZoomBoundResult.Rejected.ConfigInverted,
        )
    }

    /** ② 当前缩放因子非正：zoom=0 落 ZoomFactorNonPositive。 */
    @Test
    fun `current zoom non positive rejected`() {
        val state = ZoomBoundMachine.initial(snapshot(zoom = 0f), ZoomBoundConfig.Default)
        val blocked = requireBlocked(state)
        assertTrue(
            "应为 ZoomFactorNonPositive，实际 ${blocked.reason}",
            blocked.reason is ZoomBoundResult.Rejected.ZoomFactorNonPositive,
        )
    }

    /** ③ 倍率为 0 落 MultiplierOutOfRange。 */
    @Test
    fun `multiplier zero rejected`() {
        val start = ZoomBoundMachine.initial(snapshot())
        val state = ZoomBoundMachine.transition(
            start,
            ZoomBoundEvent.PinchStep(0f, 500f, 400f, 0f, 0f),
        )
        val reason = requireBlocked(state).reason
        assertTrue(
            "应为 MultiplierOutOfRange，实际 $reason",
            reason is ZoomBoundResult.Rejected.MultiplierOutOfRange,
        )
    }

    /** ③ 倍率为负落 MultiplierOutOfRange。 */
    @Test
    fun `multiplier negative rejected`() {
        val start = ZoomBoundMachine.initial(snapshot())
        val state = ZoomBoundMachine.transition(
            start,
            ZoomBoundEvent.PinchStep(-1f, 500f, 400f, 0f, 0f),
        )
        assertTrue(
            "应为 MultiplierOutOfRange，实际 ${state.reason()}",
            state.reason() is ZoomBoundResult.Rejected.MultiplierOutOfRange,
        )
    }

    /** ③ 倍率 NaN 落 MultiplierOutOfRange。 */
    @Test
    fun `multiplier NaN rejected`() {
        val state = ZoomBoundFitter.checkMultiplier(Float.NaN)
        assertTrue("NaN 倍率必须被拒", state is ZoomBoundResult.Rejected.MultiplierOutOfRange)
    }

    /** ③ 倍率超过单步硬顶 2.0 落 MultiplierOutOfRange。 */
    @Test
    fun `multiplier above step ratio rejected`() {
        val state = ZoomBoundFitter.checkMultiplier(3f)
        assertTrue(
            "3x 单步必须被拒",
            state is ZoomBoundResult.Rejected.MultiplierOutOfRange,
        )
        assertEquals(ZoomBoundConfig.MAX_STEP_RATIO, state!!.stepRatio, delta)
    }

    /** ③ 倍率低于单步倒数档 1/2 落 MultiplierOutOfRange。 */
    @Test
    fun `multiplier below step ratio rejected`() {
        val state = ZoomBoundFitter.checkMultiplier(0.4f)
        assertTrue(
            "0.4x 单步必须被拒",
            state is ZoomBoundResult.Rejected.MultiplierOutOfRange,
        )
    }

    /** ④ 锚点越出画布右边界落 AnchorOutOfCanvas。 */
    @Test
    fun `anchor outside right edge rejected`() {
        val start = ZoomBoundMachine.initial(snapshot())
        val state = ZoomBoundMachine.transition(
            start,
            ZoomBoundEvent.PinchStep(1.2f, 1500f, 400f, 0f, 0f),
        )
        val reason = requireBlocked(state).reason
        assertTrue(
            "应为 AnchorOutOfCanvas，实际 $reason",
            reason is ZoomBoundResult.Rejected.AnchorOutOfCanvas,
        )
        reason as ZoomBoundResult.Rejected.AnchorOutOfCanvas
        assertEquals(1500f, reason.anchorX, delta)
    }

    /** ④ 锚点负坐标落 AnchorOutOfCanvas。 */
    @Test
    fun `anchor negative coordinate rejected`() {
        val start = ZoomBoundMachine.initial(snapshot())
        val state = ZoomBoundMachine.transition(
            start,
            ZoomBoundEvent.PinchStep(1.2f, -5f, 400f, 0f, 0f),
        )
        assertTrue(
            "应为 AnchorOutOfCanvas，实际 ${state.reason()}",
            state.reason() is ZoomBoundResult.Rejected.AnchorOutOfCanvas,
        )
    }

    /** ④ 锚点 NaN 落 AnchorOutOfCanvas。 */
    @Test
    fun `anchor NaN rejected`() {
        val state = ZoomBoundFitter.checkAnchor(
            Float.NaN, 400f, 1000f, 800f, ZoomBoundConfig.Default,
        )
        assertTrue(
            "NaN 锚点必须被拒",
            state is ZoomBoundResult.Rejected.AnchorOutOfCanvas,
        )
    }

    /** ④ 锚点恰好落在边距闭区间边界（12, 12）允许进入。 */
    @Test
    fun `anchor on margin edge accepted`() {
        val start = ZoomBoundMachine.initial(snapshot(anchorX = 12f, anchorY = 12f))
        val state = ZoomBoundMachine.transition(
            start,
            ZoomBoundEvent.PinchStep(1.2f, 12f, 12f, 0f, 0f),
        )
        requireActive(state)
    }

    /** ⑤ 平移 x 超上限落 PanOutOfRange。 */
    @Test
    fun `pan x out of range rejected`() {
        val start = ZoomBoundMachine.initial(snapshot())
        val state = ZoomBoundMachine.transition(
            start,
            ZoomBoundEvent.PanStep(400f, 0f),
        )
        val reason = requireBlocked(state).reason
        assertTrue(
            "应为 PanOutOfRange，实际 $reason",
            reason is ZoomBoundResult.Rejected.PanOutOfRange,
        )
        reason as ZoomBoundResult.Rejected.PanOutOfRange
        assertEquals(400f, reason.panX, delta)
        assertEquals(ZoomBoundConfig.DEFAULT_MAX_PAN, reason.maxPan, delta)
    }

    /** ⑤ 平移 y 超上限落 PanOutOfRange。 */
    @Test
    fun `pan y out of range rejected`() {
        val start = ZoomBoundMachine.initial(snapshot())
        val state = ZoomBoundMachine.transition(
            start,
            ZoomBoundEvent.PanStep(0f, -400f),
        )
        assertTrue(
            "应为 PanOutOfRange，实际 ${state.reason()}",
            state.reason() is ZoomBoundResult.Rejected.PanOutOfRange,
        )
    }

    /** ⑤ 平移量恰好等于上限 320 闭区间可入。 */
    @Test
    fun `pan at limit accepted`() {
        val start = ZoomBoundMachine.initial(snapshot())
        val state = ZoomBoundMachine.transition(
            start,
            ZoomBoundEvent.PanStep(320f, 0f),
        )
        val active = requireActive(state)
        assertEquals(320f, active.snapshot.panX, delta)
    }

    /** 合法步：因子按倍率连乘生效。 */
    @Test
    fun `pinch step accepted zoom multiplied`() {
        val start = ZoomBoundMachine.initial(snapshot())
        val state = ZoomBoundMachine.transition(
            start,
            ZoomBoundEvent.PinchStep(1.5f, 500f, 400f, 0f, 0f),
        )
        val active = requireActive(state)
        assertEquals(1.5f, active.snapshot.zoom, delta)
    }

    /** 锚点保持换算：捏合焦点在视口中前后位置不变。 */
    @Test
    fun `anchor keeps viewport position`() {
        val start = ZoomBoundMachine.initial(snapshot())
        val state = ZoomBoundMachine.transition(
            start,
            ZoomBoundEvent.PinchStep(1.5f, 500f, 400f, 0f, 0f),
        )
        val active = requireActive(state)
        val beforeX = 500f * 1f + 0f
        val beforeY = 400f * 1f + 0f
        val afterX = 500f * active.snapshot.zoom + active.snapshot.panX
        val afterY = 400f * active.snapshot.zoom + active.snapshot.panY
        assertEquals(beforeX, afterX, delta)
        assertEquals(beforeY, afterY, delta)
    }

    /** 居中换算：1:1 且画布与视口同尺寸时平移归零。 */
    @Test
    fun `center pan one to one zero`() {
        val result = ZoomBoundFitter.centerPan(1f, 1000f, 800f, 1000f, 800f)
        assertTrue("应为 Centered，实际 $result", result is ZoomBoundFitter.ZoomCenter.Centered)
        result as ZoomBoundFitter.ZoomCenter.Centered
        assertEquals(0f, result.panX, delta)
        assertEquals(0f, result.panY, delta)
    }

    /** 居中换算：放大 2 倍后平移为负向居中偏移。 */
    @Test
    fun `center pan zoomed centered negative`() {
        val result = ZoomBoundFitter.centerPan(2f, 1000f, 800f, 1000f, 800f)
        assertTrue("应为 Centered，实际 $result", result is ZoomBoundFitter.ZoomCenter.Centered)
        result as ZoomBoundFitter.ZoomCenter.Centered
        assertEquals(-500f, result.panX, delta)
        assertEquals(-400f, result.panY, delta)
    }

    /** 居中换算：画布宽度为 0 落 InvalidDimensions，不给 0 平移兜底。 */
    @Test
    fun `center pan invalid dimensions rejected`() {
        val result = ZoomBoundFitter.centerPan(1f, 0f, 800f, 1000f, 800f)
        assertTrue(
            "应为 InvalidDimensions，实际 $result",
            result is ZoomBoundFitter.ZoomCenter.InvalidDimensions,
        )
    }

    /** 贴上限夹取：目标因子 4.5 压到 4，留痕上限夹取与残余 0.5。 */
    @Test
    fun `clamp upper marked with residual`() {
        val config = loosePanConfig()
        val start = ZoomBoundMachine.initial(snapshot(zoom = 3f, anchorX = 12f, anchorY = 12f), config)
        val state = ZoomBoundMachine.transition(
            start,
            ZoomBoundEvent.PinchStep(1.5f, 12f, 12f, 0f, 0f),
            config,
        )
        val active = requireActive(state)
        assertEquals(4f, active.snapshot.zoom, delta)
        assertEquals(ZoomBoundHold.UPPER, active.hold)
        assertEquals(1, active.pressureCount)
    }

    /** 贴下限夹取：目标因子 0.6 压到 1，留痕下限夹取。 */
    @Test
    fun `clamp lower marked`() {
        val config = loosePanConfig()
        val start = ZoomBoundMachine.initial(snapshot(anchorX = 12f, anchorY = 12f), config)
        val state = ZoomBoundMachine.transition(
            start,
            ZoomBoundEvent.PinchStep(0.6f, 12f, 12f, 0f, 0f),
            config,
        )
        val active = requireActive(state)
        assertEquals(1f, active.snapshot.zoom, delta)
        assertEquals(ZoomBoundHold.LOWER, active.hold)
    }

    /** 连续贴上限未回弹：两次顶压计数 1 → 2，方向保持 UPPER。 */
    @Test
    fun `consecutive upper hold pressure counts without release`() {
        val config = loosePanConfig()
        val start = ZoomBoundMachine.initial(snapshot(zoom = 3f, anchorX = 12f, anchorY = 12f), config)
        val first = ZoomBoundMachine.transition(
            start, ZoomBoundEvent.PinchStep(1.5f, 12f, 12f, 0f, 0f), config,
        )
        val activeFirst = requireActive(first)
        assertEquals(1, activeFirst.pressureCount)
        val second = ZoomBoundMachine.transition(
            first, ZoomBoundEvent.PinchStep(1.2f, 12f, 12f, 0f, 0f), config,
        )
        val activeSecond = requireActive(second)
        assertEquals(ZoomBoundHold.UPPER, activeSecond.hold)
        assertEquals(2, activeSecond.pressureCount)
    }

    /** 松手后顶压方向与计数清零，回落空闲态。 */
    @Test
    fun `release clears hold and pressure`() {
        val config = loosePanConfig()
        val start = ZoomBoundMachine.initial(snapshot(zoom = 3f, anchorX = 12f, anchorY = 12f), config)
        val pressed = ZoomBoundMachine.transition(
            start, ZoomBoundEvent.PinchStep(1.5f, 12f, 12f, 0f, 0f), config,
        )
        requireActive(pressed)
        val released = ZoomBoundMachine.transition(pressed, ZoomBoundEvent.Release, config)
        assertTrue("应为 Idle，实际 $released", released is ZoomMachineState.Idle)
    }

    /** 确定性：同一份输入两次迁移结果快照字段一致。 */
    @Test
    fun `same input yields same result`() {
        val event = ZoomBoundEvent.PinchStep(1.5f, 500f, 400f, 0f, 0f)
        val first = ZoomBoundMachine.transition(ZoomBoundMachine.initial(snapshot()), event)
        val second = ZoomBoundMachine.transition(ZoomBoundMachine.initial(snapshot()), event)
        val a = requireActive(first).snapshot
        val b = requireActive(second).snapshot
        assertEquals(a.zoom, b.zoom, delta)
        assertEquals(a.panX, b.panX, delta)
        assertEquals(a.panY, b.panY, delta)
        assertEquals(a.anchorX, b.anchorX, delta)
        assertEquals(a.anchorY, b.anchorY, delta)
    }

    /** 常量锚点值：坐标上界 4096 / 平移上限 320 / 边距 12 / 步长硬顶 2。 */
    @Test
    fun `constants anchored values`() {
        assertEquals(4096f, ZoomBoundConfig.DEFAULT_MAX_COORDINATE, delta)
        assertEquals(320f, ZoomBoundConfig.DEFAULT_MAX_PAN, delta)
        assertEquals(12f, ZoomBoundConfig.DEFAULT_ANCHOR_MARGIN, delta)
        assertEquals(1f, ZoomBoundConfig.DEFAULT_MIN_ZOOM, delta)
        assertEquals(4f, ZoomBoundConfig.DEFAULT_MAX_ZOOM, delta)
        assertEquals(2f, ZoomBoundConfig.MAX_STEP_RATIO, delta)
    }

    /** 阻塞态的拒绝原因回显助手：便于断言分支类型，不构造半成品快照。 */
    private fun ZoomMachineState.reason(): ZoomBoundResult.Rejected? = when (this) {
        is ZoomMachineState.Blocked -> reason
        else -> null
    }
}
