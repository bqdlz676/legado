package io.legado.app.core.sky.anomaly

import io.legado.app.core.sky.anomaly.season.DateArithmetic
import io.legado.app.core.sky.anomaly.season.SeasonCalendar
import io.legado.app.core.sky.anomaly.season.SeasonOutcome
import io.legado.app.core.sky.anomaly.season.SeasonProfileRecorder
import io.legado.app.core.sky.anomaly.season.SeasonResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 节气 / 季节判定单测（批号 W617 · 纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：二十四节气黄经表固定、段左闭右开、跨圈段折回、四季以立春为界、
 * 非法毫秒 / 非法黄经落封闭回执兜底；每条用例标注「改坏哪条生产规则会红」。
 */
class SeasonTest {

    /** 2024-01-01 00:00:00 UTC 的纪元毫秒（已知锚点，供日期换算对账）。 */
    private val epoch20240101: Long = 1704067200000L

    @Test
    fun `节气表二十四条且关键节气经度固定`() {
        // 红点：节气漏条 / 经度串列，条数与定点断言会红。
        assertEquals(24, SeasonCalendar.TERMS.size)
        assertEquals("春分", SeasonCalendar.TERMS.first().name)
        assertEquals(0.0, SeasonCalendar.TERMS.first().longitudeDeg, 1.0e-9)
        val winterSolstice = SeasonCalendar.TERMS.first { it.name == "冬至" }
        assertEquals(270.0, winterSolstice.longitudeDeg, 1.0e-9)
    }

    @Test
    fun `定点黄经判定对应节气`() {
        // 红点：节气段错位，定点归属会落到邻节气。
        assertEquals("春分", SeasonCalendar.termAt(0.0)?.name)
        assertEquals("夏至", SeasonCalendar.termAt(90.0)?.name)
        assertEquals("冬至", SeasonCalendar.termAt(270.0)?.name)
    }

    @Test
    fun `节气段起度含等号归本节气`() {
        // 红点：左闭右开写成左开，15.0 等号会落到清明前一节气。
        assertEquals("清明", SeasonCalendar.termAt(15.0)?.name)
        assertEquals("立夏", SeasonCalendar.termAt(45.0)?.name)
    }

    @Test
    fun `跨圈段惊蛰覆盖年末黄经`() {
        // 红点：跨圈段未折回，[345,360) 会落空或误归春分。
        assertEquals("惊蛰", SeasonCalendar.termAt(345.0)?.name)
        assertEquals("惊蛰", SeasonCalendar.termAt(359.0)?.name)
    }

    @Test
    fun `四季按立春节气分界`() {
        // 红点：季节边界串列，定点季节断言会红。
        assertEquals("春", SeasonCalendar.seasonAt(0.0)?.label)
        assertEquals("夏", SeasonCalendar.seasonAt(90.0)?.label)
        assertEquals("秋", SeasonCalendar.seasonAt(180.0)?.label)
        assertEquals("冬", SeasonCalendar.seasonAt(270.0)?.label)
    }

    @Test
    fun `季节边界含等号`() {
        // 红点：边界等号归属写反，45 / 135 / 225 / 315 定点断言会红。
        assertEquals("夏", SeasonCalendar.seasonAt(45.0)?.label)
        assertEquals("秋", SeasonCalendar.seasonAt(135.0)?.label)
        assertEquals("冬", SeasonCalendar.seasonAt(225.0)?.label)
        assertEquals("春", SeasonCalendar.seasonAt(315.0)?.label)
    }

    @Test
    fun `纪元毫秒换算年月日`() {
        // 红点：civil-from-days 算术错位，锚点日期年月日断言会红。
        val date = DateArithmetic.fromEpochMs(epoch20240101, 0)
        assertTrue(date.valid)
        assertEquals(2024, date.year)
        assertEquals(1, date.month)
        assertEquals(1, date.day)
    }

