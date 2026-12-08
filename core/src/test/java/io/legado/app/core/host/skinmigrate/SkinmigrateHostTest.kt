package io.legado.app.core.host.skinmigrate

import io.legado.app.core.host.skinmigrate.MigrateEvent
import io.legado.app.core.host.skinmigrate.MigrateMark
import io.legado.app.core.host.skinmigrate.MigrateStage
import io.legado.app.core.host.skinmigrate.MigrateToken
import io.legado.app.core.host.skinmigrate.SkinmigrateHost
import io.legado.app.core.host.skinmigrate.SkinmigrateStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 旧皮肤迁移单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class SkinmigrateHostTest {

    private fun importLegacy(legacy: Map<String, Int>): SkinmigrateHost {
        val h = SkinmigrateHost()
        h.dispatch(MigrateEvent.Import(legacy = legacy, nowMs = 1L))
        return h
    }

    @Test
    fun `fresh host starts empty with no migration`() {
        val h = SkinmigrateHost()
        assertEquals(MigrateStage.Empty, h.stage)
        assertTrue(h.state.table.isEmpty())
        assertTrue(h.state.pending.isEmpty())
        assertEquals(0, h.state.migrated)
    }

    @Test
    fun `english keys migrate into new token table`() {
        val h = importLegacy(
            mapOf(
                "paper" to 0xF5EFE0,
                "ink" to 0x2B2620,
                "gold" to 0xC9A24B,
                "vermilion" to 0xB03A2E,
            ),
        )
        assertEquals(4, h.state.table.size)
        assertEquals(0xF5EFE0, h.state.table[MigrateToken.PAPER])
        assertEquals(0x2B2620, h.state.table[MigrateToken.INK])
        assertEquals(0xC9A24B, h.state.table[MigrateToken.GOLD])
        assertEquals(0xB03A2E, h.state.table[MigrateToken.VERMILION])
        assertEquals(4, h.stats.migratedCount)
    }

    @Test
    fun `chinese aliases migrate into new token table`() {
        val h = importLegacy(
            mapOf(
                "纸" to 0xF5EFE0,
                "墨" to 0x2B2620,
                "金" to 0xC9A24B,
                "朱" to 0xB03A2E,
            ),
        )
        assertEquals(4, h.state.table.size)
        assertEquals(0xC9A24B, h.state.table[MigrateToken.GOLD])
    }

    @Test
    fun `unknown key lands in pending with unknown reason`() {
        val h = importLegacy(mapOf("unknown_field" to 0x123456))
        assertTrue(h.state.table.isEmpty())
        assertEquals(1, h.state.pending.size)
        assertEquals("UNKNOWN", h.state.pending[0].reason)
        assertEquals(1, h.stats.unknownCount)
        assertEquals(MigrateStage.Degraded, h.stage)
    }

    @Test
    fun `conflict keeps old table value and registers proposed legacy color`() {
        val h = SkinmigrateHost()
        h.dispatch(MigrateEvent.Import(legacy = mapOf("paper" to 0x111111), nowMs = 1L))
        h.dispatch(MigrateEvent.Import(legacy = mapOf("paper" to 0x222222), nowMs = 2L))
        assertEquals(0x111111, h.state.table[MigrateToken.PAPER])
        assertEquals(1, h.state.pending.size)
        val item = h.state.pending[0]
        assertEquals("paper", item.key)
        assertEquals(0x222222, item.legacyColor)
        assertEquals("CONFLICT", item.reason)
        assertEquals(1, h.stats.conflictCount)
        assertEquals(MigrateMark.CONFLICT, h.lastMark)
    }

    @Test
    fun `pending item carries key legacy color and reason`() {
        val h = importLegacy(mapOf("stray" to 0x654321))
        val item = h.state.pending[0]
        assertEquals("stray", item.key)
        assertEquals(0x654321, item.legacyColor)
        assertTrue(item.reason.isNotEmpty())
    }

    @Test
    fun `invalid color is rejected and skipped`() {
        val h = importLegacy(mapOf("paper" to -1, "ink" to 0x2B2620))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(1, h.state.table.size)
        assertEquals(0x2B2620, h.state.table[MigrateToken.INK])
    }

    @Test
    fun `confirm removes pending item by key`() {
        val h = importLegacy(mapOf("stray" to 0x654321, "paper" to 0xF5EFE0))
        h.dispatch(MigrateEvent.Confirm(key = "stray", nowMs = 2L))
        assertTrue(h.state.pending.isEmpty())
        assertEquals(0xF5EFE0, h.state.table[MigrateToken.PAPER])
    }

    @Test
    fun `repeated identical value raises no conflict`() {
        val h = SkinmigrateHost()
        h.dispatch(MigrateEvent.Import(legacy = mapOf("gold" to 0xC9A24B), nowMs = 1L))
        h.dispatch(MigrateEvent.Import(legacy = mapOf("gold" to 0xC9A24B), nowMs = 2L))
        assertEquals(0, h.stats.conflictCount)
        assertTrue(h.state.pending.isEmpty())
        assertEquals(MigrateStage.Ready, h.stage)
    }

    @Test
    fun `degraded stage once an unknown key appears`() {
        val h = importLegacy(mapOf("weapon" to 0xABCDEF))
        assertEquals(MigrateStage.Degraded, h.stage)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = importLegacy(mapOf("paper" to 0xF5EFE0, "weapon" to 0xABCDEF))
        h.dispatch(MigrateEvent.Reset)
        assertEquals(MigrateStage.Empty, h.stage)
        assertTrue(h.state.table.isEmpty())
        assertTrue(h.state.pending.isEmpty())
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.unknownCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = importLegacy(mapOf("paper" to 0xF5EFE0, "weapon" to 0xABCDEF))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["unknownCount"])
        val emptySnap = SkinmigrateStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `migrated count equals table size`() {
        val h = importLegacy(mapOf("ink" to 0x2B2620, "朱" to 0xB03A2E, "loose" to 0x010203))
        assertEquals(h.state.table.size, h.state.migrated)
        assertEquals(2, h.state.migrated)
    }

    // 主路径：色值 0x000000 为打包色下限等号合法，迁入纸令牌，不拒入。
    @Test
    fun `black zero lower bound migrates`() {
        val h = importLegacy(mapOf("paper" to 0x000000))
        assertEquals(0, h.stats.rejectedCount)
        assertEquals(0, h.state.table[MigrateToken.PAPER])
        assertEquals(1, h.stats.migratedCount)
    }

    // 边界：色值 0xFFFFFF 为打包色上限等号合法，迁入墨令牌，不拒入。
    @Test
    fun `white upper bound migrates`() {
        val h = importLegacy(mapOf("ink" to 0xFFFFFF))
        assertEquals(0, h.stats.rejectedCount)
        assertEquals(0xFFFFFF, h.state.table[MigrateToken.INK])
        assertEquals(1, h.stats.migratedCount)
    }
}
