package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * w45 电量百分比文本口径纯 JVM 单测（离线，不触 Compose / View / Context）。
 *
 * 覆盖：三种格式常规输出；`-1` / 负数不可达返空串；`0` / `100` 边界；`101` 越界夹取；
 * 默认值等于现状；格式切换不改变 `0` / `100` 边界与不可达行为。
 */
class InkChromeBatteryFormatTest {

    private fun text(percent: Int, format: BatteryTextFormat): String =
        InkChromeValues.batteryPercentText(percent, format)

    // ---- 三种格式常规输出（percent = 72） ----

    @Test
    fun `PLAIN_PERCENT 72 输出带百分号 72pct`() {
        assertEquals("72%", text(72, BatteryTextFormat.PLAIN_PERCENT))
    }

    @Test
    fun `BARE_NUMBER 72 输出裸数字 72`() {
        assertEquals("72", text(72, BatteryTextFormat.BARE_NUMBER))
    }

    @Test
    fun `PREFIXED 72 输出前缀短语 电量 72pct`() {
        assertEquals("电量 72%", text(72, BatteryTextFormat.PREFIXED))
    }

    // ---- 0 边界 ----

    @Test
    fun `0 边界 PLAIN_PERCENT 输出 0pct`() {
        assertEquals("0%", text(0, BatteryTextFormat.PLAIN_PERCENT))
    }

    @Test
    fun `0 边界 BARE_NUMBER 输出 0`() {
        assertEquals("0", text(0, BatteryTextFormat.BARE_NUMBER))
    }

    @Test
    fun `0 边界 PREFIXED 输出 电量 0pct`() {
        assertEquals("电量 0%", text(0, BatteryTextFormat.PREFIXED))
    }

    // ---- 100 边界 ----

    @Test
    fun `100 边界 PLAIN_PERCENT 输出 100pct`() {
        assertEquals("100%", text(100, BatteryTextFormat.PLAIN_PERCENT))
    }

    @Test
    fun `100 边界 BARE_NUMBER 输出 100`() {
        assertEquals("100", text(100, BatteryTextFormat.BARE_NUMBER))
    }

    @Test
    fun `100 边界 PREFIXED 输出 电量 100pct`() {
        assertEquals("电量 100%", text(100, BatteryTextFormat.PREFIXED))
    }

    // ---- 不可达：-1 / 负数 ----

    @Test
    fun `-1 不可达 三种格式均返空串`() {
        assertEquals("", text(-1, BatteryTextFormat.PLAIN_PERCENT))
        assertEquals("", text(-1, BatteryTextFormat.BARE_NUMBER))
        assertEquals("", text(-1, BatteryTextFormat.PREFIXED))
    }

    @Test
    fun `-5 负百分比不可达 三种格式均返空串`() {
        assertEquals("", text(-5, BatteryTextFormat.PLAIN_PERCENT))
        assertEquals("", text(-5, BatteryTextFormat.BARE_NUMBER))
        assertEquals("", text(-5, BatteryTextFormat.PREFIXED))
    }

    // ---- 越界夹取 ----

    @Test
    fun `101 越界按夹取 100 渲染 三种格式`() {
        assertEquals("100%", text(101, BatteryTextFormat.PLAIN_PERCENT))
        assertEquals("100", text(101, BatteryTextFormat.BARE_NUMBER))
        assertEquals("电量 100%", text(101, BatteryTextFormat.PREFIXED))
    }

    // ---- 默认值等于现状 ----

    @Test
    fun `默认文本槽口径等于现状 PLAIN_PERCENT`() {
        assertEquals(BatteryTextFormat.PLAIN_PERCENT, InkChromeValues.defaultBatteryTextSlotFormat)
    }

    @Test
    fun `默认图标壳内数字口径等于现状 BARE_NUMBER`() {
        assertEquals(BatteryTextFormat.BARE_NUMBER, InkChromeValues.defaultBatteryIconNumberFormat)
    }

    @Test
    fun `默认组合 72 文本槽 72pct 图标槽 72 现状观感逐字不变`() {
        assertEquals("72%", text(72, InkChromeValues.defaultBatteryTextSlotFormat))
        assertEquals("72", text(72, InkChromeValues.defaultBatteryIconNumberFormat))
    }

    // ---- 格式切换不改变边界与不可达行为 ----

    @Test
    fun `格式切换不改变 0 边界 三种格式均保留 0`() {
        assertTrue(text(0, BatteryTextFormat.PLAIN_PERCENT).contains("0"))
        assertTrue(text(0, BatteryTextFormat.BARE_NUMBER).contains("0"))
        assertTrue(text(0, BatteryTextFormat.PREFIXED).contains("0"))
    }

    @Test
    fun `格式切换不改变 100 边界 三种格式均落在 100`() {
        assertEquals("100%", text(100, BatteryTextFormat.PLAIN_PERCENT))
        assertEquals("100", text(100, BatteryTextFormat.BARE_NUMBER))
        assertEquals("电量 100%", text(100, BatteryTextFormat.PREFIXED))
    }

    @Test
    fun `50 中值 三格式逐字钉值`() {
        // 50 ≥ 0 夹取仍为 50：PLAIN `50%`、BARE `50`、PREFIXED `电量 50%`。
        assertEquals("50%", text(50, BatteryTextFormat.PLAIN_PERCENT))
        assertEquals("50", text(50, BatteryTextFormat.BARE_NUMBER))
        assertEquals("电量 50%", text(50, BatteryTextFormat.PREFIXED))
    }
}
