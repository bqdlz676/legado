package io.legado.app.core.graph.settle

import io.legado.app.core.graph.settle.force.CoulombRepulsion
import io.legado.app.core.graph.settle.force.DeterministicOffset
import io.legado.app.core.graph.settle.force.DisplacementClamp
import io.legado.app.core.graph.settle.force.ForceNode
import io.legado.app.core.graph.settle.force.SpringAttraction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * force 包单测：库仑斥力 / 弹簧引力 / 单步钳上限 / 确定性偏移。
 * 纯 JVM，只用 org.junit；浮点断言全部带容差；不引 Android、协程、随机、系统钟。
 */
class ForceTest {

    private fun node(index: Int, x: Float, y: Float, mass: Float = 1f, radius: Float = 4f) =
        ForceNode(index, x, y, mass, radius)

    @Test
    fun `斥力把节点推离对方且方向沿连线反向`() {
        // 红点：方向判反（朝对方）或标量漏算质量/常数，dx 符号与 magnitude 断言红。
        val a = node(0, 0f, 0f)
        val b = node(1, 3f, 0f)
        val force = CoulombRepulsion.pair(a, b, k = 2f)
        val expectedMag = 2f * 1f * 1f / 9f
        assertEquals(-expectedMag, force.dx, 1e-4f)
        assertEquals(0f, force.dy, 1e-4f)
        assertEquals(expectedMag, force.magnitude, 1e-4f)
    }

    @Test
    fun `斥力随距离平方衰减近距更强`() {
        // 红点：衰减口径写成线性或反向，近距/远距 magnitude 比较断言红。
        val near = CoulombRepulsion.pair(node(0, 0f, 0f), node(1, 1f, 0f), k = 1f)
        val far = CoulombRepulsion.pair(node(0, 0f, 0f), node(1, 3f, 0f), k = 1f)
        assertTrue(near.magnitude > far.magnitude)
        assertTrue(far.magnitude > 0f)
    }

    @Test
    fun `斥力常数非正返回零斥力`() {
        // 红点：k<=0 仍出向量，零向量断言红。
        val force = CoulombRepulsion.pair(node(0, 0f, 0f), node(1, 3f, 0f), k = 0f)
        assertEquals(0f, force.dx, 1e-6f)
        assertEquals(0f, force.dy, 1e-6f)
        assertEquals(0f, force.magnitude, 1e-6f)
    }

    @Test
    fun `同点节点斥力有限不爆无穷大`() {
        // 红点：零距离未兜底 d² 趋零，magnitude 无穷或 NaN，有限性断言红。
        val force = CoulombRepulsion.pair(node(0, 0f, 0f), node(1, 0f, 0f), k = 1f)
        assertTrue(force.magnitude.isFinite())
        assertTrue(force.dx.isFinite() && force.dy.isFinite())
        assertTrue(force.magnitude > 0f)
    }

    @Test
    fun `斥力入参 NaN 回落零向量`() {
        // 红点：NaN 传播进迭代层，零向量断言红。
        val force = CoulombRepulsion.pair(node(0, Float.NaN, 0f), node(1, 3f, 0f), k = 1f)
        assertEquals(0f, force.dx, 1e-6f)
        assertEquals(0f, force.magnitude, 1e-6f)
    }

    @Test
    fun `负质量按一计不产生反向吸引`() {
        // 红点：负质量参与乘积导致标量变号，两路径结果不等断言红。
        val withNeg = CoulombRepulsion.pair(node(0, 0f, 0f, mass = -2f), node(1, 3f, 0f), k = 1f)
        val withOne = CoulombRepulsion.pair(node(0, 0f, 0f, mass = 1f), node(1, 3f, 0f), k = 1f)
        assertEquals(withOne.magnitude, withNeg.magnitude, 1e-5f)
    }

