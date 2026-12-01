package io.legado.app.core.host

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 宿主生命周期状态机单测（纯 JVM，无 Android / Compose 依赖）。
 *
 * 覆盖口径：创建 → 可见 → 失焦 → 回到可见 → 收起 → 回收的合法走查；每态至少一条非法事件
 * （不抛异常、legal=false、状态原样）；回收终态拦截全部事件；非法迁移幂等。
 */
class HostLifecycleTest {

    @Test
    fun `four lifecycle states are registered`() {
        assertEquals(4, HostLifecycleMachine.allStates().size)
    }

    @Test
    fun `legal lifecycle walk from created to recycled`() {
        var state = HostLifecycleState.CREATED

        state = step(state, HostLifecycleEvent.Show, HostLifecycleState.VISIBLE)
        state = step(state, HostLifecycleEvent.Blur, HostLifecycleState.BLURRED)
        state = step(state, HostLifecycleEvent.Focus, HostLifecycleState.VISIBLE)
        state = step(state, HostLifecycleEvent.Hide, HostLifecycleState.CREATED)
        state = step(state, HostLifecycleEvent.Recycle, HostLifecycleState.RECYCLED)
    }

    @Test
    fun `blurred can hide back to created and recycle`() {
        val hidden = HostLifecycleMachine.reduce(HostLifecycleState.BLURRED, HostLifecycleEvent.Hide)
        assertTrue(hidden.legal)
        assertEquals(HostLifecycleState.CREATED, hidden.next)

        val recycled = HostLifecycleMachine.reduce(HostLifecycleState.BLURRED, HostLifecycleEvent.Recycle)
        assertTrue(recycled.legal)
        assertEquals(HostLifecycleState.RECYCLED, recycled.next)
    }

    @Test
    fun `illegal transitions keep state and do not throw`() {
        // 每态一条非法事件：CREATED 未上屏不能 Blur；VISIBLE 已可见不能再 Show；
        // BLURRED 已失焦不能再 Blur；RECYCLED 终态全部拦截。
        val illegal = mapOf(
            HostLifecycleState.CREATED to HostLifecycleEvent.Blur,
            HostLifecycleState.VISIBLE to HostLifecycleEvent.Show,
            HostLifecycleState.BLURRED to HostLifecycleEvent.Blur,
            HostLifecycleState.RECYCLED to HostLifecycleEvent.Show,
        )
        for ((state, event) in illegal) {
            val result = HostLifecycleMachine.reduce(state, event)
            assertFalse("$state + $event 必须判非法", result.legal)
            assertEquals("非法迁移状态原样", state, result.next)
            assertNotNull("非法原因非空", result.reason)
        }
    }

    @Test
    fun `recycled terminal blocks every event`() {
        val events = listOf(
            HostLifecycleEvent.Show, HostLifecycleEvent.Hide,
            HostLifecycleEvent.Focus, HostLifecycleEvent.Blur,
            HostLifecycleEvent.Recycle,
        )
        for (event in events) {
            val result = HostLifecycleMachine.reduce(HostLifecycleState.RECYCLED, event)
            assertFalse("回收终态 $event 必须拦截", result.legal)
            assertEquals(HostLifecycleState.RECYCLED, result.next)
        }
    }

    @Test
    fun `illegal lifecycle transition is idempotent`() {
        val first = HostLifecycleMachine.reduce(HostLifecycleState.CREATED, HostLifecycleEvent.Focus)
        val second = HostLifecycleMachine.reduce(HostLifecycleState.CREATED, HostLifecycleEvent.Focus)
        assertEquals("非法迁移结果幂等", first, second)
        assertFalse(first.legal)
        assertEquals(HostLifecycleState.CREATED, first.next)
    }

    private fun step(
        state: HostLifecycleState,
        event: HostLifecycleEvent,
        expected: HostLifecycleState,
    ): HostLifecycleState {
        val result = HostLifecycleMachine.reduce(state, event)
        assertTrue("$state + $event 应为合法迁移", result.legal)
        assertNull("合法迁移不带原因", result.reason)
        assertEquals(expected, result.next)
        return result.next
    }
}
