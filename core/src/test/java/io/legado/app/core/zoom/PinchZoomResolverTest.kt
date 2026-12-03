package io.legado.app.core.zoom

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双指缩放档位求解器单测（纯 JVM，只用 org.junit + JDK，不引 Android / Compose 类型）。
 *
 * 覆盖口径：放大 / 缩小连续系数；上下限钳位并留痕；吸附最近档；回弹当前档；
 * 焦点不动点偏移；偏移边界钳位；初始距离 0、NaN、Inf 非法并指字段；档位非法；
 * 内容不大于视口无需缩放；单指混入非法；速度向前 / 向后跳档；首尾档跳档钳位；
 * 确定性；五档集中定义。断言全部针对真实结论数值（系数 / 档位 / 偏移），
 * 不写恒真断言，不跑编译（禁本地编译，跑留 C 段）。
 */
class PinchZoomResolverTest {

    private fun resolve(
        initialSpan: Double = 200.0,
        currentSpan: Double = 200.0,
        currentTier: Double = 1.0,
        focusX: Double = 100.0,
        focusY: Double = 100.0,
        oldOffsetX: Double = 0.0,
        oldOffsetY: Double = 0.0,
        oldFactor: Double = 1.0,
        contentWidth: Double = 1000.0,
        contentHeight: Double = 1000.0,
        viewportWidth: Double = 400.0,
        viewportHeight: Double = 400.0,
        pointerCount: Int = 2,
        spanVelocity: Double = 0.0,
    ): PinchZoomResult = PinchZoomResolver.resolve(
        PinchZoomResolver.PinchZoomRequest(
            initialSpan = initialSpan,
            currentSpan = currentSpan,
            currentTier = currentTier,
            focusX = focusX,
            focusY = focusY,
            oldOffsetX = oldOffsetX,
            oldOffsetY = oldOffsetY,
            oldFactor = oldFactor,
            contentWidth = contentWidth,
            contentHeight = contentHeight,
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight,
            pointerCount = pointerCount,
            spanVelocity = spanVelocity,
        )
    )

    private fun resolved(result: PinchZoomResult): PinchZoomResult.Resolved =
        result as PinchZoomResult.Resolved

    @Test
    fun `zoom in grows factor above one and snaps to large tier`() {
        // 放大系数：当前距离 300 / 初始 200 = 1.5，系数 1.5，落在大读档吸附。
        val r = resolved(resolve(currentSpan = 300.0))
        assertEquals(1.5, r.factor.toDouble(), 1e-9)
        assertEquals(PinchZoomResolver.ZoomLevel.LARGE, r.level)
        assertEquals(PinchZoomResolver.TierDecision.SNAP_NEAREST, r.decision)
    }

    @Test
    fun `zoom out below one clamps factor to lower bound`() {
        // 缩小系数：150 / 200 = 0.75，低于下限 1.0，钳到 1.0 并留下限钳位痕。
        val r = resolved(resolve(currentSpan = 150.0))
        assertEquals(1.0, r.factor.toDouble(), 1e-9)
        assertTrue(r.notes.any { it.contains("下限钳位") })
    }

    @Test
    fun `factor above upper bound clamps to max three`() {
        // 上限钳位：800 / 200 = 4.0，高于上限 3.0，钳到 3.0 并留上限钳位痕。
        val r = resolved(resolve(currentSpan = 800.0))
        assertEquals(3.0, r.factor.toDouble(), 1e-9)
        assertTrue(r.notes.any { it.contains("上限钳位") })
    }

    @Test
    fun `factor far below one clamps to standard one`() {
        // 下限钳位：50 / 200 = 0.25，钳到标准档系数 1.0。
        val r = resolved(resolve(currentSpan = 50.0))
        assertEquals(1.0, r.factor.toDouble(), 1e-9)
        assertEquals(PinchZoomResolver.ZoomLevel.STANDARD, r.level)
    }

