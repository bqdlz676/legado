package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 电量百分比 → 电池图标规格纯函数单测（离线 JVM，不触 Compose / View / Context）。
 *
 * 覆盖：不可达哨兵 → null；0 / 1 / 10 / 11 / 25 / 26 / 50 / 51 / 99 / 100 的
 * fillRatio 与 level；>100 夹取；自定义区间；fillRatio 单调性；非法区间兜底；
 * 标记槽文本识别（含不可解析 / 普通文本回落）。
 */
class InkChromeBatteryIconTest {

    private fun specOf(percent: Int, minPct: Int = 0, maxPct: Int = 100): BatteryIconSpec =
        batteryIconSpec(percent, minPct, maxPct) ?: error("battery spec unavailable for $percent")

    private fun slotSpecOf(text: String): BatteryIconSpec =
        batteryIconSpecOfSlotText(text) ?: error("battery slot spec unavailable for [$text]")

    @Test
    fun `不可达哨兵 -1 返回 null 不画空壳`() {
        assertNull(batteryIconSpec(-1))
    }

    @Test
    fun `负百分比一律不可达 返回 null`() {
        assertNull(batteryIconSpec(-5))
        assertNull(batteryIconSpec(-100))
    }

    @Test
    fun `0 电量 填充比 0 档位空壳`() {
        val spec = specOf(0)
        assertEquals(0f, spec.fillRatio, 0f)
        assertEquals(0, spec.level)
        assertEquals(0, spec.percent)
    }

    @Test
    fun `1 电量 填充比 0·01 低电量档`() {
        val spec = specOf(1)
        assertEquals(0.01f, spec.fillRatio, 1e-6f)
        assertEquals(1, spec.level)
    }

    @Test
    fun `10 与 11 档位边界`() {
        assertEquals(1, specOf(10).level)
        assertEquals(2, specOf(11).level)
    }

    @Test
    fun `25 与 26 档位边界`() {
        assertEquals(2, specOf(25).level)
        assertEquals(3, specOf(26).level)
    }

    @Test
    fun `50 与 51 档位边界`() {
        assertEquals(3, specOf(50).level)
        assertEquals(4, specOf(51).level)
    }

    @Test
    fun `99 填充比 0·99 充足档`() {
        val spec = specOf(99)
        assertEquals(0.99f, spec.fillRatio, 1e-6f)
        assertEquals(4, spec.level)
    }

    @Test
    fun `100 满格 填充比 1`() {
        val spec = specOf(100)
        assertEquals(1f, spec.fillRatio, 0f)
        assertEquals(4, spec.level)
    }

    @Test
    fun `超出 100 夹取到 100 满格`() {
        val spec = specOf(150)
        assertEquals(100, spec.percent)
        assertEquals(1f, spec.fillRatio, 0f)
        assertEquals(4, spec.level)
    }

    @Test
    fun `自定义区间 20 到 80 填充比线性映射`() {
        assertEquals(0f, specOf(20, 20, 80).fillRatio, 0f)
        assertEquals(0.5f, specOf(50, 20, 80).fillRatio, 1e-6f)
        assertEquals(1f, specOf(80, 20, 80).fillRatio, 0f)
    }

    @Test
    fun `低于自定义下界 填充比 0`() {
        val spec = specOf(10, 20, 80)
        assertEquals(0f, spec.fillRatio, 0f)
        assertEquals(20, spec.percent)
    }

    @Test
    fun `高于自定义上界 填充比 1`() {
        val spec = specOf(90, 20, 80)
        assertEquals(1f, spec.fillRatio, 0f)
        assertEquals(80, spec.percent)
    }

    @Test
    fun `填充比在 0 到 100 之间单调不减`() {
        var prev = -1f
        for (pct in 0..100) {
            val ratio = specOf(pct).fillRatio
            assertTrue(ratio >= prev)
            prev = ratio
        }
    }

    @Test
    fun `非法区间 min 大于 max 回落默认 0 到 100`() {
        val spec = specOf(50, 80, 20)
        assertEquals(0.5f, spec.fillRatio, 1e-6f)
    }

    @Test
    fun `非法区间上下界相等 回落默认 0 到 100`() {
        val spec = specOf(50, 50, 50)
        assertEquals(0.5f, spec.fillRatio, 1e-6f)
    }

    @Test
    fun `充电闪电当前恒不画`() {
        assertFalse(specOf(1).showBolt)
        assertFalse(specOf(100).showBolt)
    }

    @Test
    fun `标记槽文本解析出图标规格`() {
        val spec = slotSpecOf("${BATTERY_ICON_MARKER}72")
        assertEquals(72, spec.percent)
        assertEquals(0.72f, spec.fillRatio, 1e-6f)
    }

    @Test
    fun `普通百分比文本不识别为图标槽`() {
        // 合并自 InkChromeBatteryTextTest.kt 旧同名通用 null 识别清单（S6 跨文件去重，本件为保留方）。
        assertNull(batteryIconSpecOfSlotText("72%"))
        assertNull(batteryIconSpecOfSlotText("08:30"))
        assertNull(batteryIconSpecOfSlotText(""))
    }

    @Test
    fun `标记后数字不可解析 回落 null 不抛异常`() {
        assertNull(batteryIconSpecOfSlotText("${BATTERY_ICON_MARKER}abc"))
        assertNull(batteryIconSpecOfSlotText("$BATTERY_ICON_MARKER"))
    }

    @Test
    fun `不可达电量经标记槽解析仍为 null`() {
        assertNull(batteryIconSpecOfSlotText("${BATTERY_ICON_MARKER}-1"))
    }
}
