package io.legado.app.core.host.terraincontour

import io.legado.app.core.host.terraincontour.ContourEvent
import io.legado.app.core.host.terraincontour.ContourLevel
import io.legado.app.core.host.terraincontour.ContourMark
import io.legado.app.core.host.terraincontour.ContourStage
import io.legado.app.core.host.terraincontour.TerrainContourHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 等高线层级状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class TerrainContourHostTest {

    private fun host() = TerrainContourHost()

    private fun lvl(elevation: Float, visible: Boolean = true) =
        ContourLevel(elevation = elevation, visible = visible, labelEvery = 2)

    @Test
    fun `fresh host empty with default density`() {
        val h = host()
        assertEquals(ContourStage.Empty, h.stage)
        assertEquals(TerrainContourHost.DEFAULT_DENSITY, h.state.density, 1e-6f)
        assertTrue(h.state.levels.isEmpty())
    }

    @Test
    fun `set levels sorted ascending by elevation`() {
        val h = host()
        h.dispatch(ContourEvent.SetLevels(listOf(lvl(300f), lvl(100f), lvl(200f))))
        assertEquals(listOf(100f, 200f, 300f), h.state.levels.map { it.elevation })
    }

    @Test
    fun `duplicate elevation keeps first and counts deduped`() {
        val h = host()
        h.dispatch(ContourEvent.SetLevels(listOf(lvl(100f), lvl(100.0005f))))
        assertEquals(1, h.state.levels.size)
        assertEquals(100f, h.state.levels.first().elevation, 1e-6f)
        assertEquals(1, h.stats.dedupedCount)
    }

    @Test
    fun `density clamps to upper bound and counts clamped`() {
        val h = host()
        h.dispatch(ContourEvent.SetDensity(1.5f))
        assertEquals(1f, h.state.density, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `density clamps to lower bound and counts clamped`() {
        val h = host()
        h.dispatch(ContourEvent.SetDensity(-0.2f))
        assertEquals(0f, h.state.density, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `non finite density rejected and keeps previous density`() {
        val h = host()
        h.dispatch(ContourEvent.SetDensity(0.6f))
        assertEquals(0.6f, h.state.density, 1e-6f)
        h.dispatch(ContourEvent.SetDensity(Float.NaN))
        h.dispatch(ContourEvent.SetDensity(Float.POSITIVE_INFINITY))
        h.dispatch(ContourEvent.SetDensity(Float.NEGATIVE_INFINITY))
        assertEquals(0.6f, h.state.density, 1e-6f)
        assertEquals(3, h.stats.invalidCount)
        assertEquals(ContourMark.INVALID, h.lastMark)
        assertEquals("NON_FINITE", h.lastHint)
    }

    @Test
    fun `high density yields label every one`() {
        val h = host()
        h.dispatch(ContourEvent.SetLevels(listOf(lvl(100f), lvl(200f))))
        h.dispatch(ContourEvent.SetDensity(0.9f))
        assertTrue(h.state.levels.all { it.labelEvery == 1 })
    }

    @Test
    fun `low density yields label every five`() {
        val h = host()
        h.dispatch(ContourEvent.SetLevels(listOf(lvl(100f), lvl(200f))))
        h.dispatch(ContourEvent.SetDensity(0.1f))
        assertTrue(h.state.levels.all { it.labelEvery == 5 })
    }

    @Test
    fun `mid densities yield two and three`() {
        val h = host()
        h.dispatch(ContourEvent.SetLevels(listOf(lvl(100f))))
        h.dispatch(ContourEvent.SetDensity(0.6f))
        assertEquals(2, h.state.levels.first().labelEvery)
        h.dispatch(ContourEvent.SetDensity(0.3f))
        assertEquals(3, h.state.levels.first().labelEvery)
    }

    @Test
    fun `label every always in allowed set`() {
        val h = host()
        h.dispatch(ContourEvent.SetLevels(listOf(lvl(100f))))
        val allowed = setOf(1, 2, 3, 5)
        var d = 0.0f
        while (d <= 1.0f) {
            h.dispatch(ContourEvent.SetDensity(d))
            assertTrue(h.state.levels.first().labelEvery in allowed)
            d += 0.1f
        }
    }

    @Test
    fun `toggle matches within tolerance and flips visible`() {
        val h = host()
        h.dispatch(ContourEvent.SetLevels(listOf(lvl(100f))))
        h.dispatch(ContourEvent.ToggleLevel(100.0002f))
        assertFalse(h.state.levels.first().visible)
    }

    @Test
    fun `toggle no match counts invalid and keeps state`() {
        val h = host()
        h.dispatch(ContourEvent.SetLevels(listOf(lvl(100f))))
        h.dispatch(ContourEvent.ToggleLevel(999f))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(ContourMark.INVALID, h.lastMark)
        assertEquals("NO_MATCH", h.lastHint)
        assertTrue(h.state.levels.first().visible)
    }

    @Test
    fun `empty levels land empty stage`() {
        val h = host()
        h.dispatch(ContourEvent.SetLevels(emptyList()))
        assertEquals(ContourStage.Empty, h.stage)
    }

    @Test
    fun `reset clears levels and restores default density`() {
        val h = host()
        h.dispatch(ContourEvent.SetLevels(listOf(lvl(100f))))
        h.dispatch(ContourEvent.Reset)
        assertTrue(h.state.levels.isEmpty())
        assertEquals(TerrainContourHost.DEFAULT_DENSITY, h.state.density, 1e-6f)
        assertEquals(ContourStage.Empty, h.stage)
    }

    @Test
    fun `invalid match degrades stage`() {
        val h = host()
        h.dispatch(ContourEvent.SetLevels(listOf(lvl(100f))))
        h.dispatch(ContourEvent.ToggleLevel(999f))
        assertEquals(ContourStage.Degraded, h.stage)
    }

    // 主路径：密度 0.0 等号为合法下限，不触发钳制，落低密度档标签 5。
    @Test
    fun `density zero equal lower bound not clamped`() {
        val h = host()
        h.dispatch(ContourEvent.SetLevels(listOf(lvl(100f))))
        h.dispatch(ContourEvent.SetDensity(0.0f))
        assertEquals(0f, h.state.density, 1e-6f)
        assertEquals(0, h.stats.clampedCount)
        assertEquals(5, h.state.levels.first().labelEvery)
    }

    // 边界：密度恰在 0.5 阈值等号，归中档标签 2，不归低档 3。
    @Test
    fun `label threshold zero point five equal yields two`() {
        val h = host()
        h.dispatch(ContourEvent.SetLevels(listOf(lvl(100f))))
        h.dispatch(ContourEvent.SetDensity(0.5f))
        assertEquals(2, h.state.levels.first().labelEvery)
    }
}
