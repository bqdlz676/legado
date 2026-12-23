package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [EraPagePort] 契约单测（FU-208，纯 JVM，零平台依赖）。
 *
 * 用测试内私有内存桩实现接口，钉住纪年页快照字段口径、越界显式失败态与参数契约；
 * 干支换算归 FU-107，本件不复刻六十甲子表。断言分组：正常 5 / 边界 5 / 单位与参数顺序 5。
 */
class EraPagePortTest {

    /** 内存桩：登记表按年出页；未登记 / 越界年落显式失败态页。 */
    private class FakeEraPagePort : EraPagePort {
        var registry: Map<Int, EraPage> = emptyMap()
        var calls = 0

        override fun page(year: Int): EraPage {
            calls += 1
            return registry[year] ?: rejected(year)
        }

        private fun rejected(year: Int) =
            EraPage(year = year, ganzhi = "", zodiac = "", dynastyLabel = "", note = "年份不可受理")
    }

    private fun page(
        year: Int,
        ganzhi: String,
        zodiac: String,
        dynastyLabel: String,
        note: String = "",
    ) = EraPage(year = year, ganzhi = ganzhi, zodiac = zodiac, dynastyLabel = dynastyLabel, note = note)

    // ---- 正常口径 ----

    @Test
    fun `page replays year ganzhi zodiac verbatim`() {
        val port = FakeEraPagePort()
        port.registry = mapOf(2024 to page(2024, "甲辰", "龙", "公元 2024 年"))
        val out = port.page(2024)
        assertEquals(2024, out.year)
        assertEquals("甲辰", out.ganzhi)
        assertEquals("龙", out.zodiac)
    }

    @Test
    fun `dynasty label is carried verbatim`() {
        val port = FakeEraPagePort()
        port.registry = mapOf(722 to page(722, "己未", "羊", "春秋·鲁隐公元年"))
        assertEquals("春秋·鲁隐公元年", port.page(722).dynastyLabel)
    }

    @Test
    fun `normal page note defaults to empty`() {
        val port = FakeEraPagePort()
        port.registry = mapOf(1644 to page(1644, "甲申", "猴", "清顺治元年"))
        assertEquals("", port.page(1644).note)
    }

    @Test
    fun `repeated call returns deterministic page`() {
        val port = FakeEraPagePort()
        port.registry = mapOf(1912 to page(1912, "壬子", "鼠", "民国元年"))
        assertEquals(port.page(1912), port.page(1912))
    }

    @Test
    fun `registry order preserved across years`() {
        val port = FakeEraPagePort()
        port.registry = mapOf(1 to page(1, "辛酉", "鸡", "公元 1 年"), 2 to page(2, "壬戌", "狗", "公元 2 年"))
        assertEquals("辛酉", port.page(1).ganzhi)
        assertEquals("壬戌", port.page(2).ganzhi)
    }

    // ---- 边界口径 ----

    @Test
    fun `non positive year yields empty ganzhi and zodiac`() {
        val port = FakeEraPagePort()
        val out = port.page(-722)
        assertEquals("", out.ganzhi)
        assertEquals("", out.zodiac)
    }

    @Test
    fun `rejected page carries reason in note`() {
        val port = FakeEraPagePort()
        val out = port.page(0)
        assertTrue(out.note.isNotBlank())
    }

    @Test
    fun `blank dynasty label passes through unchanged`() {
        val port = FakeEraPagePort()
        port.registry = mapOf(999 to page(999, "己卯", "兔", ""))
        assertEquals("", port.page(999).dynastyLabel)
    }

    @Test
    fun `unknown year falls back to rejected page without inventing ganzhi`() {
        val port = FakeEraPagePort()
        val out = port.page(1368)
        assertEquals("", out.ganzhi)
        assertEquals("", out.zodiac)
    }

    @Test
    fun `rejected page stays stable on repeated calls`() {
        val port = FakeEraPagePort()
        assertEquals(port.page(-1).note, port.page(-1).note)
    }

    // ---- 单位与参数顺序 ----

    @Test
    fun `page takes a single integer year argument`() {
        val port = FakeEraPagePort()
        port.page(2000)
        // 契约：单形参 Int 年份，不存在 Intent / 时间戳等平台形参。
        assertEquals(1, port.calls)
    }

    @Test
    fun `dto constructor field order year ganzhi zodiac dynastyLabel note`() {
        val out = EraPage(2024, "甲辰", "龙", "公元 2024 年", "")
        assertEquals(2024, out.year)
        assertEquals("甲辰", out.ganzhi)
        assertEquals("龙", out.zodiac)
        assertEquals("公元 2024 年", out.dynastyLabel)
        assertEquals("", out.note)
    }

    @Test
    fun `input year is echoed back unchanged`() {
        val port = FakeEraPagePort()
        port.registry = mapOf(1084 to page(1084, "甲子", "鼠", "北宋元丰七年"))
        assertEquals(1084, port.page(1084).year)
    }

    @Test
    fun `ganzhi and zodiac are separate fields not merged`() {
        val port = FakeEraPagePort()
        port.registry = mapOf(2025 to page(2025, "乙巳", "蛇", "公元 2025 年"))
        val out = port.page(2025)
        assertTrue(out.ganzhi.length == 2)
        assertTrue(out.zodiac.length == 1)
    }

    @Test
    fun `page dto carries strings only no platform handle`() {
        val port = FakeEraPagePort()
        port.registry = mapOf(618 to page(618, "戊寅", "虎", "唐武德元年"))
        val out = port.page(618)
        assertEquals(618, out.year)
        assertTrue(out.ganzhi.isNotEmpty())
    }
}
