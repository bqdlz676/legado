package io.legado.app.core.graph.settle

import io.legado.app.core.graph.settle.collide.CollisionBody
import io.legado.app.core.graph.settle.collide.CollisionResolver
import io.legado.app.core.graph.settle.collide.IndexOrderPush
import io.legado.app.core.graph.settle.collide.StuckTrace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * collide 包单测：半径和推开 / 索引顺序 / 推不开留痕。
 * 纯 JVM，只用 org.junit；浮点断言带容差；不引 Android、协程、随机、系统钟。
 */
class CollideTest {

    private fun body(index: Int, x: Float, y: Float, radius: Float = 2f) =
        CollisionBody(index, x, y, radius)

    @Test
    fun `两体重叠按半径和推开且高序下标让位`() {
        // 红点：未推开或推到锚定侧，位移方向/距离断言红。
        val bodies = listOf(body(0, 0f, 0f), body(1, 1f, 0f))
        val result = CollisionResolver.resolve(bodies)
        assertEquals(1, result.pushes.size)
        assertEquals(0, result.stuck.size)
        val b = result.placed.first { it.index == 1 }
        assertTrue(b.x > 1f)
        val distance = kotlin.math.hypot(b.x, b.y)
        assertTrue(distance >= 4f - 1e-3f)
    }

    @Test
    fun `不重叠的节点对不产生推开记录`() {
        // 红点：间距充足仍出推开计划，pushes 断言红。
        val bodies = listOf(body(0, 0f, 0f), body(1, 10f, 0f))
        val result = CollisionResolver.resolve(bodies)
        assertTrue(result.pushes.isEmpty())
        assertTrue(result.stuck.isEmpty())
    }

    @Test
    fun `同点两体方向确定不爆无穷`() {
        // 红点：零距离除零出 NaN/Inf，有限性与记录数断言红。
        val bodies = listOf(body(0, 0f, 0f), body(1, 0f, 0f))
        val result = CollisionResolver.resolve(bodies)
        assertEquals(1, result.pushes.size)
        val b = result.placed.first { it.index == 1 }
        assertTrue(b.x.isFinite() && b.y.isFinite())
    }

    @Test
    fun `多体同点推开记录按下标升序成对`() {
        // 红点：遍历顺序乱序或高序锚定，lower/higher 比较与序列断言红。
        val bodies = listOf(body(2, 0f, 0f), body(0, 0f, 0f), body(1, 0f, 0f))
        val result = CollisionResolver.resolve(bodies)
        assertTrue(result.pushes.isNotEmpty())
        result.pushes.forEach { record ->
            assertTrue(record.lowerIndex < record.higherIndex)
        }
        val trace = IndexOrderPush.trace(result.pushes, nowMs = 0L)
        assertEquals(listOf(0, 1, 2), trace.pushOrder)
    }

    @Test
    fun `残差超阈值判卡住负残差不卡`() {
        // 红点：卡住口径反了，isStuck 三分支断言红。
        assertTrue(StuckTrace.isStuck(0.05f, epsilon = 1e-3f))
        assertFalse(StuckTrace.isStuck(-1f, epsilon = 1e-3f))
        assertFalse(StuckTrace.isStuck(Float.NaN, epsilon = 1e-3f))
    }

    @Test
    fun `卡住记录轮次非正回落一`() {
        // 红点：轮次字段漏兜底成 0，回源断言红。
        val record = StuckTrace.record(0, 1, residualOverlap = 0.04f, passCount = 0)
        assertEquals(1, record.passCount)
        assertEquals(0, record.aIndex)
        assertTrue(record.residualOverlap > 0f)
    }

    @Test
    fun `空输入返回空回执`() {
        // 红点：空表走除零或抛异常，空回执断言红。
        val result = CollisionResolver.resolve(emptyList())
        assertTrue(result.placed.isEmpty())
        assertTrue(result.pushes.isEmpty())
        assertTrue(result.stuck.isEmpty())
    }

    @Test
    fun `负 epsilon 回落默认阈值不崩`() {
        // 红点：负阈值直接比较出错，推开记录数断言红。
        val bodies = listOf(body(0, 0f, 0f), body(1, 1f, 0f))
        val result = CollisionResolver.resolve(bodies, epsilon = -2f)
        assertEquals(1, result.pushes.size)
    }

    @Test
    fun `负半径按零半径处理同点不推`() {
        // 红点：负半径参与半径和产生虚重叠，推开记录断言红。
        val bodies = listOf(body(0, 0f, 0f, radius = -1f), body(1, 0f, 0f, radius = -1f))
        val result = CollisionResolver.resolve(bodies)
        assertTrue(result.pushes.isEmpty())
    }

    @Test
    fun `同一输入两次分离结果确定一致`() {
        // 红点：分离混入随机/乱序，两次位置不等，确定性断言红。
        val bodies = listOf(body(0, 0f, 0f), body(1, 1f, 0f), body(2, 0.5f, 1f))
        val first = CollisionResolver.resolve(bodies)
        val second = CollisionResolver.resolve(bodies)
        assertEquals(first.placed.map { it.x }, second.placed.map { it.x })
        assertEquals(first.placed.map { it.y }, second.placed.map { it.y })
    }

    @Test
    fun `NaN 坐标节点不参与推开`() {
        // 红点：NaN 坐标进入计划产生 NaN 位移，记录数与有限性断言红。
        val bodies = listOf(body(0, Float.NaN, 0f), body(1, 1f, 0f))
        val result = CollisionResolver.resolve(bodies)
        assertTrue(result.pushes.isEmpty())
        assertTrue(result.placed[0].x.isNaN())
    }

    @Test
    fun `推开留痕回写参与下标与次数`() {
        // 红点：留痕丢次数或序列未排序，回执断言红。
        val bodies = listOf(body(0, 0f, 0f), body(1, 1f, 0f))
        val pushes = IndexOrderPush.plan(bodies)
        val trace = IndexOrderPush.trace(pushes, nowMs = 1765000000000L)
        assertEquals(1, trace.pushesApplied)
        assertEquals(listOf(0, 1), trace.pushOrder)
        assertEquals(1765000000000L, trace.nowMs)
    }
}
