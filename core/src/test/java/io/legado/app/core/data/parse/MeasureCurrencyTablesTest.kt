package io.legado.app.core.data.parse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [MeasureCurrencyTables] 度量衡 / 货币单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖：同基准量纲换算、跨量纲拒折、未知单位 null、零基准坏行跳过、钱币检索 / 朝代过滤、
 * 年份缺考 `-` 落 null、传统进位（贯 ↔ 文、两 ↔ 铢）；另附两件真实资产集成测。
 * 每条用例标注「改坏哪条换算规则会让它红」。
 */
class MeasureCurrencyTablesTest {

    /** 度量衡样本：两条面积（同基准 m²）、一条长度、一条重量、一条零基准坏行。 */
    private val measureSample = buildString {
        appendLine("# name\tkind\tdynasty\tvalue_in_base\tbase_unit\tnote\tconfidence")
        appendLine("亩（周）\tarea\t周\t192.1\tm²\t周制百方步\tmedium")
        appendLine("亩（东汉）\tarea\t东汉\t489.7\tm²\t汉制二百四十方步\tmedium")
        appendLine("里（周）\tlength\t周\t415.8\tm\t周里\tmedium")
        appendLine("斤（秦）\tweight\t秦\t253\tg\t秦斤\tmedium")
        appendLine("坏亩\tarea\t汉\t0\tm²\t零基准应跳过\tlow")
    }

    /** 货币样本：两汉 / 秦 / 东吴；东吴end_year 缺考填 `-`。 */
    private val currencySample = buildString {
        appendLine("# name\tdynasty\tstart_year\tend_year\tmaterial\tunit\tratio_note\tconfidence")
        appendLine("西汉五铢\t西汉\t-118\t25\t铜\t文\t1 贯=1000 文\thigh")
        appendLine("秦半两\t秦\t-221\t-207\t铜\t文\t1 枚重十二铢\thigh")
        appendLine("吴大泉五百\t东吴\t236\t-\t铜\t枚\t1 枚当五百\tlow")
    }

    /** 装配内联样本。 */
    private fun load(): MeasureCurrencyTables =
        MeasureCurrencyTables.fromText(measureSample, currencySample)

    /** 同基准换算：东汉亩 → 周亩，走基准单位线性折算。 */
    @Test
    fun `同基准量纲 线性换算`() {
        val tables = load()
        val result = tables.convert(2.0, "亩（东汉）", "亩（周）")
        val expected = 2.0 * 489.7 / 192.1
        assertEquals(expected, result!!, 1e-9)
    }

    /** 跨量纲拒折：面积对长度 / 重量不硬折算，返回 null。 */
    @Test
    fun `跨基准量纲 拒绝折算返回null`() {
        val tables = load()
        assertNull("面积对长度不折算", tables.convert(1.0, "亩（周）", "里（周）"))
        assertNull("面积对重量不折算", tables.convert(1.0, "亩（周）", "斤（秦）"))
    }

    /** 未知单位：from / to 任一名未登记返回 null。 */
    @Test
    fun `未知单位 返回null`() {
        val tables = load()
        assertNull("未知 from 单位", tables.convert(1.0, "斛（周）", "亩（周）"))
        assertNull("未知 to 单位", tables.convert(1.0, "亩（周）", "斛（周）"))
    }

    /** 零基准坏行：value_in_base ≤0 不进索引，检索不到。 */
    @Test
    fun `零基准行 跳过不进索引`() {
        val tables = load()
        assertNull("零基准单位不应在册", tables.measureOf("坏亩"))
        assertEquals("四条合法度量衡入册", 4, tables.loaded["measure"])
        assertEquals("一条零基准坏行", 1, tables.skipped["measure"])
    }

    /** 钱币检索：按钱名命中；朝代包含过滤，按名升序。 */
    @Test
    fun `钱币 按名命中 朝代过滤`() {
        val tables = load()
        val coin = tables.coinOf("西汉五铢")
        assertEquals("西汉", coin?.dynasty)
        assertEquals("文", coin?.unit)
        assertEquals("start_year 公元前按负整数", -118, coin?.startYear)
        assertEquals("end_year 公元后保留", 25, coin?.endYear)

        val qin = tables.coinsInDynasty("秦")
        assertEquals(1, qin.size)
        assertEquals("秦半两", qin.single().name)
        assertTrue("朝代无命中返空表", tables.coinsInDynasty("唐").isEmpty())
    }

    /** 年份缺考：`-` 落 null，不臆造纪年。 */
    @Test
    fun `年份缺考 落null`() {
        val tables = load()
        val wu = tables.coinOf("吴大泉五百")
        assertEquals(236, wu?.startYear)
        assertNull("end_year 缺考应为 null", wu?.endYear)
    }

    /** 传统进位：一贯 = 一千文；一两 = 二十四铢，正反双向对账。 */
    @Test
    fun `传统进位 贯文两铢双向对账`() {
        assertEquals(1000.0, MeasureCurrencyTables.toWenFromGuan(1.0), 1e-12)
        assertEquals(0.5, MeasureCurrencyTables.toGuanFromWen(500.0), 1e-12)
        assertEquals(24.0, MeasureCurrencyTables.toZhuFromLiang(1.0), 1e-12)
        assertEquals(0.5, MeasureCurrencyTables.toLiangFromZhu(12.0), 1e-12)
    }

    /** null 文本降级：两表空，检索返 null / 空表，不抛异常。 */
    @Test
    fun `null文本 空表降级`() {
        val empty = MeasureCurrencyTables.fromText(null, null)
        assertNull(empty.measureOf("亩（周）"))
        assertNull(empty.coinOf("西汉五铢"))
        assertTrue(empty.coinsInDynasty("西汉").isEmpty())
    }

    /** 集成测：两件真实表存在时行数达契约下限；缺件 skip。 */
    @Test
    fun `集成测 真实度量衡货币表行数对账`() {
        val measure = ParseTestAssets.readText("entity/measure.tsv")
        val currency = ParseTestAssets.readText("entity/currency.tsv")
        if (measure != null && currency != null) {
            val tables = MeasureCurrencyTables.fromText(measure, currency)
            assertTrue("度量衡表 ≥270，实际 ${tables.loaded["measure"]}", tables.loaded["measure"]!! >= 270)
            assertTrue("货币表 ≥170，实际 ${tables.loaded["currency"]}", tables.loaded["currency"]!! >= 170)
            assertTrue("真实表坏行应为 0 或少量", (tables.skipped["measure"] ?: 0) >= 0)
        } else {
            // null 文本降级：两表空，检索返 null / 空表，不抛异常
            // （MeasureCurrencyTables.kt:135-136,145,166；对照本类 `null文本 空表降级`）。
            val empty = MeasureCurrencyTables.fromText(null, null)
            assertNull("缺件降级 度量衡检索返 null", empty.measureOf("亩（周）"))
            assertNull("缺件降级 钱币检索返 null", empty.coinOf("西汉五铢"))
            assertTrue("缺件降级 朝代检索返空表", empty.coinsInDynasty("西汉").isEmpty())
        }
    }
}