    @Test
    fun `factor close to tier snaps within tolerance`() {
        // 吸附跳档：255 / 200 = 1.275，距近读档 1.25 差 0.025 < 0.12，吸附近读档。
        val r = resolved(resolve(currentSpan = 255.0))
        assertEquals(1.275, r.factor.toDouble(), 1e-9)
        assertEquals(PinchZoomResolver.ZoomLevel.CLOSE, r.level)
        assertEquals(PinchZoomResolver.TierDecision.SNAP_NEAREST, r.decision)
        assertTrue(r.notes.any { it.contains("档位吸附") })
    }

    @Test
    fun `factor between tiers rebounds to current tier`() {
        // 回弹保持：340 / 200 = 1.7，距两档均超容差、速度为 0，回弹当前大读档。
        val r = resolved(
            resolve(currentSpan = 340.0, currentTier = 1.5)
        )
        assertEquals(1.7, r.factor.toDouble(), 1e-9)
        assertEquals(PinchZoomResolver.ZoomLevel.LARGE, r.level)
        assertEquals(PinchZoomResolver.TierDecision.REBOUND_CURRENT, r.decision)
        assertTrue(r.notes.any { it.contains("回弹保持") })
    }

    @Test
    fun `focus preserved offset keeps fixed point under finger`() {
        // 焦点不动点：旧系数 1.0、新系数 1.5、焦点 100、旧偏移 0，
        // 偏移 = 100 - (100 - 0) × 1.5 = -50，指下内容点不跑动。
        val r = resolved(
            resolve(currentSpan = 300.0, focusX = 100.0, oldOffsetX = 0.0)
        )
        assertEquals(-50.0, r.offsetX.toDouble(), 1e-9)
        assertEquals(-50.0, r.offsetY.toDouble(), 1e-9)
    }

    @Test
    fun `offset beyond content bound is clamped`() {
        // 偏移边界钳位：系数 3.0、内容 1000、视口 400，下界 400 - 3000 = -2600；
        // 旧偏移 -3000 推出的偏移越下界，钳到 -2600 并留痕。
        val r = resolved(
            resolve(
                currentSpan = 600.0,
                focusX = 100.0,
                oldOffsetX = -3000.0,
                oldFactor = 1.0,
            )
        )
        assertEquals(-2600.0, r.offsetX.toDouble(), 1e-9)
        assertTrue(r.notes.any { it.contains("边界钳位") })
    }

    @Test
    fun `zero initial span returns illegal input state`() {
        // 入参非法：初始距离 0，不产出系数，回执指 initialSpan 字段。
        val r = resolve(initialSpan = 0.0)
        assertTrue(r is PinchZoomResult.IllegalInput)
        val bad = r as PinchZoomResult.IllegalInput
        assertEquals("initialSpan", bad.field)
        assertTrue(bad.reason.contains("≤0"))
    }

    @Test
    fun `nan span returns illegal input with field`() {
        // 入参非法：当前距离 NaN，回执指 currentSpan 字段。
        val r = resolve(currentSpan = Double.NaN)
        assertTrue(r is PinchZoomResult.IllegalInput)
        val bad = r as PinchZoomResult.IllegalInput
        assertEquals("currentSpan", bad.field)
        assertTrue(bad.reason.contains("NaN"))
    }

    @Test
    fun `infinite span returns illegal input with field`() {
        // 入参非法：当前距离 +Inf，同样落非法态并指字段。
        val r = resolve(currentSpan = Double.POSITIVE_INFINITY)
        assertTrue(r is PinchZoomResult.IllegalInput)
        val bad = r as PinchZoomResult.IllegalInput
        assertEquals("currentSpan", bad.field)
        assertTrue(bad.reason.contains("Inf"))
    }

    @Test
    fun `unknown tier returns illegal tier state`() {
        // 档位非法：1.7 不在五档之内，不就近猜档。
        val r = resolve(currentTier = 1.7)
        assertTrue(r is PinchZoomResult.IllegalTier)
        assertTrue((r as PinchZoomResult.IllegalTier).reason.contains("档位非法"))
    }

