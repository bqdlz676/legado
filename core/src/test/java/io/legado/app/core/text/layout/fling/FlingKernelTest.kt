package io.legado.app.core.text.layout.fling

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.abs

/**
 * 惯性滚动内核单测：闭式解帧率无关、衰减 / 停阈 / 回弹 / 接管各标记与值域、批次统计复算。
 * 纯 JVM 夹具，只引 kotlin 标准库与 JUnit，不读资产、不联网、不引用兄弟包。
 */
class FlingKernelTest {

    /** 欧拉逐帧累加对照夹具：按 dt 切分时间片叠速度，用来反衬闭式解不随切分漂移。 */
    private fun frameSum(v0: Double, friction: Double, dt: Double, horizon: Double): Double {
        var v = v0
        var d = 0.0
        var t = 0.0
        while (t < horizon) {
            v *= friction.pow(dt)
            d += v * dt
            t += dt
        }
        return d
    }

    // ① 闭式解距离与帧率无关：同初速度，不同 dt 切分落同一终点，且等于解析积分。
    @Test
    fun `closed form distance independent of frame split`() {
        val v0 = 120.0
        val friction = 0.85

        val closed = distance(v0, friction).distance
        val analytic = v0 / ln(1.0 / friction)
        assertEquals(analytic, closed, 1e-9)

        // 两次闭式调用同结果：解里没有 dt 输入，切分粗细不进终点。
        assertEquals(closed, distance(v0, friction).distance, 1e-12)

        val coarse = frameSum(v0, friction, 1.0 / 30.0, horizon = 5.0)
        val fine = frameSum(v0, friction, 1.0 / 120.0, horizon = 5.0)
        // 逐帧累加随切分漂移（粗 / 细不一致），闭式解居中且不沾这条漂移。
        assertTrue(abs(coarse - fine) > 1e-6)
        assertTrue(abs(closed - analytic) <= 1e-9)
    }

    // ② friction 越界（>1、≤0、非有限）钳到默认值并标 clamped；区间内不标。
    @Test
    fun `friction out of bounds clamped to default`() {
        val tooHigh = distance(100.0, 1.5)
        assertTrue(tooHigh.clamped)
        assertEquals(DEFAULT_FRICTION, tooHigh.friction, 1e-12)

        val nonPositive = distance(100.0, -0.2)
        assertTrue(nonPositive.clamped)
        assertEquals(DEFAULT_FRICTION, nonPositive.friction, 1e-12)

        val nan = distance(100.0, Double.NaN)
        assertTrue(nan.clamped)

        val unity = distance(100.0, 1.0)
        assertTrue(unity.clamped)
        assertEquals(DEFAULT_FRICTION, unity.friction, 1e-12)

        val inside = distance(100.0, 0.8)
        assertFalse(inside.clamped)
        assertEquals(0.8, inside.friction, 1e-12)
    }

    // ③ v0=0 标 still 且距离为 0；非有限初速度同样按 still 收口。
    @Test
    fun `zero initial velocity marked still with zero distance`() {
        val still = distance(0.0, 0.85)
        assertTrue(still.still)
        assertEquals(0.0, still.distance, 1e-12)

        val nan = distance(Double.NaN, 0.85)
        assertTrue(nan.still)
        assertEquals(0.0, nan.distance, 1e-12)
    }

    // ④ 距离符号随 v0 方向：负速度同口径给负距离，绝对值与正向镜像相等。
    @Test
    fun `distance sign follows initial velocity direction`() {
        val forward = distance(100.0, 0.85)
        val backward = distance(-100.0, 0.85)

        assertTrue(forward.distance > 0.0)
        assertTrue(backward.distance < 0.0)
        assertEquals(forward.distance, -backward.distance, 1e-12)
    }

    // ⑤ 速度低于 floor 判停标 settled；floor 非正钳默认值标 clamped。
    @Test
    fun `low speed settled and invalid floor clamped`() {
        val settled = settled(speed = 2.0, floorSpeed = 8.0)
        assertTrue(settled.settled)
        assertFalse(settled.clamped)

        val moving = settled(speed = 20.0, floorSpeed = 8.0)
        assertFalse(moving.settled)

        val zeroFloor = settled(speed = 2.0, floorSpeed = 0.0)
        assertTrue(zeroFloor.clamped)
        assertEquals(DEFAULT_FLOOR_SPEED, zeroFloor.floorSpeed, 1e-12)

        val negativeFloor = settled(speed = 2.0, floorSpeed = -5.0)
        assertTrue(negativeFloor.clamped)
        assertEquals(DEFAULT_FLOOR_SPEED, negativeFloor.floorSpeed, 1e-12)
    }

    // ⑥ 过冲超上限标 capped，钳后绝对值不超过上限；负方向镜像同口径。
    @Test
    fun `overshoot over limit capped within bound`() {
        val forward = bounce(overshoot = 100.0, maxOvershoot = 40.0, restore = 0.5)
        assertTrue(forward.capped)
        assertTrue(abs(forward.overshoot) <= 40.0 + 1e-12)
        assertEquals(40.0, forward.overshoot, 1e-12)

        val backward = bounce(overshoot = -100.0, maxOvershoot = 40.0, restore = 0.5)
        assertTrue(backward.capped)
        assertTrue(abs(backward.overshoot) <= 40.0 + 1e-12)
        assertEquals(-40.0, backward.overshoot, 1e-12)
    }

