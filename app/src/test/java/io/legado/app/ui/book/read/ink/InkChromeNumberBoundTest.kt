package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import java.util.TimeZone

/**
 * 阶段三 W73 数值边界与溢出审计纯 JVM 单测（离线，不触 Compose / View / Context / 时钟 / 宿主静态字段）。
 *
 * 覆盖审计六面，每条边界钉具体返回值：
 *  - 电量文本 [InkChromeValues.batteryPercentText]：-1 / 0 / 100 / 101 / Int.MAX_VALUE / Int.MIN_VALUE；
 *  - 电量规格 [batteryIconSpec]：不可达 null、夹取 0..100、档位 0..4 边界、fillRatio 0..1、非法区间兜底；
 *  - 内嵌数值可见性 [batteryIconTextVisible]：阈值临界、NaN / ±Inf 兜底 false；
 *  - 槽文本解析 [batteryIconSpecOfSlotText]：空串 / 不可解析 / 不可达回落 null；
 *  - 时间 [InkChromeValues.formatTime]：固定时刻钉值；负 / 极大 / 极小时间戳不抛异常；
 *  - 宽度表 [InkChromeLayout.slotWidthDpAt]：空表 / 越界 / 负 / 零 / NaN；
 *  - 槽宽 em [InkChromeLayout.slotWidthEm]：0 / 负 / NaN；
 *  - 行高与内边距 [InkChromeMetrics]：两行总高、行 y 兜底、负边距夹 0；
 *  - 预算保底高 [InkChromeBudget.bodyFloorDpFor]：常规 / 大字号 / NaN / 负 / ±Inf 兜底。
 *
 * 时间一律显式 `Long` 入参，时区 / 区域显式传入，不读 JVM 默认值、不挂系统时钟。
 * 非空取值统一走私有 [nn] 兜底（不可达时失败），不使用 non-null 断言写法。
 */
class InkChromeNumberBoundTest {

    private val zone: TimeZone = InkChromeValues.zoneOf("Asia/Shanghai")
    private val locale: Locale = Locale.US

    /** 非空兜底：期望非空的规格 / 槽宽在此收口；为 null 说明前置口径被破坏，直接失败。 */
    private fun <T> nn(v: T?): T = v ?: error("unexpected null")

    private fun specOf(percent: Int, minPct: Int = 0, maxPct: Int = 100, showText: Boolean = false): BatteryIconSpec =
        nn(batteryIconSpec(percent, minPct, maxPct, showText))

    // ================= A. 电量文本（Values.batteryPercentText） =================

    @Test
    fun `MIN_VALUE 电量不可达 返空串`() {
        assertEquals("", InkChromeValues.batteryPercentText(Int.MIN_VALUE, BatteryTextFormat.PLAIN_PERCENT))
    }

    @Test
    fun `-1 电量不可达 三种格式均空串`() {
        assertEquals("", InkChromeValues.batteryPercentText(-1, BatteryTextFormat.PLAIN_PERCENT))
        assertEquals("", InkChromeValues.batteryPercentText(-1, BatteryTextFormat.BARE_NUMBER))
        assertEquals("", InkChromeValues.batteryPercentText(-1, BatteryTextFormat.PREFIXED))
    }

    @Test
    fun `0 电量 PLAIN_PERCENT 输出 0pct`() {
        assertEquals("0%", InkChromeValues.batteryPercentText(0, BatteryTextFormat.PLAIN_PERCENT))
    }

    @Test
    fun `100 电量 PLAIN_PERCENT 输出 100pct`() {
        assertEquals("100%", InkChromeValues.batteryPercentText(100, BatteryTextFormat.PLAIN_PERCENT))
    }

    @Test
    fun `101 越界夹取到 100 PLAIN_PERCENT`() {
        assertEquals("100%", InkChromeValues.batteryPercentText(101, BatteryTextFormat.PLAIN_PERCENT))
    }

