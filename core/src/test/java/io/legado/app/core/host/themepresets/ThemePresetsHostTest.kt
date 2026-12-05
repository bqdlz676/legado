package io.legado.app.core.host.themepresets

import io.legado.app.core.host.themepresets.PresetItem
import io.legado.app.core.host.themepresets.ThemePresetsEvent
import io.legado.app.core.host.themepresets.ThemePresetsHost
import io.legado.app.core.host.themepresets.ThemePresetsMark
import io.legado.app.core.host.themepresets.ThemePresetsStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 主题预设面板状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ThemePresetsHostTest {

    private fun readyHost(): ThemePresetsHost {
        val h = ThemePresetsHost()
        h.dispatch(
            ThemePresetsEvent.DataReady(
                listOf(
                    PresetItem("builtin-ink", "墨色", 0xFF000000.toInt(), 0xFFFFFFFF.toInt(), builtin = true),
                    PresetItem("builtin-paper", "绢帛", 0xFFF5EFE0.toInt(), 0xFF3B332A.toInt(), builtin = true),
                ),
            ),
        )
        return h
    }

    @Test
    fun `dataReady with items reaches ready stage`() {
        val h = readyHost()
        assertEquals(ThemePresetsStage.Ready, h.stage)
        assertEquals(2, h.state.items.size)
    }

    @Test
    fun `apply updates appliedId and clears dirty`() {
        val h = readyHost()
        h.dispatch(ThemePresetsEvent.Apply("builtin-ink"))
        assertEquals("builtin-ink", h.state.appliedId)
        assertFalse(h.state.dirty)
    }

    @Test
    fun `apply unknown id counts rejected`() {
        val h = readyHost()
        h.dispatch(ThemePresetsEvent.Apply("ghost"))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ThemePresetsMark.REJECTED, h.lastMark)
    }

    @Test
    fun `delete builtin preset is rejected`() {
        val h = readyHost()
        h.dispatch(ThemePresetsEvent.DeleteCustom("builtin-ink"))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(2, h.state.items.size)
        assertEquals(ThemePresetsMark.REJECTED, h.lastMark)
    }

    @Test
    fun `delete custom preset removes it`() {
        val h = readyHost()
        h.dispatch(ThemePresetsEvent.AddCustom(PresetItem("c1", "霁蓝", 0xFF1B3A5B.toInt(), 0xFFE8EEF5.toInt(), builtin = false)))
        h.dispatch(ThemePresetsEvent.DeleteCustom("c1"))
        assertEquals(2, h.state.items.size)
    }

    @Test
    fun `duplicate custom name gets suffix two and counts renamed`() {
        val h = readyHost()
        h.dispatch(ThemePresetsEvent.AddCustom(PresetItem("c1", "墨色", 0xFF1B3A5B.toInt(), 0xFFE8EEF5.toInt(), builtin = false)))
        assertEquals("墨色(2)", h.state.items.last().name)
        assertEquals(1, h.stats.renamedCount)
        assertEquals(ThemePresetsMark.RENAMED, h.lastMark)
    }

    @Test
    fun `third duplicate name gets suffix three`() {
        val h = readyHost()
        h.dispatch(ThemePresetsEvent.AddCustom(PresetItem("c1", "墨色", 0xFF1B3A5B.toInt(), 0xFFE8EEF5.toInt(), builtin = false)))
        h.dispatch(ThemePresetsEvent.AddCustom(PresetItem("c2", "墨色", 0xFF1B3A5B.toInt(), 0xFFE8EEF5.toInt(), builtin = false)))
        assertEquals("墨色(3)", h.state.items.last().name)
        assertEquals(2, h.stats.renamedCount)
    }

    @Test
    fun `low contrast preset still applies and counts lowContrast`() {
        val h = readyHost()
        h.dispatch(ThemePresetsEvent.AddCustom(PresetItem("c1", "灰蒙", 0xFF808080.toInt(), 0xFF888888.toInt(), builtin = false)))
        h.dispatch(ThemePresetsEvent.Apply("c1"))
        assertEquals("c1", h.state.appliedId)
        assertEquals(1, h.stats.lowContrastCount)
        assertEquals(ThemePresetsStage.Degraded, h.stage)
    }

    @Test
    fun `custom beyond cap is rejected`() {
        val h = ThemePresetsHost()
        h.dispatch(ThemePresetsEvent.DataReady(emptyList()))
        for (k in 1..20) {
            h.dispatch(
                ThemePresetsEvent.AddCustom(
                    PresetItem("c$k", "定制$k", 0xFF102030.toInt(), 0xFFDDE6EE.toInt(), builtin = false),
                ),
            )
        }
        h.dispatch(
            ThemePresetsEvent.AddCustom(
                PresetItem("c21", "溢出", 0xFF102030.toInt(), 0xFFDDE6EE.toInt(), builtin = false),
            ),
        )
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(20, h.state.items.size)
    }

    @Test
    fun `reset clears all presets to empty`() {
        val h = readyHost()
        h.dispatch(ThemePresetsEvent.Apply("builtin-ink"))
        h.dispatch(ThemePresetsEvent.Reset)
        assertEquals(ThemePresetsStage.Empty, h.stage)
        assertTrue(h.state.items.isEmpty())
        assertNull(h.state.appliedId)
    }

    @Test
    fun `clean high contrast preset reaches ready`() {
        val h = readyHost()
        h.dispatch(ThemePresetsEvent.Apply("builtin-paper"))
        assertEquals(ThemePresetsStage.Ready, h.stage)
        assertEquals(0, h.stats.lowContrastCount)
    }

    @Test
    fun `blank name custom enters failed`() {
        val h = readyHost()
        h.dispatch(ThemePresetsEvent.AddCustom(PresetItem("bad", "  ", 0xFF102030.toInt(), 0xFFDDE6EE.toInt(), builtin = false)))
        assertEquals(ThemePresetsStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `deleting applied custom clears appliedId`() {
        val h = readyHost()
        h.dispatch(ThemePresetsEvent.AddCustom(PresetItem("c1", "霁蓝", 0xFF1B3A5B.toInt(), 0xFFE8EEF5.toInt(), builtin = false)))
        h.dispatch(ThemePresetsEvent.Apply("c1"))
        h.dispatch(ThemePresetsEvent.DeleteCustom("c1"))
        assertNull(h.state.appliedId)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = readyHost()
        h.dispatch(ThemePresetsEvent.Apply("builtin-ink"))
        val snap = h.stats.snapshot()
        assertEquals(4, snap.size)
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["renamedCount"])
        assertEquals(0, snap["lowContrastCount"])
    }
}