    @Test
    fun `content fitting viewport returns no zoom needed with factor one`() {
        // 无需缩放：内容 300×300 不大于视口 400×400，系数固定 1.0，偏移归零。
        val r = resolve(contentWidth = 300.0, contentHeight = 300.0)
        assertTrue(r is PinchZoomResult.NoZoomNeeded)
        val noZoom = r as PinchZoomResult.NoZoomNeeded
        assertEquals(1.0, noZoom.factor.toDouble(), 1e-9)
        assertEquals(0.0, noZoom.offsetX.toDouble(), 1e-9)
        assertEquals(0.0, noZoom.offsetY.toDouble(), 1e-9)
    }

    @Test
    fun `single pointer mixed into pinch returns illegal pointer count`() {
        // 手指数非法：双指序列混入单指事件，整条手势不受理。
        val r = resolve(pointerCount = 1)
        assertTrue(r is PinchZoomResult.IllegalPointerCount)
        assertTrue((r as PinchZoomResult.IllegalPointerCount).reason.contains("手指数非法"))
    }

    @Test
    fun `fast pinch out jumps one tier forward`() {
        // 速度向前跳档：系数 1.7 未达吸附，速度 0.5 ≥ 阈值 0.35，由大读档跳到特读档。
        val r = resolved(
            resolve(
                currentSpan = 340.0,
                currentTier = 1.5,
                spanVelocity = 0.5,
            )
        )
        assertEquals(PinchZoomResolver.ZoomLevel.XL, r.level)
        assertEquals(PinchZoomResolver.TierDecision.JUMP_FORWARD, r.decision)
    }

    @Test
    fun `fast pinch in jumps one tier backward`() {
        // 速度向后跳档：速度 -0.5，由特读档跳回大读档。
        val r = resolved(
            resolve(
                currentSpan = 340.0,
                currentTier = 2.0,
                spanVelocity = -0.5,
            )
        )
        assertEquals(PinchZoomResolver.ZoomLevel.LARGE, r.level)
        assertEquals(PinchZoomResolver.TierDecision.JUMP_BACKWARD, r.decision)
    }

    @Test
    fun `jump at upper bound clamps to max tier`() {
        // 首尾档钳位：已处极读档且速度向前，跳档被钳在极读档，回弹保持。
        val r = resolved(
            resolve(
                currentSpan = 500.0,
                currentTier = 3.0,
                spanVelocity = 0.8,
            )
        )
        assertEquals(PinchZoomResolver.ZoomLevel.MAX, r.level)
        assertEquals(PinchZoomResolver.TierDecision.REBOUND_CURRENT, r.decision)
        assertTrue(r.notes.any { it.contains("上限") })
    }

    @Test
    fun `identical inputs produce identical result deterministically`() {
        // 确定性：同输入两次求解结论逐项相等；纯函数不读时钟 / 随机。
        val req = PinchZoomResolver.PinchZoomRequest(
            initialSpan = 220.0,
            currentSpan = 330.0,
            currentTier = 1.25,
            focusX = 120.0,
            focusY = 90.0,
            oldOffsetX = -40.0,
            oldOffsetY = -20.0,
            oldFactor = 1.25,
            contentWidth = 1200.0,
            contentHeight = 900.0,
            viewportWidth = 400.0,
            viewportHeight = 300.0,
            pointerCount = 2,
            spanVelocity = 0.1,
        )
        assertEquals(PinchZoomResolver.resolve(req), PinchZoomResolver.resolve(req))
    }

    @Test
    fun `five tier scales are centralized in one list`() {
        // 档位口径：五档倍率集中定义在 LEVELS，不另立副本。
        assertEquals(
            listOf(1.0, 1.25, 1.5, 2.0, 3.0),
            PinchZoomResolver.LEVELS.map { it.scale }
        )
        assertEquals(5, PinchZoomResolver.LEVELS.size)
    }
}
