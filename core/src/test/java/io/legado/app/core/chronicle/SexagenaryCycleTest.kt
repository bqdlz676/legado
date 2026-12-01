package io.legado.app.core.chronicle

import io.legado.app.core.chronicle.SexagenaryCycleContract.Contract
import io.legado.app.core.chronicle.SexagenaryCycleContract.CycleResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SexagenaryCycleContract] 干支纪年与生肖换算单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：公元 4 年甲子起算、天干十地支十二自实现取模、六十甲子一轮、
 * 区间内全匹配升序列出、边界落 sealed 分支不静默降级；每条用例标注「改坏哪条生产规则会让它红」。
 */
class SexagenaryCycleTest {

    @Test
    fun `公元4年起算为甲子年属鼠`() {
        // 红点：锚点取错（如误用 1984 直推）或取模偏移错位，干支 / 生肖断言会红。
        val outcome = Contract.resolveYear(4)
        val resolved = outcome as CycleResult.Resolved
        assertEquals("甲子", resolved.ganzhi)
        assertEquals("鼠", resolved.zodiac)
    }

    @Test
    fun `公转常用年份干支与生肖`() {
        // 红点：天干 / 地支取模任一错位，对应年份干支串断言会红。
        val y2026 = Contract.resolveYear(2026) as CycleResult.Resolved
        assertEquals("丙午", y2026.ganzhi)
        assertEquals("马", y2026.zodiac)

        val y2024 = Contract.resolveYear(2024) as CycleResult.Resolved
        assertEquals("甲辰", y2024.ganzhi)
        assertEquals("龙", y2024.zodiac)

        val y2025 = Contract.resolveYear(2025) as CycleResult.Resolved
        assertEquals("乙巳", y2025.ganzhi)
        assertEquals("蛇", y2025.zodiac)
    }

    @Test
    fun `干支串正解带出相配生肖`() {
        // 红点：地支与生肖同位对应表错位，生肖断言会红。
        val jiazi = Contract.resolveGanzhi("甲子") as CycleResult.Resolved
        assertEquals("甲子", jiazi.ganzhi)
        assertEquals("鼠", jiazi.zodiac)

        val bingwu = Contract.resolveGanzhi("丙午") as CycleResult.Resolved
        assertEquals("丙午", bingwu.ganzhi)
        assertEquals("马", bingwu.zodiac)
    }

    @Test
    fun `干支与生肖一致校验相配与不相配`() {
        // 红点：一致性被静默放行、或地支生肖对应错位，不相配用例应收红而实际落空即断言红。
        val matched = Contract.checkConsistency("甲子", "鼠") as CycleResult.Resolved
        assertEquals("甲子", matched.ganzhi)
        assertEquals("鼠", matched.zodiac)

        val mismatched = Contract.checkConsistency("甲子", "牛")
        assertTrue(mismatched is CycleResult.InsufficientData)
    }

    @Test
    fun `同一干支六十年一轮`() {
        // 红点：周期不是 60（如按 12 或 10 循环），跨甲子年份断言会红。
        listOf(1924, 1984, 2044).forEach { year ->
            val resolved = Contract.resolveYear(year) as CycleResult.Resolved
            assertEquals("甲子", resolved.ganzhi)
            assertEquals("鼠", resolved.zodiac)
        }
    }

    @Test
    fun `区间反查命中多候选并列歧义`() {
        // 红点：多候选被静默择一、或漏列某一轮甲子，Ambiguous 年份清单断言会红。
        val outcome = Contract.findYears("甲子", 1900, 2000)
        val ambiguous = outcome as CycleResult.Ambiguous
        assertEquals(listOf(1924, 1984), ambiguous.years)
    }

    @Test
    fun `区间内全部匹配年升序列出`() {
        // 红点：枚举步长错位或未按升序，命中年份清单 / 顺序断言会红。
        val single = Contract.findYears("丙午", 2000, 2050) as CycleResult.Resolved
        assertEquals("丙午", single.ganzhi)
        assertEquals("马", single.zodiac)

        val multi = Contract.findYears("丙午", 1900, 2000) as CycleResult.Ambiguous
        assertEquals(listOf(1906, 1966), multi.years)
    }

    @Test
    fun `年份零与负数越界拒绝`() {
        // 红点：≤0 年份被静默折算成公元前干支，OutOfRange 分支断言会红。
        val zero = Contract.resolveYear(0)
        assertTrue(zero is CycleResult.OutOfRange)
        assertEquals(0, (zero as CycleResult.OutOfRange).year)

        val negative = Contract.resolveYear(-5)
        assertTrue(negative is CycleResult.OutOfRange)
        assertEquals(-5, (negative as CycleResult.OutOfRange).year)
    }

