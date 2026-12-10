package io.legado.app.core.component

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 组件七态状态机单测（纯 JVM，只用 org.junit + java.*，不引 Android / Compose 类型）。
 *
 * 覆盖口径：七态逐一合法迁移回读；每态至少一条非法事件用例（断言不抛异常、legal=false、
 * 状态原样、reason 非空）；六类组件描述与状态机态 / 事件集合一致性回查。
 * 断言全部针对真实迁移结果，不写恒真断言。
 */
class ComponentStateMachineTest {

    @Test
    fun `seven states are registered and closed`() {
        val states = ComponentStateMachine.allStates()
        assertEquals("状态机收口为切片-04 七态", 7, states.size)
        assertTrue("含默认态", states.contains(ComponentState.DEFAULT))
        assertTrue("含悬浮态", states.contains(ComponentState.HOVERED))
        assertTrue("含点击态", states.contains(ComponentState.PRESSED))
        assertTrue("含禁用态", states.contains(ComponentState.DISABLED))
        assertTrue("含加载态", states.contains(ComponentState.LOADING))
        assertTrue("含空数据态", states.contains(ComponentState.EMPTY))
        assertTrue("含离线态", states.contains(ComponentState.OFFLINE))
    }

    @Test
    fun `legal transitions move to expected state`() {
        // 合法迁移表逐条回读：(起点, 事件, 期望终点)。
        val cases = listOf(
            Triple(ComponentState.DEFAULT, ComponentEvent.EnterHover, ComponentState.HOVERED),
            Triple(ComponentState.HOVERED, ComponentEvent.ExitHover, ComponentState.DEFAULT),
            Triple(ComponentState.DEFAULT, ComponentEvent.PressDown, ComponentState.PRESSED),
            Triple(ComponentState.HOVERED, ComponentEvent.PressDown, ComponentState.PRESSED),
            Triple(ComponentState.PRESSED, ComponentEvent.PressRelease, ComponentState.DEFAULT),
            Triple(ComponentState.DEFAULT, ComponentEvent.Disable, ComponentState.DISABLED),
            Triple(ComponentState.HOVERED, ComponentEvent.Disable, ComponentState.DISABLED),
            Triple(ComponentState.PRESSED, ComponentEvent.Disable, ComponentState.DISABLED),
            Triple(ComponentState.DISABLED, ComponentEvent.Enable, ComponentState.DEFAULT),
            Triple(ComponentState.DEFAULT, ComponentEvent.StartLoading, ComponentState.LOADING),
            Triple(ComponentState.HOVERED, ComponentEvent.StartLoading, ComponentState.LOADING),
            Triple(ComponentState.LOADING, ComponentEvent.LoadSucceeded, ComponentState.DEFAULT),
            Triple(ComponentState.LOADING, ComponentEvent.MarkEmpty, ComponentState.EMPTY),
            Triple(ComponentState.EMPTY, ComponentEvent.StartLoading, ComponentState.LOADING),
            Triple(ComponentState.DEFAULT, ComponentEvent.MarkEmpty, ComponentState.EMPTY),
            Triple(ComponentState.DEFAULT, ComponentEvent.GoOffline, ComponentState.OFFLINE),
            Triple(ComponentState.LOADING, ComponentEvent.GoOffline, ComponentState.OFFLINE),
            Triple(ComponentState.EMPTY, ComponentEvent.GoOffline, ComponentState.OFFLINE),
            Triple(ComponentState.OFFLINE, ComponentEvent.GoOnline, ComponentState.DEFAULT),
            Triple(ComponentState.LOADING, ComponentEvent.Disable, ComponentState.DISABLED),
            Triple(ComponentState.EMPTY, ComponentEvent.Disable, ComponentState.DISABLED),
            Triple(ComponentState.OFFLINE, ComponentEvent.Disable, ComponentState.DISABLED),
        )
        for ((from, event, expected) in cases) {
            val result = ComponentStateMachine.reduce(from, event)
            assertTrue("$from + $event 应为合法迁移", result.legal)
            assertNull("合法迁移不带非法原因", result.reason)
            assertEquals("$from + $event → $expected", expected, result.next)
        }
    }

