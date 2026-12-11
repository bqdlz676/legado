package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * `InkChromeValues.formatTime` 线程安全改造后的格式化口径单测（离线 JVM，不触 ReadBook /
 * ReadTipConfig / Android，也不依赖系统默认时区与区域）。
 *
 * 背景：旧实现把单个 [SimpleDateFormat] 挂在 object 静态字段上跨线程复用；SDF 内部带可变
 * calendar / 数字字段，非线程安全，并发 `format` 会串扰出错乱串或抛 `NumberFormatException`。
 * 改造后每次取用新建独立实例；本件钉住：
 *  - 固定时刻 + 固定 Locale + 固定时区下，两种格式串（`HH:mm` / `yyyy/MM/dd HH:mm`）的逐字输出；
 *  - 缺省格式形参回落默认格式串，结果与显式 `HH:mm` 一致；
 *  - 两次取用为不同实例，格式化结果相同（新建实例不改变输出口径）。
 *
 * 所有用例显式传 [Locale] 与 [TimeZone]，不读 JVM 默认区域 / 默认时区。
 */
class InkChromeValuesTimeFormatTest {

    private val zone: TimeZone = InkChromeValues.zoneOf("Asia/Shanghai")
    private val locale: Locale = Locale.US

    /** 2026-12-10 08:30:00（Asia/Shanghai），固定时刻，不读系统时钟。 */
    private val fixedMs: Long = 1796862600000L

    @Test
    fun `HH:mm 固定时刻上海时区 输出 08:30`() {
        assertEquals("08:30", InkChromeValues.formatTime(fixedMs, "HH:mm", locale, zone))
    }

    @Test
    fun `yyyy MM dd HH mm 固定时刻上海时区 输出 2026 12 10 08 30`() {
        assertEquals(
            "2026/12/10 08:30",
            InkChromeValues.formatTime(fixedMs, "yyyy/MM/dd HH:mm", locale, zone),
        )
    }

    @Test
    fun `缺省格式形参 回落默认 HH:mm 与显式格式结果一致`() {
        assertEquals(
            InkChromeValues.formatTime(fixedMs, "HH:mm", locale, zone),
            InkChromeValues.formatTime(fixedMs, locale = locale, zone = zone),
        )
    }

    @Test
    fun `两次取用为不同实例 格式化结果相同`() {
        val first: SimpleDateFormat = InkChromeValues.timeFormatter("HH:mm", locale, zone)
        val second: SimpleDateFormat = InkChromeValues.timeFormatter("HH:mm", locale, zone)
        assertFalse("两次取用应返回相互独立的实例", first === second)
        assertEquals(first.format(Date(fixedMs)), second.format(Date(fixedMs)))
    }
}