    @Test
    fun `区间倒置拒绝`() {
        // 红点：倒置区间被静默交换两端，InsufficientData 分支断言会红。
        val outcome = Contract.findYears("甲子", 2000, 1900)
        assertTrue(outcome is CycleResult.InsufficientData)
    }

    @Test
    fun `干支字非法长度错字表外奇偶不配均拒绝`() {
        // 红点：非法配法被放行成 Resolved，各分支类型断言会红。
        val wrongLength = Contract.resolveGanzhi("甲子年")
        assertTrue(wrongLength is CycleResult.InsufficientData)

        val illegalChar = Contract.resolveGanzhi("甲X")
        assertTrue(illegalChar is CycleResult.InsufficientData)

        // 甲（天干 0，偶）配丑（地支 1，奇）：奇偶相左，六十甲子中不存在。
        val parityMismatch = Contract.resolveGanzhi("甲丑")
        assertTrue(parityMismatch is CycleResult.InsufficientData)
    }

    @Test
    fun `区间跨度过大拒绝`() {
        // 红点：超大区间被静默截断枚举，InsufficientData 分支断言会红。
        val outcome = Contract.findYears("甲子", 1, 10000)
        assertTrue(outcome is CycleResult.InsufficientData)
    }

    @Test
    fun `常用历史年份抽样干支生肖`() {
        // 红点：任一年份取模错位，对应抽样断言会红；抽样覆盖清 / 明 / 近代交界。
        val cases = mapOf(
            1949 to ("己丑" to "牛"),
            1911 to ("辛亥" to "猪"),
            1912 to ("壬子" to "鼠"),
            2000 to ("庚辰" to "龙"),
            1985 to ("乙丑" to "牛"),
        )
        cases.forEach { (year, expected) ->
            val resolved = Contract.resolveYear(year) as CycleResult.Resolved
            assertEquals(expected.first, resolved.ganzhi)
            assertEquals(expected.second, resolved.zodiac)
        }
    }

    @Test
    fun `同输入两次求解结果一致确定性`() {
        // 红点：求解依赖遍历序 / 内部可变状态，两次结果不等即断言红。
        val first = Contract.findYears("甲子", 1900, 2000)
        val second = Contract.findYears("甲子", 1900, 2000)
        assertEquals(first, second)

        val yearFirst = Contract.resolveYear(2026)
        val yearSecond = Contract.resolveYear(2026)
        assertEquals(yearFirst, yearSecond)
    }

    @Test
    fun `生肖字非法拒绝`() {
        // 红点：表外生肖被兜底映射成某一属相，InsufficientData 分支断言会红。
        val direct = Contract.resolveZodiac("猫")
        assertTrue(direct is CycleResult.InsufficientData)

        val viaConsistency = Contract.checkConsistency("甲子", "猫")
        assertTrue(viaConsistency is CycleResult.InsufficientData)
    }

    @Test
    fun `最近年份反查唯一命中与正中歧义`() {
        // 红点：就近折半周期方向算反，或等距候选被静默择一，候选年份断言会红。
        val exact = Contract.nearestYear("甲子", 1984) as CycleResult.Resolved
        assertEquals("甲子", exact.ganzhi)

        val nearest = Contract.nearestYearOf("甲子", 1984)
        assertEquals(1984, nearest)

        // 1954 恰为 1924 与 1984 正中，等距 30 年，两个候选并列歧义。
        val tie = Contract.nearestYear("甲子", 1954) as CycleResult.Ambiguous
        assertEquals(listOf(1924, 1984), tie.years)
    }

    @Test
    fun `区间内无匹配年显式落数据不足`() {
        // 红点：无匹配被静默返回空 Resolved 或空白态，InsufficientData 分支断言会红。
        val outcome = Contract.findYears("甲子", 2000, 2020)
        assertTrue(outcome is CycleResult.InsufficientData)
    }

    @Test
    fun `区间端点非正整数越界拒绝`() {
        // 红点：端点 ≤0 被静默按 1 处理，OutOfRange 分支断言会红。
        val zeroLower = Contract.findYears("甲子", 0, 2000)
        assertTrue(zeroLower is CycleResult.OutOfRange)
        assertEquals(0, (zeroLower as CycleResult.OutOfRange).year)

        val negativeUpper = Contract.findYears("甲子", 100, -3)
        assertTrue(negativeUpper is CycleResult.OutOfRange)
        assertEquals(-3, (negativeUpper as CycleResult.OutOfRange).year)
    }
}