    @Test
    fun `偏移秒平移不跨日`() {
        // 红点：偏移未先平移，+8 小时会被切到前一日。
        val date = DateArithmetic.fromEpochMs(epoch20240101, 28800)
        assertTrue(date.valid)
        assertEquals(2024, date.year)
        assertEquals(1, date.day)
    }

    @Test
    fun `越界毫秒与非法偏移落无效日期`() {
        // 红点：闸门缺失，越界值会穿透历法算术产生异常。
        val badEpoch = DateArithmetic.fromEpochMs(DateArithmetic.MIN_EPOCH_MS - 1L, 0)
        assertTrue(!badEpoch.valid)
        val badOffset = DateArithmetic.fromEpochMs(epoch20240101, DateArithmetic.MAX_OFFSET_SECONDS + 1)
        assertTrue(!badOffset.valid)
    }

    @Test
    fun `闰年与年内日序判定`() {
        // 红点：闰年规则 / 月累日序错位，日序断言会红。
        assertTrue(DateArithmetic.isLeapYear(2024))
        assertTrue(!DateArithmetic.isLeapYear(2023))
        val firstDay = DateArithmetic.fromEpochMs(epoch20240101, 0)
        assertEquals(1, DateArithmetic.dayOfYear(firstDay))
    }

    @Test
    fun `直给黄经解析节气季节并附日期`() {
        // 红点：解析回执漏字段或标记错位，节气 / 季节 / 年份断言会红。
        val outcome = SeasonResolver.resolve(epoch20240101, 0, 90.0)
        assertTrue(outcome is SeasonOutcome.Resolved)
        val resolved = outcome as SeasonOutcome.Resolved
        assertEquals("夏至", resolved.term)
        assertEquals("夏", resolved.seasonLabel)
        assertEquals(2024, resolved.year)
        assertEquals("2024-01-01", resolved.dateText)
    }

    @Test
    fun `黄经缺省由日期推定并标记派生`() {
        // 红点：日期推定支路缺失或标记未置 DATE_DERIVED，回执断言会红。
        val outcome = SeasonResolver.resolve(epoch20240101, 0, null)
        assertTrue(outcome is SeasonOutcome.Resolved)
        val resolved = outcome as SeasonOutcome.Resolved
        assertTrue(resolved.term.isNotEmpty())
        assertTrue(resolved.seasonLabel.isNotEmpty())
        assertEquals(io.legado.app.core.sky.anomaly.season.SeasonMark.DATE_DERIVED, resolved.mark)
    }

    @Test
    fun `非法纪元且无黄经落纪元非法回执`() {
        // 红点：兜底分支缺失，全缺数据会崩溃或落空态。
        val outcome = SeasonResolver.resolve(DateArithmetic.MIN_EPOCH_MS - 1L, 0, null)
        assertTrue(outcome is SeasonOutcome.InvalidEpoch)
    }

    @Test
    fun `非法黄经落黄经非法回执`() {
        // 红点：黄经闸门缺失，NaN 会穿透季节判定。
        val outcome = SeasonResolver.resolve(epoch20240101, 0, Double.NaN)
        assertTrue(outcome is SeasonOutcome.InvalidLongitude)
    }

    @Test
    fun `画像记录季节桶与总分流闭环`() {
        // 红点：累加器漏分支，快照总数 / 分流计数断言会红。
        val recorder = SeasonProfileRecorder()
        recorder.record(SeasonResolver.resolve(epoch20240101, 0, 90.0))
        recorder.record(SeasonResolver.resolve(DateArithmetic.MIN_EPOCH_MS - 1L, 0, null))
        recorder.record(SeasonResolver.resolve(epoch20240101, 0, Double.NaN))
        val snapshot = recorder.snapshot()
        assertEquals(3L, snapshot.total)
        assertEquals(1L, snapshot.resolved)
        assertEquals(1L, snapshot.invalidEpoch)
        assertEquals(1L, snapshot.invalidLongitude)
    }
}
