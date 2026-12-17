package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TurnEnginePort] 契约语义单测（纯 JVM，零 Android / ui 依赖）。
 *
 * 本端口只有方法签名、无默认生产实现：[FakeTurnEnginePort] 仅是接契约的测试缝假实现，
 * 不是生产件。每条断言都必须能失败：不断言恒真、不只断非空。
 *
 * 覆盖口径：主路径（NEXT / PREV / STAY 推演、回合游标推进）+ 边界（下界钳制、
 * 原地未动、空参数）+ 单位与参数顺序（纯函数同输入同输出、DTO 字段与入参顺序透传、
 * 下标非负）。
 */
class TurnEnginePortTest {

    private fun state(turn: Int = 0, cursor: Int = 0) = TurnEngineState(turn = turn, cursor = cursor)

    private fun input(command: TurnCommand, arg: String? = null) = TurnEngineInput(command = command, arg = arg)

    // ── 正常路径 5 条 ──

    @Test
    fun `next advances cursor by one`() {
        val port: TurnEnginePort = FakeTurnEnginePort()
        val result = port.step(state(cursor = 3), input(TurnCommand.NEXT))
        assertEquals(4, result.state.cursor)
        assertTrue(result.moved)
    }

    @Test
    fun `next increments turn by one`() {
        val port: TurnEnginePort = FakeTurnEnginePort()
        val result = port.step(state(turn = 2, cursor = 1), input(TurnCommand.NEXT))
        assertEquals(3, result.state.turn)
    }

    @Test
    fun `prev moves cursor back`() {
        val port: TurnEnginePort = FakeTurnEnginePort()
        val result = port.step(state(cursor = 5), input(TurnCommand.PREV))
        assertEquals(4, result.state.cursor)
        assertTrue(result.moved)
    }

    @Test
    fun `stay keeps cursor in place`() {
        val port: TurnEnginePort = FakeTurnEnginePort()
        val result = port.step(state(cursor = 5), input(TurnCommand.STAY))
        assertEquals(5, result.state.cursor)
    }

    @Test
    fun `port is swappable through the interface type`() {
        val port: TurnEnginePort = FakeTurnEnginePort()
        val result = port.step(state(), input(TurnCommand.NEXT))
        assertNotNull(result.state)
    }

    // ── 边界 5 条 ──

    @Test
    fun `prev at zero does not go negative`() {
        val port: TurnEnginePort = FakeTurnEnginePort()
        val result = port.step(state(cursor = 0), input(TurnCommand.PREV))
        assertEquals(0, result.state.cursor)
    }

    @Test
    fun `stay yields moved false with reason`() {
        val port: TurnEnginePort = FakeTurnEnginePort()
        val result = port.step(state(cursor = 2), input(TurnCommand.STAY))
        assertFalse(result.moved)
        assertEquals("原地未推进", result.reason)
    }

    @Test
    fun `null arg is accepted`() {
        val port: TurnEnginePort = FakeTurnEnginePort()
        val result = port.step(state(), input(TurnCommand.NEXT, null))
        assertTrue(result.moved)
    }

    @Test
    fun `zero state is accepted`() {
        val port: TurnEnginePort = FakeTurnEnginePort()
        val result = port.step(state(turn = 0, cursor = 0), input(TurnCommand.STAY))
        assertEquals(0, result.state.turn)
        assertEquals(0, result.state.cursor)
    }

    @Test
    fun `prev from zero reports no movement`() {
        val port: TurnEnginePort = FakeTurnEnginePort()
        val result = port.step(state(cursor = 0), input(TurnCommand.PREV))
        assertFalse(result.moved)
    }

    // ── 单位与参数顺序 5 条 ──

    @Test
    fun `pure function same input twice returns equal results`() {
        // FU-226 纯函数契约：相同状态 + 相同输入，两次推进结果 equals；不藏可变样本外状态。
        val port: TurnEnginePort = FakeTurnEnginePort()
        val first = port.step(state(turn = 4, cursor = 7), input(TurnCommand.NEXT, "target-a"))
        val second = port.step(state(turn = 4, cursor = 7), input(TurnCommand.NEXT, "target-a"))
        assertEquals(first, second)
    }

    @Test
    fun `input positional order command arg preserved`() {
        val inp = TurnEngineInput(TurnCommand.PREV, "slot-1")
        assertEquals(TurnCommand.PREV, inp.command)
        assertEquals("slot-1", inp.arg)
    }

    @Test
    fun `state positional order turn cursor preserved`() {
        val s = TurnEngineState(turn = 6, cursor = 9)
        assertEquals(6, s.turn)
        assertEquals(9, s.cursor)
    }

    @Test
    fun `result positional order state moved reason preserved`() {
        val s = state(turn = 1, cursor = 2)
        val result = TurnResult(state = s, moved = true, reason = null)
        assertEquals(s, result.state)
        assertTrue(result.moved)
        assertEquals(null, result.reason)
    }

    @Test
    fun `cursor and turn stay non-negative after stepping`() {
        val port: TurnEnginePort = FakeTurnEnginePort()
        val result = port.step(state(turn = 0, cursor = 0), input(TurnCommand.PREV))
        assertTrue(result.state.cursor >= 0)
        assertTrue(result.state.turn >= 0)
    }
}
