package io.legado.app.core.chronicle.ganzhi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 干支纪年换算内核单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：公元 4 年甲子锚点、六十甲子序位往返、非法配法返 null、反查取
 * near-30 下界以上最近解、负年份同算法、建子 / 建丑正月退一年、区间逐年有界列举。每条用例
 * 标注「改坏哪条生产规则会让它红」。
 */
class GanzhiChronicleTest {

    private val converter = GanzhiConverter()

    @Test
    fun `六十甲子序位往返一致且六十条不重不漏`() {
        // 红点：序位取模错位 / 循环表少项多项，往返断言或唯一性断言会红。
        assertEquals(60, Ganzhi.cycle.size)
        val labels = mutableSetOf<String>()
        for (index in 0 until 60) {
            val gz = Ganzhi.of(index)!!
            assertEquals(index, gz.index)
            labels += gz.label
        }
        assertEquals(60, labels.size)
        // 序位反查：甲子 0、丙午 42、癸亥 59。
        assertEquals(0, Ganzhi.indexOf(Stem.JIA, Branch.ZI))
        assertEquals(42, Ganzhi.indexOf(Stem.BING, Branch.WU))
        assertEquals(59, Ganzhi.indexOf(Stem.GUI, Branch.HAI))
    }

    @Test
    fun `非法干支组合与越界序位返 null`() {
        // 红点：奇偶不配被静默放行、越界折位，null 断言会红。
        assertNull(Ganzhi.indexOf(Stem.JIA, Branch.CHOU))
        assertNull(Ganzhi.pair(Stem.JIA, Branch.CHOU))
        assertNull(Ganzhi.of(60))
        assertNull(Ganzhi.of(-1))
        assertNull(GanzhiParse.parse("甲丑"))
    }

    @Test
    fun `史书常见干支串三种形态均可解析`() {
        // 红点：包裹语汇剥离 / 相邻两字扫描任一错位，对应形态断言会红。
        assertEquals("甲子", GanzhiParse.parse("甲子年")?.label)
        assertEquals("甲子", GanzhiParse.parse("歲在甲子")?.label)
        assertEquals("甲子", GanzhiParse.parse("甲子之歲")?.label)
        assertEquals("甲子", GanzhiParse.parse("岁在甲子")?.label)
        assertEquals("甲子", GanzhiParse.parse("甲子之岁")?.label)
        assertEquals("丙午", GanzhiParse.parse("歲在丙午")?.label)
    }

    @Test
    fun `反查取距参考年最近的同干支解`() {
        // 红点：就近口径错成恒取上一轮 / 下一轮，或等距未取较晚一年，断言会红。
        // 甲子候选 1924 / 1984；1954 距两者各 30，等距取较晚 1984。
        assertEquals(1984, converter.toYear(Ganzhi.of(0)!!, 1954))
        // 1955 距 1984 为 29、距 1924 为 31，取 1984。
        assertEquals(1984, converter.toYear(Ganzhi.of(0)!!, 1955))
        // 1950 距 1924 为 26、距 1984 为 34，取 1924。
        assertEquals(1924, converter.toYear(Ganzhi.of(0)!!, 1950))
        // 参考年恰为甲子 1984，取当年。
        assertEquals(1984, converter.toYear(Ganzhi.of(0)!!, 1984))
    }

    @Test
    fun `负年份与正年份同一套取模算法`() {
        // 红点：负余数未归一到非负、锚点偏移错位，负年份断言会红；期望值回源 ganzhi_years.tsv。
        assertEquals("甲子", converter.toGanzhi(4).label)
        assertEquals("辛酉", converter.toGanzhi(1).label)
        assertEquals("己未", converter.toGanzhi(-1).label)
        assertEquals("己卯", converter.toGanzhi(-221).label)
        assertEquals("己未", converter.toGanzhi(-841).label)
        assertEquals("丙午", converter.toGanzhi(2026).label)
    }

    @Test
    fun `建子建丑正月跨年退一年建寅对齐无修正`() {
        // 红点：建正岁首先后错位、退一年误判成同年，delta 与修正后干支断言会红。
        val jiazi = Ganzhi.of(0)!!
        // 建子：正月子、二月丑属建寅上年末，退一年；三月起对齐。
        assertEquals(-1, JianzhengConverter.shift(jiazi, Jianzheng.JIAN_ZI, 1).yearDelta)
        assertEquals(-1, JianzhengConverter.shift(jiazi, Jianzheng.JIAN_ZI, 2).yearDelta)
        assertEquals(0, JianzhengConverter.shift(jiazi, Jianzheng.JIAN_ZI, 3).yearDelta)
        // 建丑：正月丑退一年；二月起对齐。
        assertEquals(-1, JianzhengConverter.shift(jiazi, Jianzheng.JIAN_CHOU, 1).yearDelta)
        assertEquals(0, JianzhengConverter.shift(jiazi, Jianzheng.JIAN_CHOU, 2).yearDelta)
        // 建寅：岁首对齐，腊月亦无修正。
        assertEquals(0, JianzhengConverter.shift(jiazi, Jianzheng.JIAN_YIN, 1).yearDelta)
        assertEquals(0, JianzhengConverter.shift(jiazi, Jianzheng.JIAN_YIN, 12).yearDelta)
        // 退一年取上一甲子：甲子 → 癸亥。
        assertEquals("癸亥", JianzhengConverter.correctedGanzhi(jiazi, Jianzheng.JIAN_ZI, 1).label)
    }

    @Test
    fun `早于参考年减三十的上一轮不硬凑顺延下一轮`() {
        // 红点：下界闸门失效、把 1864 硬凑回 1900 附近，断言会红。
        // 甲子候选 1864 / 1924；near=1900，下界 1870，1864 早于下界，顺延 1924。
        assertEquals(1924, converter.toYear(Ganzhi.of(0)!!, 1900))
    }

    @Test
    fun `闭区间逐年列举条数与起止干支正确`() {
        // 红点：端点纳入 / 排除错位、换算锚点错位，条数或首末干支断言会红。
        val entries = GanzhiRange().listIn(2024, 2026)
        assertEquals(3, entries.size)
        assertEquals(2024, entries.first().year)
        assertEquals("甲辰", entries.first().ganzhi.label)
        assertEquals(2025, entries[1].year)
        assertEquals("乙巳", entries[1].ganzhi.label)
        assertEquals(2026, entries.last().year)
        assertEquals("丙午", entries.last().ganzhi.label)
        // 区间倒置返空，不交换端点硬凑。
        assertTrue(GanzhiRange().listIn(2026, 2024).isEmpty())
        assertEquals(0, GanzhiRange().count(2026, 2024))
    }

    @Test
    fun `年号锚点注入查表查不到返 null`() {
        // 红点：锚点表被就近猜年、trim 归一缺失，断言会红。
        val anchor = EraAnchor.of(mapOf("开元元年" to 713, "贞观元年" to 627))
        assertEquals(713, anchor.anchorOf("开元元年"))
        assertEquals(627, anchor.anchorOf(" 贞观元年 "))
        assertNull(anchor.anchorOf("洪武元年"))
        assertEquals(713, EraAnchor.withDefaults().anchorOf("开元元年"))
    }

    @Test
    fun `正逆换算同年干支闭环`() {
        // 红点：正逆推锚点 / 取模不一致，闭环断言会红。
        for (year in listOf(-841, -221, 4, 1900, 1984, 2026)) {
            val gz = converter.toGanzhi(year)
            assertEquals(gz.label, converter.toGanzhi(converter.toYear(gz, year)).label)
        }
    }
}
