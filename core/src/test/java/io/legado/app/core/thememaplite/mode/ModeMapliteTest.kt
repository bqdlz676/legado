package io.legado.app.core.thememaplite.mode

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 模式层单测（纯 JVM，只用 org.junit）。
 * 覆盖：三模式别名解析、缺失回落、非法拒绝留痕、覆盖表隔离、键值掩码、时刻戳透传。
 */
class ModeMapliteTest {

    private val nightBg = 0xFF1B1B1F.toInt()
    private val dayBg = 0xFFF6F1E6.toInt()

    private fun table(): ModeOverrideTable = ModeOverrideTable.of(
        ThemeMode.NIGHT to mapOf("background" to nightBg),
        ThemeMode.DAY to mapOf("background" to dayBg),
    )

    // —— 枚举解析 ——

    @Test
    fun `fromKey resolves day aliases`() {
        assertEquals(ThemeMode.DAY, ThemeMode.fromKey("日读"))
        assertEquals(ThemeMode.DAY, ThemeMode.fromKey("day"))
        assertEquals(ThemeMode.DAY, ThemeMode.DEFAULT)
    }

    @Test
    fun `fromKey resolves night and eye care`() {
        assertEquals(ThemeMode.NIGHT, ThemeMode.fromKey("夜"))
        assertEquals(ThemeMode.EYE_CARE, ThemeMode.fromKey("护眼"))
    }

    @Test
    fun `fromKey rejects blank and unknown`() {
        assertNull(ThemeMode.fromKey(null))
        assertNull(ThemeMode.fromKey(""))
        assertNull(ThemeMode.fromKey("  "))
        assertNull(ThemeMode.fromKey("雾夜"))
    }

    // —— 三态解析 ——

    @Test
    fun `parse missing on null and blank`() {
        assertTrue(ModeFallback.parse(null) is ModeParse.Missing)
        assertTrue(ModeFallback.parse("   ") is ModeParse.Missing)
    }

    @Test
    fun `parse rejected keeps unknown key`() {
        val parse = ModeFallback.parse("雾夜")
        assertTrue(parse is ModeParse.Rejected)
        assertEquals("雾夜", (parse as ModeParse.Rejected).key)
        assertTrue(parse.reason.isNotEmpty())
    }

    @Test
    fun `parse ok for recognized alias`() {
        val parse = ModeFallback.parse("护眼")
        assertTrue(parse is ModeParse.Ok)
        assertEquals(ThemeMode.EYE_CARE, (parse as ModeParse.Ok).mode)
    }

    // —— 门面决议 ——

    @Test
    fun `resolved carries mode overrides and timestamp`() {
        val outcome = ModeResolver.resolve("夜", table(), 1700L)
        assertTrue(outcome is ModeResolver.ModeOutcome.Resolved)
        val resolved = outcome as ModeResolver.ModeOutcome.Resolved
        assertEquals(ThemeMode.NIGHT, resolved.mode)
        assertEquals(nightBg, resolved.overrides["background"])
        assertEquals(1700L, resolved.nowMs)
    }

    @Test
    fun `missing mode falls back to default day`() {
        val outcome = ModeResolver.resolve(null, table(), 1800L)
        assertTrue(outcome is ModeResolver.ModeOutcome.FallbackDefault)
        val fallback = outcome as ModeResolver.ModeOutcome.FallbackDefault
        assertEquals(ThemeMode.DAY, fallback.mode)
        assertEquals(1800L, fallback.nowMs)
        assertTrue(fallback.reason.isNotEmpty())
    }

    @Test
    fun `rejected outcome keeps key reason and timestamp`() {
        val outcome = ModeResolver.resolve("雾夜", table(), 1900L)
        assertTrue(outcome is ModeResolver.ModeOutcome.Rejected)
        val rejected = outcome as ModeResolver.ModeOutcome.Rejected
        assertEquals("雾夜", rejected.key)
        assertEquals(1900L, rejected.nowMs)
        assertTrue(rejected.reason.isNotEmpty())
    }

    // —— 覆盖表隔离 ——

    @Test
    fun `override missing key returns null`() {
        assertNull(table().overrideFor(ThemeMode.NIGHT, "accent"))
    }

    @Test
    fun `eye care overrides isolated from day`() {
        assertNull(table().overrideFor(ThemeMode.EYE_CARE, "background"))
        assertEquals(dayBg, table().overrideFor(ThemeMode.DAY, "background"))
    }

    @Test
    fun `override map empty for unconfigured mode`() {
        assertTrue(table().overrideMap(ThemeMode.EYE_CARE).isEmpty())
    }

    @Test
    fun `mask strips high dirty bits`() {
        val dirty = 0x1234EAF0E2.toInt()
        val single = ModeOverrideTable.of(ThemeMode.EYE_CARE to mapOf("background" to dirty))
        assertEquals(0x34EAF0E2.toInt(), single.overrideFor(ThemeMode.EYE_CARE, "background"))
    }

    @Test
    fun `empty table resolves every mode with no overrides`() {
        val outcome = ModeResolver.resolve("day", ModeOverrideTable.empty(), 2000L)
        assertTrue(outcome is ModeResolver.ModeOutcome.Resolved)
        assertTrue((outcome as ModeResolver.ModeOutcome.Resolved).overrides.isEmpty())
    }
}
