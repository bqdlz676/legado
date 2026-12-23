package io.legado.app.audio.tts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** [ListenModeStateMachine] 听文字 → 转文字状态链纯 JVM 验收。 */
class ListenModeStateTest {

    @Test
    fun `开始听书与会话内看文字`() {
        val machine = ListenModeStateMachine()
        assertFalse(machine.showText())
        assertTrue(machine.startListen())
        assertEquals(ListenChainState.LISTENING, machine.state)
        assertTrue(machine.showText())
        assertEquals(ListenChainState.READING_TEXT, machine.state)
        assertTrue(machine.backToListen())
        assertEquals(ListenChainState.LISTENING, machine.state)
    }

    @Test
    fun `转文字链路迁移`() {
        val machine = ListenModeStateMachine()
        machine.startListen()
        assertTrue(machine.switchToText())
        assertEquals(ListenChainState.SWITCHING, machine.state)
        assertFalse(machine.showText())
        assertTrue(machine.finishSwitch())
        assertEquals(ListenChainState.READING_TEXT, machine.state)
        assertTrue(machine.canLeaveToText())
    }

    @Test
    fun `不可用兜底与复位`() {
        val machine = ListenModeStateMachine()
        machine.startListen()
        assertTrue(machine.markUnavailable())
        assertEquals(ListenChainState.UNAVAILABLE, machine.state)
        assertFalse(machine.markUnavailable())
        assertFalse(machine.canLeaveToText())
        machine.reset()
        assertEquals(ListenChainState.IDLE, machine.state)
    }

    @Test
    fun `非法迁移被拒绝`() {
        val machine = ListenModeStateMachine()
        // IDLE 态不能直接看文字 / 完成切换；开始听书后重复开始与直接回看文字均被拒。
        assertFalse(machine.showText())
        assertTrue(machine.startListen())
        assertFalse(machine.startListen())
        assertFalse(machine.backToListen())
        assertFalse(machine.finishSwitch())
        assertEquals("朗读中", machine.label)
    }
}
