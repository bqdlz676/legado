package io.legado.app.core.sky

import io.legado.app.core.sky.MonthLingContract2.Contract
import io.legado.app.core.sky.MonthLingContract2.MonthLing
import io.legado.app.core.sky.MonthLingContract2.Outcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [MonthLingContract2] 月令 / 节气段 / 消息卦 / 中气 + 全年节气表纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：节气月半开区间归属、孟仲季名目、中气同节气月、卦名复用
 * GanzhiCosmo 查表、年干支复用 FU-107、交节日误差带 ±1 天写进返回值；非法日期落 Rejected
 * 不静默纠正。每条用例标注「改坏哪条生产规则会让它红」。
 */
class MonthLingCompute2Test {

    /** 取解得结论；非 Resolved 直接失败，避免把拒绝结论当基线用。 */
    private fun resolved(year: Int, month: Int, day: Int): MonthLing {
        return when (val outcome = Contract.resolve(year, month, day)) {
            is Outcome.Resolved -> outcome.ling
            is Outcome.Rejected -> error("期望 Resolved，实得 Rejected：${outcome.reason}")
        }
    }

    /** 取拒绝结论；非 Rejected 直接失败。 */
    private fun rejected(year: Int, month: Int, day: Int): String {
        return when (val outcome = Contract.resolve(year, month, day)) {
            is Outcome.Rejected -> outcome.reason
            is Outcome.Resolved -> error("期望 Rejected，实得 Resolved：${outcome.ling}")
        }
    }

    // ---- 正例 3 ----

    /** 正例 1：春分当日落仲春，中气即春分，下一节气清明；年干支取 FU-107 丙午。 */
    @Test
    fun `春分当日归仲春`() {
        val ling = resolved(2026, 3, 21)
        assertEquals("仲春", ling.lingLabel)
        assertEquals("春", ling.season)
        assertEquals("春分", ling.termName)
        assertEquals("清明", ling.nextTermName)
        assertEquals("春分", ling.zhongQi)
        assertEquals("丙午", ling.ganzhiYear)
        assertEquals(Contract.TOLERANCE_DAYS, ling.errorToleranceDays, 1e-9)
    }

    /** 正例 2：夏至日落仲夏，中气夏至，卦姤（芒种—小暑前），下一节气小暑。 */
    @Test
    fun `夏至当日归仲夏姤卦`() {
        val ling = resolved(2026, 6, 21)
        assertEquals("仲夏", ling.lingLabel)
        assertEquals("夏", ling.season)
        assertEquals("夏至", ling.termName)
        assertEquals("小暑", ling.nextTermName)
        assertEquals("夏至", ling.zhongQi)
        assertEquals("姤", ling.guaName)
    }

    /** 正例 3：冬至日落仲冬，卦复，中气冬至，下一节气小寒。 */
    @Test
    fun `冬至当日归仲冬复卦`() {
        val ling = resolved(2026, 12, 22)
        assertEquals("仲冬", ling.lingLabel)
        assertEquals("冬", ling.season)
        assertEquals("冬至", ling.termName)
        assertEquals("小寒", ling.nextTermName)
        assertEquals("冬至", ling.zhongQi)
        assertEquals("复", ling.guaName)
    }

    // ---- 边界 2 ----

    /** 边界 1：闰年 2/29 真实存在，落雨水段孟春；非闰年 2/29 另在反例判拒绝。 */
    @Test
    fun `闰年二月廿九可受理`() {
        val ling = resolved(2024, 2, 29)
        assertEquals("孟春", ling.lingLabel)
        assertEquals("雨水", ling.termName)
        assertEquals("雨水", ling.zhongQi)
    }

    /** 边界 2：跨年 1/1 早于小寒锚点，归入上年冬至段（仲冬），下一节气小寒，卦复。 */
    @Test
    fun `元旦归入上年冬至段`() {
        val ling = resolved(2026, 1, 1)
        assertEquals("仲冬", ling.lingLabel)
        assertEquals("冬至", ling.termName)
        assertEquals("小寒", ling.nextTermName)
        assertEquals("复", ling.guaName)
    }

    // ---- 反例 1（含多组非法日期） ----

    /** 反例：2/30 不存在、非闰年 2/29 不存在、公元年 0 越界；一律 Rejected，不就近纠正。 */
    @Test
    fun `非法日期拒绝不静默纠正`() {
        assertTrue(rejected(2026, 2, 30).contains("2 月只有 28 天"))
        assertTrue(rejected(2023, 2, 29).contains("2 月只有 28 天"))
        assertTrue(rejected(0, 5, 1).contains("公元年 0 越界"))
        assertTrue(rejected(2026, 13, 1).contains("公历月越界"))
    }

    // ---- 全年节气表 ----

    /** 全年表：24 条、误差带逐条外露；前 6 与后 6 名序与时间序一致。 */
    @Test
    fun `全年二十四节气表首尾六条`() {
        val table = Contract.termTable(2026)
        assertEquals(24, table.size)
        assertEquals(listOf("小寒", "大寒", "立春", "雨水", "惊蛰", "春分"),
            table.take(6).map { it.name })
        assertEquals(listOf("寒露", "霜降", "立冬", "小雪", "大雪", "冬至"),
            table.takeLast(6).map { it.name })
        assertTrue(table.all { it.errorToleranceDays == Contract.TOLERANCE_DAYS })
        assertTrue(table.none { it.longitudeDeg.isNaN() })
    }
}
