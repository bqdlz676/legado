package io.legado.app.ui.book.read.ink

import io.legado.app.help.config.ReaderInfoValues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * w35 电量「图标 + 内嵌数值」槽纯 JVM 单测（离线，不触 Compose / View / Context）。
 *
 * 覆盖：两种标记互不误判；不可达 -1 不上屏；0% / 100% 边界；101 / -5 夹取；
 * `abc` 不可解析；纯图标槽 ≠ 数值槽；`showText` 默认 false 二进制兼容；20dp 阈值；
 * Six 装配编码（标记一 / 标记二 / 不可达空态）。
 */
class InkChromeBatteryTextTest {

    private fun values(battery: Int) = ReaderInfoValues(battery = battery)

    private fun specOf(percent: Int, showText: Boolean): BatteryIconSpec =
        batteryIconSpec(percent, showText = showText) ?: error("battery spec unavailable for $percent")

    // ---- 标记识别：两标记互不误判 ----

    @Test
    fun `标记二槽解析为内嵌数值规格 showText 为 true`() {
        val spec = batteryIconTextSpecOf("${BATTERY_NUMBER_MARKER}72")
        assertEquals(72, spec?.percent)
        assertEquals(0.72f, requireNotNull(spec).fillRatio, 1e-6f)
        assertTrue(spec?.showText == true)
    }

    @Test
    fun `标记一槽解析为纯图标规格 showText 为 false`() {
        val spec = batteryIconOnlySpecOf("${BATTERY_ICON_MARKER}72")
        assertEquals(72, spec?.percent)
        assertFalse(spec?.showText == true)
    }

    @Test
    fun `纯图标槽不被数值槽判定命中`() {
        assertNull(batteryIconTextSpecOf("${BATTERY_ICON_MARKER}72"))
    }

    @Test
    fun `数值槽不被纯图标判定命中`() {
        assertNull(batteryIconOnlySpecOf("${BATTERY_NUMBER_MARKER}72"))
    }

    @Test
    fun `通用解析两种标记均识别 旗标各自正确`() {
        assertTrue(batteryIconSpecOfSlotText("${BATTERY_ICON_MARKER}50")?.showText == false)
        assertTrue(batteryIconSpecOfSlotText("${BATTERY_NUMBER_MARKER}50")?.showText == true)
    }

    // ---- 不可达 / 夹取 ----

    @Test
    fun `不可达 -1 标记二不上屏 返回 null`() {
        assertNull(batteryIconTextSpecOf("${BATTERY_NUMBER_MARKER}-1"))
    }

    @Test
    fun `不可达 -1 标记一仍为 null 既有口径延续`() {
        assertNull(batteryIconOnlySpecOf("${BATTERY_ICON_MARKER}-1"))
        assertNull(batteryIconSpecOfSlotText("${BATTERY_NUMBER_MARKER}-1"))
    }

    @Test
    fun `负百分比 -5 标记二不可达 返回 null`() {
        assertNull(batteryIconTextSpecOf("${BATTERY_NUMBER_MARKER}-5"))
    }

    @Test
    fun `0 边界 标记二规格 0 填充比 0 内嵌数值`() {
        val spec = specOf(0, showText = true)
        assertEquals(0, spec.percent)
        assertEquals(0f, spec.fillRatio, 0f)
        assertTrue(spec.showText)
    }

    @Test
    fun `100 边界 标记二规格 100 填充比 1`() {
        val spec = specOf(100, showText = true)
        assertEquals(100, spec.percent)
        assertEquals(1f, spec.fillRatio, 0f)
    }

    @Test
    fun `101 越界夹取到 100 满格`() {
        val spec = batteryIconTextSpecOf("${BATTERY_NUMBER_MARKER}101")
        assertEquals(100, spec?.percent)
        assertEquals(1f, requireNotNull(spec).fillRatio, 0f)
    }

    // ---- 不可解析 / 普通文本 ----

    @Test
    fun `abc 不可解析 两种标记均返回 null`() {
        assertNull(batteryIconOnlySpecOf("${BATTERY_ICON_MARKER}abc"))
        assertNull(batteryIconTextSpecOf("${BATTERY_NUMBER_MARKER}abc"))
    }

    @Test
    fun `无标记前缀的纯数字文本 通用解析回落 null`() {
        // 通用解析只认标记前缀；裸数字 "72" 不是槽编码，回落普通文本路径。
        // "72%" / "08:30" / "" 通用 null 清单由 InkChromeBatteryIconTest.kt:147 承担（S6 合并自本件）。
        assertNull(batteryIconSpecOfSlotText("72"))
    }

    // ---- showText 旗标兼容 ----

    @Test
    fun `showText 默认 false 既有构造二进制兼容`() {
        val spec = batteryIconSpec(72)
        assertEquals(false, spec?.showText)
        assertEquals(72, spec?.percent)
        assertEquals(0.72f, requireNotNull(spec).fillRatio, 1e-6f)
        assertEquals(4, spec?.level)
    }

    @Test
    fun `显式 showText true 其余规格字段与纯图标口径等价`() {
        val plain = specOf(72, showText = false)
        val numbered = specOf(72, showText = true)
        assertEquals(plain.percent, numbered.percent)
        assertEquals(plain.fillRatio, numbered.fillRatio, 1e-6f)
        assertEquals(plain.level, numbered.level)
        assertTrue(numbered.showText)
        assertFalse(plain.showText)
    }

    // ---- 20dp 阈值 ----

    @Test
    fun `阈值 20dp 临界 达标可见 不足不可见`() {
        val numbered = specOf(72, showText = true)
        assertTrue(batteryIconTextVisible(numbered, 20f))
        assertFalse(batteryIconTextVisible(numbered, 19.9f))
    }

    @Test
    fun `纯图标槽即使高槽也不画数字`() {
        val plain = specOf(72, showText = false)
        assertFalse(batteryIconTextVisible(plain, 24f))
    }

    // ---- Six 装配编码 ----

    @Test
    fun `Six 装配 数值槽编码标记二加百分比`() {
        assertEquals(
            "${BATTERY_NUMBER_MARKER}72",
            InkChromeSix.renderTemplate("{电量图标数值}", values(72)),
        )
    }

    @Test
    fun `Six 装配 纯图标槽编码标记一加百分比`() {
        assertEquals(
            "${BATTERY_ICON_MARKER}72",
            InkChromeSix.renderTemplate("{电量图标}", values(72)),
        )
    }

    @Test
    fun `Six 装配 电量不可达 两槽均空串无标记残留`() {
        assertEquals("", InkChromeSix.renderTemplate("{电量图标}", values(-1)))
        assertEquals("", InkChromeSix.renderTemplate("{电量图标数值}", values(-1)))
    }
}
