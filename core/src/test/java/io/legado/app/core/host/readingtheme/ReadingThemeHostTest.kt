package io.legado.app.core.host.readingtheme

import io.legado.app.core.host.readingtheme.ReadingThemeEvent
import io.legado.app.core.host.readingtheme.ReadingThemeHost
import io.legado.app.core.host.readingtheme.ReadingThemeModel
import io.legado.app.core.host.readingtheme.ThemeKind
import io.legado.app.core.host.readingtheme.ThemeMark
import io.legado.app.core.host.readingtheme.ThemePalette
import io.legado.app.core.host.readingtheme.ThemeStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读主题状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingThemeHostTest {

    private fun host() = ReadingThemeHost()

    private fun light(h: ReadingThemeHost, lux: Int) {
        h.dispatch(ReadingThemeEvent.LightLevel(lux))
    }

    @Test
    fun `initial snapshot is day empty and auto night off`() {
        val h = host()
        assertEquals(ThemeStage.Empty, h.stage)
        assertEquals(ThemeKind.DAY, h.state.kind)
        assertFalse(h.state.autoNight)
        assertEquals(ReadingThemeModel.DayPalette, h.state.palette)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `set kind switches to builtin palette and counts switch`() {
        val h = host()
        h.dispatch(ReadingThemeEvent.SetKind(ThemeKind.PAPER))
        assertEquals(ThemeKind.PAPER, h.state.kind)
        assertEquals(ReadingThemeModel.PaperPalette, h.state.palette)
        assertEquals(1, h.stats.switchCount)
        assertEquals(ThemeMark.PLAIN, h.lastMark)
    }

    @Test
    fun `repeated set same kind is idempotent and counts no switch`() {
        val h = host()
        h.dispatch(ReadingThemeEvent.SetKind(ThemeKind.NIGHT))
        h.dispatch(ReadingThemeEvent.SetKind(ThemeKind.NIGHT))
        assertEquals(1, h.stats.switchCount)
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ThemeMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `auto night low lux switches to night`() {
        val h = host()
        h.dispatch(ReadingThemeEvent.AutoNight(true))
        light(h, 10)
        assertEquals(ThemeKind.NIGHT, h.state.kind)
        assertEquals(ReadingThemeModel.NightPalette, h.state.palette)
        assertEquals(ThemeStage.Ready, h.stage)
    }

    @Test
    fun `auto night high lux switches back to day`() {
        val h = host()
        h.dispatch(ReadingThemeEvent.AutoNight(true))
        light(h, 10)
        light(h, 200)
        assertEquals(ThemeKind.DAY, h.state.kind)
        // 10 已低于夜阈切到夜（计一次），200 越昼阈切回昼（再计一次），两向跨界都入 switchCount。
        assertEquals(2, h.stats.switchCount)
    }

    @Test
    fun `middle lux band stays put and counts hysteresis`() {
        val h = host()
        h.dispatch(ReadingThemeEvent.AutoNight(true))
        light(h, 10)
        light(h, 60)
        assertEquals(ThemeKind.NIGHT, h.state.kind)
        assertEquals(1, h.stats.hysteresisCount)
        assertEquals(ThemeMark.HYSTERESIS, h.lastMark)
    }

    @Test
    fun `boundary lux twenty and one hundred twenty stay in band`() {
        val h = host()
        h.dispatch(ReadingThemeEvent.AutoNight(true))
        light(h, 20)
        assertEquals(ThemeKind.DAY, h.state.kind)
        light(h, 120)
        assertEquals(2, h.stats.hysteresisCount)
    }

    @Test
    fun `auto night off ignores light level and counts ignored`() {
        val h = host()
        h.dispatch(ReadingThemeEvent.AutoNight(true))
        light(h, 10)
        h.dispatch(ReadingThemeEvent.AutoNight(false))
        light(h, 5)
        assertEquals(ThemeKind.NIGHT, h.state.kind)
        assertEquals(1, h.stats.ignoredCount)
        assertEquals(ThemeMark.IGNORED, h.lastMark)
    }

    @Test
    fun `compliant override changes palette but keeps kind`() {
        val h = host()
        h.dispatch(ReadingThemeEvent.SetKind(ThemeKind.EYE_CARE))
        val custom = ThemePalette(0xFF222222.toInt(), 0xFFEEEEEE.toInt(), 0xFFAA8800.toInt(), 7.5f)
        h.dispatch(ReadingThemeEvent.Override(custom))
        assertEquals(ThemeKind.EYE_CARE, h.state.kind)
        assertEquals(custom, h.state.palette)
        assertEquals(0, h.stats.lowContrastCount)
        assertEquals(ThemeMark.PLAIN, h.lastMark)
    }

    @Test
    fun `low contrast override keeps kind and counts low contrast`() {
        val h = host()
        val weak = ThemePalette(0xFF888888.toInt(), 0xFF777777.toInt(), 0xFF666666.toInt(), 2.1f)
        h.dispatch(ReadingThemeEvent.Override(weak))
        assertEquals(ThemeKind.DAY, h.state.kind)
        assertEquals(weak, h.state.palette)
        assertEquals(1, h.stats.lowContrastCount)
        assertEquals(ThemeMark.LOW_CONTRAST, h.lastMark)
        assertEquals(ThemeStage.Degraded, h.stage)
    }

    @Test
    fun `negative lux fails and counts invalid`() {
        val h = host()
        h.dispatch(ReadingThemeEvent.AutoNight(true))
        light(h, -3)
        assertEquals(ThemeStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(ThemeMark.INVALID, h.lastMark)
    }

    @Test
    fun `nan contrast fails and counts invalid`() {
        val h = host()
        val broken = ThemePalette(1, 2, 3, Float.NaN)
        h.dispatch(ReadingThemeEvent.Override(broken))
        assertEquals(ThemeStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `infinite contrast fails and counts invalid`() {
        val h = host()
        val inf = ThemePalette(1, 2, 3, Float.POSITIVE_INFINITY)
        h.dispatch(ReadingThemeEvent.Override(inf))
        assertEquals(ThemeStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(ThemeMark.INVALID, h.lastMark)
        val h2 = host()
        val negInf = ThemePalette(1, 2, 3, Float.NEGATIVE_INFINITY)
        h2.dispatch(ReadingThemeEvent.Override(negInf))
        assertEquals(ThemeStage.Failed, h2.stage)
        assertEquals(1, h2.stats.invalidCount)
    }

    @Test
    fun `reset restores day empty and keeps accumulated stats`() {
        val h = host()
        h.dispatch(ReadingThemeEvent.AutoNight(true))
        light(h, 10)
        h.dispatch(ReadingThemeEvent.Reset)
        assertEquals(ThemeKind.DAY, h.state.kind)
        assertFalse(h.state.autoNight)
        assertEquals(ThemeStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `five builtin palettes are present and compliant`() {
        ThemeKind.entries.forEach { kind ->
            val pal = ReadingThemeModel.paletteFor(kind)
            assertTrue(pal.contrast >= ReadingThemeModel.MIN_CONTRAST)
        }
        assertEquals(5, ReadingThemeModel.Builtin.size)
    }

    @Test
    fun `stats snapshot exposes stable keys`() {
        val h = host()
        h.dispatch(ReadingThemeEvent.AutoNight(false))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["lowContrastCount"])
        assertEquals(0, snap["hysteresisCount"])
    }

    @Test
    fun `light level before auto night is ignored`() {
        val h = host()
        light(h, 2)
        assertEquals(ThemeKind.DAY, h.state.kind)
        assertEquals(1, h.stats.ignoredCount)
        assertEquals(ThemeStage.Ready, h.stage)
    }

    // 主路径：显式切纸墨 + 光感低于下限切夜间，两条落位切换各计一次，switchCount=2。
    @Test
    fun `switch count accumulates explicit and light-driven switches`() {
        val h = host()
        h.dispatch(ReadingThemeEvent.SetKind(ThemeKind.PAPER))
        h.dispatch(ReadingThemeEvent.AutoNight(true))
        light(h, 10)
        assertEquals(ThemeKind.NIGHT, h.state.kind)
        assertEquals(2, h.stats.switchCount)
    }

    // 边界：初始日间进滞回中间区间 lux=60，保持 DAY 不切夜，计滞回 1。
    @Test
    fun `day entering hysteresis band stays day`() {
        val h = host()
        h.dispatch(ReadingThemeEvent.AutoNight(true))
        light(h, 60)
        assertEquals(ThemeKind.DAY, h.state.kind)
        assertEquals(1, h.stats.hysteresisCount)
        assertEquals(ThemeMark.HYSTERESIS, h.lastMark)
    }
}