    @Test
    fun `拉伸态弹簧把节点拉向对方`() {
        // 红点：拉伸方向判成推开，dx 符号与 stretched 标记断言红。
        val a = node(0, 0f, 0f)
        val b = node(1, 10f, 0f)
        val force = SpringAttraction.pair(a, b, restLength = 4f, springK = 0.5f)
        assertEquals(3f, force.magnitude, 1e-4f)
        assertTrue(force.stretched)
        assertTrue(force.dx > 0f)
        assertEquals(0f, force.dy, 1e-4f)
    }

    @Test
    fun `压缩态弹簧把节点推离对方`() {
        // 红点：压缩仍朝对方拉，dx 符号与 stretched=false 断言红。
        val a = node(0, 0f, 0f)
        val b = node(1, 2f, 0f)
        val force = SpringAttraction.pair(a, b, restLength = 4f, springK = 0.5f)
        assertFalse(force.stretched)
        assertTrue(force.dx < 0f)
        assertTrue(force.magnitude < 0f)
    }

    @Test
    fun `弹簧系数非正返回零引力`() {
        // 红点：k<=0 仍出向量，零向量断言红。
        val force = SpringAttraction.pair(node(0, 0f, 0f), node(1, 10f, 0f), springK = 0f)
        assertEquals(0f, force.dx, 1e-6f)
        assertEquals(0f, force.magnitude, 1e-6f)
    }

    @Test
    fun `钳步未超限原样保留不缩`() {
        // 红点：未超限也被缩放或误标 clamped，分量与标记断言红。
        val step = DisplacementClamp.clamp(3f, 0f, maxStep = 16f)
        assertFalse(step.clamped)
        assertEquals(3f, step.dx, 1e-5f)
        assertEquals(3f, step.originalLength, 1e-5f)
    }

    @Test
    fun `钳步超限等比缩到上限且保方向`() {
        // 红点：超限未缩或按分量裁切畸变方向，长度/方向断言红。
        val step = DisplacementClamp.clamp(20f, 0f, maxStep = 16f)
        assertTrue(step.clamped)
        // originalLength 记钳前原始位移 20（DisplacementClamp:10/:37）；钳后长度落入 dx=16。
        assertEquals(20f, step.originalLength, 1e-5f)
        assertEquals(16f, step.dx, 1e-5f)
        assertEquals(0f, step.dy, 1e-5f)
    }

    @Test
    fun `钳步 NaN 分量回落零步`() {
        // 红点：NaN 被带进位移，零步断言红。
        val step = DisplacementClamp.clamp(Float.NaN, 2f, maxStep = 16f)
        assertEquals(0f, step.dx, 1e-6f)
        assertFalse(step.clamped)
    }

    @Test
    fun `确定性偏移同输入两次结果一致`() {
        // 红点：偏移混入随机源，两次结果不等，分量断言红。
        val first = DeterministicOffset.shift(5, 0.5f)
        val second = DeterministicOffset.shift(5, 0.5f)
        assertEquals(first.dx, second.dx, 1e-7f)
        assertEquals(first.dy, second.dy, 1e-7f)
        assertEquals(0.5f, first.magnitude, 1e-6f)
    }

    @Test
    fun `不同下标偏移方向相互错开`() {
        // 红点：所有下标挤同一方向，错开断言红。
        val one = DeterministicOffset.shift(1, 0.5f)
        val two = DeterministicOffset.shift(2, 0.5f)
        assertFalse(one.dx == two.dx && one.dy == two.dy)
    }

    @Test
    fun `偏移步长为负回落默认值`() {
        // 红点：负步长产出负长度向量，长度断言红。
        val shift = DeterministicOffset.shift(3, base = -1f)
        assertEquals(DeterministicOffset.DEFAULT_BASE, shift.magnitude, 1e-6f)
        assertTrue(shift.magnitude > 0f)
    }

    @Test
    fun `偏移留痕回写下标步长与调用方时刻`() {
        // 红点：留痕丢 nowMs 或步长口径与 shift 不一致，回执断言红。
        val trace = DeterministicOffset.trace(7, base = 0.5f, nowMs = 1765000000000L)
        assertEquals(7, trace.index)
        assertEquals(0.5f, trace.magnitude, 1e-6f)
        assertEquals(1765000000000L, trace.nowMs)
    }
}