    // ⑦ restore 越出 [0,1] 钳入区间并标 clamped。
    @Test
    fun `restore out of range clamped`() {
        val above = bounce(overshoot = 20.0, maxOvershoot = 40.0, restore = 1.5)
        assertTrue(above.clamped)
        assertEquals(0.0, above.position, 1e-12)

        val below = bounce(overshoot = 20.0, maxOvershoot = 40.0, restore = -0.3)
        assertTrue(below.clamped)
        assertEquals(20.0, below.position, 1e-12)

        val inside = bounce(overshoot = 20.0, maxOvershoot = 40.0, restore = 0.5)
        assertFalse(inside.clamped)
        assertEquals(10.0, inside.position, 1e-12)
    }

    // ⑧ 过冲 0 标 noBounce。
    @Test
    fun `zero overshoot marked no bounce`() {
        val none = bounce(overshoot = 0.0, maxOvershoot = 40.0, restore = 0.5)
        assertTrue(none.noBounce)
        assertEquals(0.0, none.overshoot, 1e-12)
        assertEquals(0.0, none.position, 1e-12)
    }

    // ⑨ 回弹终点不越边界原位：位置绝对值不超过钳制后过冲，且不反向弹过 0。
    @Test
    fun `bounce endpoint never crosses boundary origin`() {
        for (overshoot in listOf(30.0, -30.0)) {
            for (restore in listOf(0.0, 0.25, 0.5, 0.75, 1.0)) {
                val result = bounce(overshoot = overshoot, maxOvershoot = 40.0, restore = restore)
                assertTrue(abs(result.position) <= abs(result.overshoot) + 1e-12)
                assertTrue(result.position * result.overshoot >= -1e-12)
            }
        }
        val fullyBack = bounce(overshoot = 30.0, maxOvershoot = 40.0, restore = 1.0)
        assertEquals(0.0, fullyBack.position, 1e-12)
    }

    // ⑩ 接管清零；残余位移随 t 单调不增直至归 0 标 absorbed；t≤0 判 invalid 返零位移。
    @Test
    fun `intercept zeroes velocity and residual decays to absorbed`() {
        val invalidZero = intercept(v = 100.0, t = 0.0)
        assertTrue(invalidZero.invalid)
        assertEquals(0.0, invalidZero.velocity, 1e-12)
        assertEquals(0.0, invalidZero.residual, 1e-12)
        assertFalse(invalidZero.absorbed)

        val invalidNegative = intercept(v = 100.0, t = -1.0)
        assertTrue(invalidNegative.invalid)
        assertEquals(0.0, invalidNegative.residual, 1e-12)

        val trace = listOf(0.02, 0.06, 0.15, 0.4).map { t -> intercept(v = 100.0, t = t) }
        trace.forEach { assertEquals(0.0, it.velocity, 1e-12) }
        val residualMagnitudes = trace.map { abs(it.residual) }
        for (i in 1 until residualMagnitudes.size) {
            assertTrue(residualMagnitudes[i] <= residualMagnitudes[i - 1] + 1e-12)
        }
        assertTrue(residualMagnitudes.first() > 0.0)

        val absorbed = intercept(v = 100.0, t = 10.0)
        assertTrue(absorbed.absorbed)
        assertEquals(0.0, absorbed.residual, 1e-12)
        assertEquals(0.0, absorbed.velocity, 1e-12)
    }

    // ⑪ 批次统计与输入一致：各标记计数、总距离、平均初速度、极值复算；空批次均值返 null。
    @Test
    fun `stats aggregate match input and empty average is null`() {
        val samples = listOf(
            FlingSample(
                v0 = 100.0, distance = 200.0,
                clamped = true, capped = true,
                overshoot = 30.0, residual = 0.0,
            ),
            FlingSample(
                v0 = -50.0, distance = -80.0,
                still = true, settled = true, noBounce = true, absorbed = true,
                overshoot = 0.0, residual = 2.0,
            ),
            FlingSample(
                v0 = 0.0, distance = 0.0,
                still = true, settled = true, noBounce = true,
                overshoot = 0.0, residual = 0.0,
            ),
        )

        val stats = FlingStats.of(samples)
        assertEquals(3, stats.count)
        assertEquals(1, stats.clampedCount)
        assertEquals(2, stats.stillCount)
        assertEquals(2, stats.settledCount)
        assertEquals(1, stats.cappedCount)
        assertEquals(2, stats.noBounceCount)
        assertEquals(1, stats.absorbedCount)
        assertEquals(120.0, stats.totalDistance, 1e-12)
        val averageV0 = assertNotNull(stats.averageV0)
        assertEquals(50.0 / 3.0, averageV0, 1e-12)
        assertEquals(30.0, stats.maxOvershoot, 1e-12)
        assertEquals(2.0, stats.maxResidual, 1e-12)

        val empty = FlingStats.of(emptyList())
        assertEquals(0, empty.count)
        assertNull(empty.averageV0)
        assertEquals(0.0, empty.maxOvershoot, 1e-12)
        assertEquals(0.0, empty.maxResidual, 1e-12)
    }

    /** 局部幂 helper：friction.pow(dt)，避免引外部数学件。 */
    private fun Double.pow(exponent: Double): Double = exp(ln(this) * exponent)
}