    @Test
    fun `disabled terminal state rejects gesture events`() {
        // 禁用终态：按压 / 悬停 / 加载 / 离线都不得把它带出，只有 Enable 可解除。
        val blocked = listOf(
            ComponentEvent.PressDown, ComponentEvent.EnterHover,
            ComponentEvent.StartLoading, ComponentEvent.GoOffline,
        )
        for (event in blocked) {
            val result = ComponentStateMachine.reduce(ComponentState.DISABLED, event)
            assertFalse("禁用态 $event 必须被拦截", result.legal)
            assertEquals("禁用态被拦截后保持原态", ComponentState.DISABLED, result.next)
            assertNotNull("非法迁移给出可读原因", result.reason)
        }
    }

    @Test
    fun `every state has at least one blocked illegal event and keeps unchanged`() {
        // 每态挑一条不在合法表里的事件：不抛异常、legal=false、next 与入参逐态相等。
        val illegal = mapOf(
            ComponentState.DEFAULT to ComponentEvent.ExitHover,
            ComponentState.HOVERED to ComponentEvent.PressRelease,
            ComponentState.PRESSED to ComponentEvent.EnterHover,
            ComponentState.DISABLED to ComponentEvent.PressDown,
            ComponentState.LOADING to ComponentEvent.EnterHover,
            ComponentState.EMPTY to ComponentEvent.PressDown,
            ComponentState.OFFLINE to ComponentEvent.PressDown,
        )
        for ((state, event) in illegal) {
            val result = ComponentStateMachine.reduce(state, event)
            assertFalse("$state + $event 必须判非法", result.legal)
            assertEquals("非法迁移状态原样保留", state, result.next)
            assertNotNull("非法原因非空", result.reason)
            assertTrue("原因回写态与事件", result.reason!!.contains(state.name))
        }
    }

    @Test
    fun `illegal transition does not throw on repeated calls`() {
        // 重复触发同一非法迁移：结果逐次相等（纯函数幂等），不产生可变全局副作用。
        val first = ComponentStateMachine.reduce(ComponentState.LOADING, ComponentEvent.PressDown)
        val second = ComponentStateMachine.reduce(ComponentState.LOADING, ComponentEvent.PressDown)
        assertEquals("非法迁移结果幂等", first, second)
        assertFalse(first.legal)
        assertEquals(ComponentState.LOADING, first.next)
    }

    @Test
    fun `descriptors reference only known states and events`() {
        val knownStates = ComponentStateMachine.allStates().toSet()
        val knownEvents = ComponentStateMachine.allEvents().toSet()
        for (descriptor in ComponentDescriptors.all) {
            assertTrue("描述至少登记一个槽位", descriptor.slotNames.isNotEmpty())
            assertTrue("描述至少登记一个态", descriptor.states.isNotEmpty())
            assertTrue("描述至少登记一个事件", descriptor.events.isNotEmpty())
            assertTrue(
                "${descriptor.kind} 态集合不得越出七态",
                descriptor.states.all { it in knownStates }
            )
            assertTrue(
                "${descriptor.kind} 事件集合不得越出封闭集合",
                descriptor.events.all { it in knownEvents }
            )
            assertEquals(
                "按类型回查描述一致",
                descriptor,
                ComponentDescriptors.forKind(descriptor.kind)
            )
        }
        assertEquals("六类组件全部注册", 6, ComponentDescriptors.all.size)
    }

    @Test
    fun `card descriptor covers all seven states`() {
        val card = ComponentDescriptors.forKind(ComponentKind.CARD)
        assertNotNull("卡片族描述已注册", card)
        assertEquals("卡片族七态全量", ComponentStateMachine.allStates().toSet(), card!!.states)
    }

    @Test
    fun `allowed events read back by state`() {
        val disabled = ComponentStateMachine.allowedEvents(ComponentState.DISABLED)
        assertEquals(setOf(ComponentEvent.Enable), disabled)
        assertTrue(ComponentEvent.EnterHover in ComponentStateMachine.allowedEvents(ComponentState.DEFAULT))
        assertTrue(ComponentEvent.ExitHover in ComponentStateMachine.allowedEvents(ComponentState.HOVERED))
    }
}
