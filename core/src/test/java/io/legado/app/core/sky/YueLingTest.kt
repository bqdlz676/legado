package io.legado.app.core.sky

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * [YueLing] 月令纯函数单测（纯 JVM，只用 org.junit；不跑编译、不接渲染层）。
 *
 * 断言回源生产件 KDoc 口径：24 节气时序单调递增；交节日当天归新节（含端点）；
 * 闰年 2/29 合法、平年 2/29 非法；跨年段归属上一年子月；非法月日返 null 不静默纠正；
 * 十二消息卦按段映射。每条用例标注「改坏哪条规则会让它红」。
 */
class YueLingTest {

    /** 公历年内节气时序表（小寒 → 冬至），与生产件表同源口径。 */
    private val expectedTerms = listOf(
        "小寒", "大寒", "立春", "雨水", "惊蛰", "春分",
        "清明", "谷雨", "立夏", "小满", "芒种", "夏至",
        "小暑", "大暑", "立秋", "处暑", "白露", "秋分",
        "寒露", "霜降", "立冬", "小雪", "大雪", "冬至",
    )

    /** 正例 1：24 节气条数齐备，名称时序正确，时间戳严格单调递增。 */
    @Test
    fun `二十四节气条数齐备且时间戳单调递增`() {
        val terms = YueLing.solarTerms(2024)
        assertEquals(24, terms.size)
        assertEquals(expectedTerms, terms.map { it.first })
        for (i in 1 until terms.size) {
            assertTrue(terms[i - 1].second < terms[i].second)
        }
    }

    /** 正例 2：交节日当天归新节（含端点）；交节前一日仍属上一段。 */
    @Test
    fun `交节日当天归入新节气段前一日仍属上段`() {
        val terms = YueLing.solarTerms(2024)
        val lichunMs = terms.first { it.first == "立春" }.second
        val lichunDate = Instant.ofEpochMilli(lichunMs).atZone(ZoneOffset.UTC).toLocalDate()

        val onTermDay = YueLing.of(lichunDate.year, lichunDate.monthValue, lichunDate.dayOfMonth)
        assertNotNull(onTermDay)
        assertEquals("立春", onTermDay!!.solarTerm)
        assertEquals("寅月", onTermDay.name)
        assertEquals(1, onTermDay.monthOrder)
        assertEquals("泰", onTermDay.hexagram)

        val beforeDay = lichunDate.minusDays(1)
        val before = YueLing.of(beforeDay.year, beforeDay.monthValue, beforeDay.dayOfMonth)
        assertNotNull(before)
        assertEquals("小寒", before!!.solarTerm)
        assertEquals("丑月", before.name)
        assertEquals("临", before.hexagram)
    }

    /** 边界 1：闰年 2/29 可解；平年 2/29 非法返 null。 */
    @Test
    fun `闰年二月二十九合法平年二十九非法`() {
        assertNotNull(YueLing.of(2024, 2, 29))
        assertNull(YueLing.of(2023, 2, 29))
    }

    /** 边界 2：跨年段——12 月下旬与 1 月上旬同属上一年子月（复卦）。 */
    @Test
    fun `跨年十二月下旬与一月上旬同属子月复卦`() {
        val lateDec = YueLing.of(2024, 12, 29)
        assertNotNull(lateDec)
        assertEquals("子月", lateDec!!.name)
        assertEquals("复", lateDec.hexagram)

        val earlyJan = YueLing.of(2025, 1, 1)
        assertNotNull(earlyJan)
        assertEquals("子月", earlyJan!!.name)
        assertEquals("复", earlyJan.hexagram)
    }

    /** 反例：非法月日全部返 null，禁静默纠正（月份越界 / 日为 0 / 小月 31 / 平年 2/29）。 */
    @Test
    fun `非法月日返回null不静默纠正`() {
        assertNull(YueLing.of(2024, 13, 1))
        assertNull(YueLing.of(2024, 0, 1))
        assertNull(YueLing.of(2024, 4, 31))
        assertNull(YueLing.of(2023, 2, 29))
        assertNull(YueLing.of(2024, 1, 0))
    }

    /** 正例 3：十二消息卦按节气段映射，月序 1..12 与卦名一一对应。 */
    @Test
    fun `十二消息卦按段映射月序齐备`() {
        // 每月取月中稳妥落段的日期：避开交节日附近的近似误差带。
        val cases = listOf(
            Triple(LocalDate.of(2024, 2, 15), "泰", 1),
            Triple(LocalDate.of(2024, 3, 15), "大壮", 2),
            Triple(LocalDate.of(2024, 4, 15), "夬", 3),
            Triple(LocalDate.of(2024, 5, 15), "乾", 4),
            Triple(LocalDate.of(2024, 6, 15), "姤", 5),
            Triple(LocalDate.of(2024, 7, 15), "遁", 6),
            Triple(LocalDate.of(2024, 8, 15), "否", 7),
            Triple(LocalDate.of(2024, 9, 15), "观", 8),
            Triple(LocalDate.of(2024, 10, 15), "剥", 9),
            Triple(LocalDate.of(2024, 11, 15), "坤", 10),
            Triple(LocalDate.of(2024, 12, 15), "复", 11),
            Triple(LocalDate.of(2024, 1, 15), "临", 12),
        )
        cases.forEach { (date, hexagram, order) ->
            val result = YueLing.of(date.year, date.monthValue, date.dayOfMonth)
            assertNotNull("${date} 应可解", result)
            assertEquals("${date} 卦名", hexagram, result!!.hexagram)
            assertEquals("${date} 月序", order, result.monthOrder)
        }
    }

    /** 口径：每条结果必须带出误差声明，不得省略近似口径。 */
    @Test
    fun `结果携带误差精度声明`() {
        val result = YueLing.of(2024, 6, 15)
        assertNotNull(result)
        assertEquals(true, result!!.accuracyNote.contains("≤1 天"))
    }
}