    @Test
    fun `MAX_VALUE 越界夹取到 100 不溢出`() {
        val text = InkChromeValues.batteryPercentText(Int.MAX_VALUE, BatteryTextFormat.PLAIN_PERCENT)
        assertEquals("100%", text)
    }

    @Test
    fun `72 BARE_NUMBER 裸数字 72`() {
        assertEquals("72", InkChromeValues.batteryPercentText(72, BatteryTextFormat.BARE_NUMBER))
    }

    @Test
    fun `72 PREFIXED 前缀短语 电量 72pct`() {
        assertEquals("电量 72%", InkChromeValues.batteryPercentText(72, BatteryTextFormat.PREFIXED))
    }

    // ================= B. 电量图标规格（batteryIconSpec） =================

    @Test
    fun `规格 MIN_VALUE 不可达 返回 null`() {
        assertNull(batteryIconSpec(Int.MIN_VALUE))
    }

    @Test
    fun `规格 MAX_VALUE 夹取到 100 满格`() {
        val spec = specOf(Int.MAX_VALUE)
        assertEquals(100, spec.percent)
        assertEquals(1f, spec.fillRatio, 0f)
        assertEquals(4, spec.level)
    }

    @Test
    fun `规格 0 电量 填充比 0 空壳档 0`() {
        val spec = specOf(0)
        assertEquals(0, spec.percent)
        assertEquals(0f, spec.fillRatio, 0f)
        assertEquals(0, spec.level)
    }

    @Test
    fun `规格 100 满格 填充比 1 档 4`() {
        val spec = specOf(100)
        assertEquals(100, spec.percent)
        assertEquals(1f, spec.fillRatio, 0f)
        assertEquals(4, spec.level)
    }

    @Test
    fun `规格 101 夹取到 100 档 4`() {
        val spec = specOf(101)
        assertEquals(100, spec.percent)
        assertEquals(4, spec.level)
    }

    @Test
    fun `档位边界 1 与 10 均低电量档 1`() {
        assertEquals(1, specOf(1).level)
        assertEquals(1, specOf(10).level)
    }

    @Test
    fun `档位边界 11 与 25 均偏低档 2`() {
        assertEquals(2, specOf(11).level)
        assertEquals(2, specOf(25).level)
    }

    @Test
    fun `档位边界 26 与 50 均偏高档 3`() {
        assertEquals(3, specOf(26).level)
        assertEquals(3, specOf(50).level)
    }

    @Test
    fun `档位边界 51 起充足档 4`() {
        assertEquals(4, specOf(51).level)
        assertEquals(4, specOf(100).level)
    }

    @Test
    fun `50 电量填充比 0 5`() {
        assertEquals(0.5f, specOf(50).fillRatio, 1e-6f)
    }

    @Test
    fun `非法区间上下界相等 回落默认 0 到 100`() {
        val spec = specOf(50, minPct = 50, maxPct = 50)
        assertEquals(0.5f, spec.fillRatio, 1e-6f)
    }

    @Test
    fun `非法区间 min 大于 max 回落默认 0 到 100`() {
        val spec = specOf(50, minPct = 80, maxPct = 20)
        assertEquals(0.5f, spec.fillRatio, 1e-6f)
    }

    // ================= C. 内嵌数值可见性（batteryIconTextVisible） =================

    @Test
    fun `纯图标槽 showText false 高槽也不画数字`() {
        val plain = specOf(72, showText = false)
        assertFalse(batteryIconTextVisible(plain, 24f))
    }

    @Test
    fun `数值槽 槽高 20dp 临界达标可见`() {
        val numbered = specOf(72, showText = true)
        assertTrue(batteryIconTextVisible(numbered, 20f))
    }

    @Test
    fun `数值槽 槽高 19 9dp 不足不可见`() {
        val numbered = specOf(72, showText = true)
        assertFalse(batteryIconTextVisible(numbered, 19.9f))
    }

