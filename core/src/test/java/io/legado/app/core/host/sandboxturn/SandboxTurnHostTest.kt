package io.legado.app.core.host.sandboxturn

import io.legado.app.core.host.sandboxturn.Faction
import io.legado.app.core.host.sandboxturn.SandboxTurnEvent
import io.legado.app.core.host.sandboxturn.SandboxTurnHost
import io.legado.app.core.host.sandboxturn.SandboxTurnStats
import io.legado.app.core.host.sandboxturn.TurnMark
import io.legado.app.core.host.sandboxturn.TurnStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 沙盘回合对峙状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class SandboxTurnHostTest {

    private fun host() = SandboxTurnHost()

    private fun faction(id: String, strength: Int, stance: Int) =
        Faction(id = id, name = id, strength = strength, stance = stance)

    private fun setupTwo(host: SandboxTurnHost, aStance: Int = 0, bStance: Int = 0) {
        host.dispatch(
            SandboxTurnEvent.Setup(
                listOf(
                    faction("a", 50, aStance),
                    faction("b", 50, bStance),
                ),
            ),
        )
    }

    @Test
    fun `fresh host starts in empty stage`() {
        val h = host()
        assertEquals(TurnStage.Empty, h.stage)
        assertEquals(0, h.state.round)
        assertTrue(h.state.factions.isEmpty())
    }

    @Test
    fun `setup loads factions ready at round zero`() {
        val h = host()
        setupTwo(h)
        assertEquals(TurnStage.Ready, h.stage)
        assertEquals(0, h.state.round)
        assertFalse(h.state.pending)
        assertEquals(2, h.state.factions.size)
    }

    @Test
    fun `advance only flags pending keeps strengths and round`() {
        val h = host()
        setupTwo(h)
        h.dispatch(SandboxTurnEvent.Advance)
        assertTrue(h.state.pending)
        assertEquals(0, h.state.round)
        assertEquals(50, h.state.factions.first { it.id == "a" }.strength)
        assertEquals(50, h.state.factions.first { it.id == "b" }.strength)
    }

    @Test
    fun `resolve applies delta advances round clears pending`() {
        val h = host()
        setupTwo(h)
        h.dispatch(SandboxTurnEvent.Advance)
        h.dispatch(SandboxTurnEvent.Resolve(mapOf("a" to 10)))
        assertEquals(1, h.state.round)
        assertFalse(h.state.pending)
        assertEquals(60, h.state.factions.first { it.id == "a" }.strength)
        assertEquals(50, h.state.factions.first { it.id == "b" }.strength)
        assertEquals(1, h.stats.resolvedCount)
    }

    @Test
    fun `strength clamps to upper bound and counts clamped`() {
        val h = host()
        setupTwo(h)
        // delta 为增量：初始 50 需加大到越过 100 上限才触发钳制；原 +20 得 70 未越界。
        h.dispatch(SandboxTurnEvent.Resolve(mapOf("a" to 200)))
        assertEquals(100, h.state.factions.first { it.id == "a" }.strength)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `strength clamps to lower bound and counts clamped`() {
        val h = host()
        setupTwo(h)
        h.dispatch(SandboxTurnEvent.Resolve(mapOf("b" to -60)))
        assertEquals(0, h.state.factions.first { it.id == "b" }.strength)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `hostile opposite equal delta is accepted`() {
        val h = host()
        setupTwo(h, aStance = -2, bStance = -2)
        h.dispatch(SandboxTurnEvent.Resolve(mapOf("a" to 10, "b" to -10)))
        assertEquals(1, h.stats.resolvedCount)
        assertEquals(60, h.state.factions.first { it.id == "a" }.strength)
        assertEquals(40, h.state.factions.first { it.id == "b" }.strength)
    }

    @Test
    fun `hostile imbalance rejected keeps state and counts rejected`() {
        val h = host()
        setupTwo(h, aStance = -2, bStance = -2)
        h.dispatch(SandboxTurnEvent.Resolve(mapOf("a" to 10, "b" to 5)))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(TurnMark.REJECTED, h.lastMark)
        assertEquals("HOSTILE_UNBALANCED", h.lastHint)
        assertEquals(50, h.state.factions.first { it.id == "a" }.strength)
        assertEquals(50, h.state.factions.first { it.id == "b" }.strength)
        assertEquals(0, h.state.round)
    }

    @Test
    fun `delta referencing unknown faction rejected`() {
        val h = host()
        setupTwo(h)
        h.dispatch(SandboxTurnEvent.Resolve(mapOf("ghost" to 1)))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals("UNKNOWN_FACTION", h.lastHint)
    }

    @Test
    fun `resolve on empty table rejected into empty stage`() {
        val h = host()
        h.dispatch(SandboxTurnEvent.Resolve(emptyMap()))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(TurnStage.Empty, h.stage)
        assertEquals("EMPTY_TABLE", h.lastHint)
    }

    @Test
    fun `rollback restores prior turn snapshot`() {
        val h = host()
        setupTwo(h)
        h.dispatch(SandboxTurnEvent.Resolve(mapOf("a" to 10)))
        h.dispatch(SandboxTurnEvent.Resolve(mapOf("a" to 10)))
        assertEquals(70, h.state.factions.first { it.id == "a" }.strength)
        h.dispatch(SandboxTurnEvent.Rollback)
        assertEquals(60, h.state.factions.first { it.id == "a" }.strength)
        assertEquals(1, h.state.round)
    }

    @Test
    fun `history overflow evicts oldest and counts evicted`() {
        val h = host()
        setupTwo(h)
        repeat(4) { h.dispatch(SandboxTurnEvent.Resolve(mapOf("a" to 5))) }
        assertEquals(1, h.stats.evictedCount)
        // 栈内只留 3 份快照：可回退 3 次，第 4 次被拒。
        repeat(3) { h.dispatch(SandboxTurnEvent.Rollback) }
        h.dispatch(SandboxTurnEvent.Rollback)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals("NO_SNAPSHOT", h.lastHint)
    }

    @Test
    fun `rollback without snapshot rejected`() {
        val h = host()
        h.dispatch(SandboxTurnEvent.Rollback)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals("NO_SNAPSHOT", h.lastHint)
    }

    @Test
    fun `reset returns to empty baseline and clears history`() {
        val h = host()
        setupTwo(h)
        h.dispatch(SandboxTurnEvent.Resolve(mapOf("a" to 10)))
        h.dispatch(SandboxTurnEvent.Reset)
        assertEquals(TurnStage.Empty, h.stage)
        assertTrue(h.state.factions.isEmpty())
        h.dispatch(SandboxTurnEvent.Rollback)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `any clamp degrades stage`() {
        val h = host()
        setupTwo(h)
        // 需增量越界才产生钳制；原 +20 得 70 未越界，落 Ready 而非 Degraded。
        h.dispatch(SandboxTurnEvent.Resolve(mapOf("a" to 200)))
        assertEquals(TurnStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = host()
        setupTwo(h)
        h.dispatch(SandboxTurnEvent.Resolve(mapOf("a" to 10)))
        val snap: Map<String, Int> = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["clampedCount"])
        assertEquals(0, snap["evictedCount"])
        assertEquals(1, snap["resolvedCount"])
        assertEquals(SandboxTurnStats.Empty.eventTotal, 0)
        assertNull(h.reason)
    }
}
