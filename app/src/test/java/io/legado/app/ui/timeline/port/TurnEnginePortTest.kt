package io.legado.app.ui.timeline.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * FU-226 回合推进端口单测（纯 JVM，无 Android / Compose 运行时）。
 *
 * 覆盖：纯函数同输入同输出、Advance 回合推进、Resolve 参与方结算、
 * 快照不可变、动作密封面身份与字段；断言均给具体期望值。
 */
class TurnEnginePortTest {

    /** 内存桩：Advance 回合号 +1 并置阶段 ADVANCE；Resolve 阶段回带 actorId。 */
    private class StubTurnEngine : TurnEnginePort {
        override fun tick(state: TurnState, action: TurnAction): TurnState = when (action) {
            TurnAction.Advance -> state.copy(round = state.round + 1, phase = "ADVANCE")
            is TurnAction.Resolve -> state.copy(phase = "RESOLVE:${action.actorId}")
        }
    }

    private fun state(round: Int = 0, phase: String = "部署") =
        TurnState(
            round = round,
            phase = phase,
            actors = listOf("红一军团", "红三军团"),
        )

    @Test
    fun `1 纯函数 同状态同动作两次推进结果相等`() {
        val engine = StubTurnEngine()
        val snapshot = state()

        val first = engine.tick(snapshot, TurnAction.Advance)
        val second = engine.tick(snapshot, TurnAction.Advance)

        assertEquals(first, second)
    }

    @Test
    fun `2 Advance 回合号加一`() {
        val engine = StubTurnEngine()

        val next = engine.tick(state(round = 3), TurnAction.Advance)

        assertEquals(4, next.round)
    }

    @Test
    fun `3 Resolve 携带 actorId 进入阶段文案`() {
        val engine = StubTurnEngine()

        val next = engine.tick(state(), TurnAction.Resolve("红一军团"))

        assertEquals("RESOLVE:红一军团", next.phase)
    }

    @Test
    fun `4 参与方列表原样保留`() {
        val engine = StubTurnEngine()

        val next = engine.tick(state(), TurnAction.Advance)

        assertEquals(listOf("红一军团", "红三军团"), next.actors)
    }

    @Test
    fun `5 同输入构造的两个回合快照相等`() {
        val first = state(round = 2, phase = "接战")
        val second = state(round = 2, phase = "接战")

        assertEquals(first, second)
        assertEquals(first.actors, second.actors)
    }

    @Test
    fun `6 回合 0 Advance 后回合号为 1`() {
        val engine = StubTurnEngine()

        val next = engine.tick(state(round = 0), TurnAction.Advance)

        assertEquals(1, next.round)
    }

    @Test
    fun `7 Resolve 未知参与方仍回传快照 不崩`() {
        val engine = StubTurnEngine()

        val next = engine.tick(state(), TurnAction.Resolve("友邻支队"))

        assertEquals("RESOLVE:友邻支队", next.phase)
        assertEquals(0, next.round)
    }

    @Test
    fun `8 Advance 与 Resolve 产出不同阶段`() {
        val engine = StubTurnEngine()

        val advanced = engine.tick(state(), TurnAction.Advance)
        val resolved = engine.tick(state(), TurnAction.Resolve("红三军团"))

        assertNotEquals(advanced.phase, resolved.phase)
        assertEquals("ADVANCE", advanced.phase)
        assertEquals("RESOLVE:红三军团", resolved.phase)
    }

    @Test
    fun `9 阶段文案原样保留`() {
        val engine = StubTurnEngine()
        val snapshot = state(phase = "集结")

        val next = engine.tick(snapshot, TurnAction.Resolve("红一军团"))

        assertEquals("RESOLVE:红一军团", next.phase)
        assertEquals("集结", snapshot.phase)
    }

    @Test
    fun `10 参与方列表两次读取相等 快照不可变`() {
        val engine = StubTurnEngine()
        val next = engine.tick(state(), TurnAction.Advance)

        val first = next.actors
        val second = next.actors

        assertEquals(first, second)
        assertEquals(2, next.actors.size)
    }

    @Test
    fun `11 Resolve 回读 actorId 等于请求值`() {
        val action = TurnAction.Resolve("红五军团")

        assertEquals("红五军团", action.actorId)
    }

    @Test
    fun `12 Advance 为单例对象 身份同一`() {
        val first: TurnAction = TurnAction.Advance
        val second: TurnAction = TurnAction.Advance

        assertSame(first, second)
    }

    @Test
    fun `13 快照 copy 保留回合 阶段 参与方`() {
        val snapshot = state(round = 5, phase = "追击")

        val copied = snapshot.copy(round = 6)

        assertEquals(6, copied.round)
        assertEquals("追击", copied.phase)
        assertEquals(snapshot.actors, copied.actors)
    }

    @Test
    fun `14 tick 不改写入参状态 入参回合号保持原值`() {
        val engine = StubTurnEngine()
        val snapshot = state(round = 4)

        engine.tick(snapshot, TurnAction.Advance)

        assertEquals(4, snapshot.round)
        assertEquals("部署", snapshot.phase)
    }

    @Test
    fun `15 Resolve 实例 actorId 字段可读 类型为动作密封面`() {
        val action: TurnAction = TurnAction.Resolve("红九军团")

        require(action is TurnAction.Resolve)
        assertEquals("红九军团", action.actorId)
    }
}