    @Test
    fun `数值槽 槽高 NaN 兜底不可见`() {
        val numbered = specOf(72, showText = true)
        assertFalse(batteryIconTextVisible(numbered, Float.NaN))
    }

    @Test
    fun `数值槽 槽高正无穷 兜底不可见`() {
        val numbered = specOf(72, showText = true)
        assertFalse(batteryIconTextVisible(numbered, Float.POSITIVE_INFINITY))
    }

    @Test
    fun `数值槽 槽高负无穷 兜底不可见`() {
        val numbered = specOf(72, showText = true)
        assertFalse(batteryIconTextVisible(numbered, Float.NEGATIVE_INFINITY))
    }

    // ================= D. 槽文本解析 =================

    @Test
    fun `空串槽文本 解析回落 null`() {
        assertNull(batteryIconSpecOfSlotText(""))
    }

    @Test
    fun `标记后数字不可解析 回落 null 不抛异常`() {
        assertNull(batteryIconSpecOfSlotText("${BATTERY_ICON_MARKER}abc"))
        assertNull(batteryIconSpecOfSlotText("${BATTERY_NUMBER_MARKER}abc"))
    }

    @Test
    fun `不可达电量经标记槽解析仍为 null`() {
        assertNull(batteryIconSpecOfSlotText("${BATTERY_ICON_MARKER}-1"))
        assertNull(batteryIconSpecOfSlotText("${BATTERY_NUMBER_MARKER}-1"))
    }

    @Test
    fun `标记二槽解析 showText true 百分比 72`() {
        val spec = nn(batteryIconTextSpecOf("${BATTERY_NUMBER_MARKER}72"))
        assertEquals(72, spec.percent)
        assertTrue(spec.showText)
    }

    // ================= E. 时间（formatTime，显式 Long / 时区 / 区域） =================

    @Test
    fun `固定时刻上海时区 HH mm 输出 08 30`() {
        assertEquals("08:30", InkChromeValues.formatTime(1796862600000L, "HH:mm", locale, zone))
    }

    @Test
    fun `负时间戳 1970 前 格式化不抛异常`() {
        val out = InkChromeValues.formatTime(-31536000000L, "yyyy/MM/dd HH:mm", locale, zone)
        assertTrue(out.isNotEmpty())
    }

    @Test
    fun `极大时间戳 MAX_VALUE 格式化不抛异常`() {
        val out = InkChromeValues.formatTime(Long.MAX_VALUE, "HH:mm", locale, zone)
        assertTrue(out.isNotEmpty())
    }

    @Test
    fun `极小时间戳 MIN_VALUE 格式化不抛异常`() {
        val out = InkChromeValues.formatTime(Long.MIN_VALUE, "HH:mm", locale, zone)
        assertTrue(out.isNotEmpty())
    }

    // ================= F. 宽度表（InkChromeLayout.slotWidthDpAt） =================

    @Test
    fun `宽度表为空 恒返回 null 不启用预截断`() {
        assertNull(InkChromeLayout.slotWidthDpAt(emptyList(), InkChromeLayout.ORDINAL_HEADER_LEFT))
    }

    @Test
    fun `序号越界 表长 3 取第 6 槽 返回 null`() {
        assertNull(InkChromeLayout.slotWidthDpAt(listOf(10f, 20f, 30f), InkChromeLayout.ORDINAL_FOOTER_RIGHT))
    }

    @Test
    fun `表长 6 首槽宽 24dp 原样返回 24`() {
        val widths = listOf(24f, 24f, 24f, 24f, 24f, 24f)
        assertEquals(24f, nn(InkChromeLayout.slotWidthDpAt(widths, InkChromeLayout.ORDINAL_HEADER_LEFT)), 0f)
    }

    @Test
    fun `负槽宽 返回 null`() {
        assertNull(InkChromeLayout.slotWidthDpAt(listOf(-5f), InkChromeLayout.ORDINAL_HEADER_LEFT))
    }

    @Test
    fun `零槽宽 返回 null`() {
        assertNull(InkChromeLayout.slotWidthDpAt(listOf(0f), InkChromeLayout.ORDINAL_HEADER_LEFT))
    }

    @Test
    fun `NaN 槽宽 返回 null`() {
        assertNull(InkChromeLayout.slotWidthDpAt(listOf(Float.NaN), InkChromeLayout.ORDINAL_HEADER_LEFT))
    }

    // ================= G. 槽宽 em（slotWidthEm） =================

    @Test
    fun `24dp 12sp 倍率 1 槽宽 em 为 2 0`() {
        assertEquals(2.0f, InkChromeLayout.slotWidthEm(24f, 12f, 1f), 1e-6f)
    }

    @Test
    fun `字号 0 槽宽 em 回落 0`() {
        assertEquals(0f, InkChromeLayout.slotWidthEm(24f, 0f, 1f), 0f)
    }

    @Test
    fun `负字号 槽宽 em 回落 0`() {
        assertEquals(0f, InkChromeLayout.slotWidthEm(24f, -3f, 1f), 0f)
    }

    @Test
    fun `负槽宽 em 回落 0`() {
        assertEquals(0f, InkChromeLayout.slotWidthEm(-24f, 12f, 1f), 0f)
    }

    // ================= H. 行高与内边距（InkChromeMetrics） =================

    @Test
    fun `两行总高 12sp 四边距 6 线厚 1 为 60 8dp`() {
        assertEquals(
            60.8f,
            InkChromeMetrics.chromeRowsHeightDp(12f, 6f, 6f, 6f, 6f, 1f),
            0.001f,
        )
    }

    @Test
    fun `页眉线 y 6dp 12sp 6dp 为 26 4dp`() {
        assertEquals(26.4f, InkChromeMetrics.headerLineYDp(6, 12f, 6), 0.001f)
    }

    @Test
    fun `页眉线 y 零字号零边距 兜底到 1dp`() {
        assertEquals(1f, InkChromeMetrics.headerLineYDp(0, 0f, 0), 0f)
    }

    @Test
    fun `页脚线 y 12sp 下边距 6 为 29 4dp`() {
        assertEquals(29.4f, InkChromeMetrics.footerLineYDp(12f, 6), 0.001f)
    }

    @Test
    fun `页眉负边距逐向夹到 0`() {
        val padding = InkChromeMetrics.headerPadding(-5, -5, -5, -5, 0f)
        assertEquals(0f, padding.leftDp, 0f)
        assertEquals(0f, padding.topDp, 0f)
        assertEquals(0f, padding.rightDp, 0f)
        assertEquals(0f, padding.bottomDp, 0f)
    }

    // ================= I. 预算保底高（InkChromeBudget.bodyFloorDpFor） =================

    @Test
    fun `12sp 保底高回落固定下限 120dp`() {
        assertEquals(120f, InkChromeBudget.bodyFloorDpFor(12f), 1e-6f)
    }

    @Test
    fun `30sp 保底高随字号放大为 154 5dp`() {
        assertEquals(154.5f, InkChromeBudget.bodyFloorDpFor(30f), 1e-6f)
    }

    @Test
    fun `NaN 字号保底高回落 120dp`() {
        assertEquals(120f, InkChromeBudget.bodyFloorDpFor(Float.NaN), 1e-6f)
    }

    @Test
    fun `负字号保底高回落 120dp`() {
        assertEquals(120f, InkChromeBudget.bodyFloorDpFor(-3f), 1e-6f)
    }

    @Test
    fun `正无穷字号保底高回落 120dp`() {
        assertEquals(120f, InkChromeBudget.bodyFloorDpFor(Float.POSITIVE_INFINITY), 1e-6f)
    }
}
