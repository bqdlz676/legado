package io.legado.app.core.chronicle

import io.legado.app.core.chronicle.SolarTermWeatherContract.Climate
import io.legado.app.core.chronicle.SolarTermWeatherContract.Contract
import io.legado.app.core.chronicle.SolarTermWeatherContract.TermEntry
import io.legado.app.core.chronicle.SolarTermWeatherContract.WeatherKind
import io.legado.app.core.chronicle.SolarTermWeatherContract.WeatherOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SolarTermWeatherContract] 二十四节气与书中气象联动单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：节气按公历近似日期定位、冬至最冷夏至最热、五态基线参数分表、
 * 正文词覆盖优先于节气基线、交界过渡窗缓动、边界一律落 [WeatherOutcome.InsufficientData]；
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class SolarTermWeatherTest {

    /** 取常态结论的氛围集；非 Resolved 直接失败，避免把空结论当基线用。 */
    private fun resolvedClimate(outcome: WeatherOutcome): Climate = when (outcome) {
        is WeatherOutcome.Resolved -> outcome.climate
        else -> error("期望 Resolved，实得 ${outcome::class.simpleName}")
    }

    @Test
    fun `立春交节日定位为立春且进度为零`() {
        // 红点：交节日被归到前一节气，或进度未从 0 起算，节气名 / 进度断言会红。
        val outcome = Contract.resolve(year = 2026, month = 2, day = 4, localMinute = 720.0)
        val resolved = outcome as WeatherOutcome.Resolved
        assertEquals("立春", resolved.term.label)
        assertEquals(0.0, resolved.term.progress01.toDouble(), 1e-9)
        assertEquals(0, resolved.term.daysElapsed)
    }

    @Test
    fun `节气内进度落在零到一之间并随天数增长`() {
        // 红点：进度越界 [0, 1]、或不随已过天数增长，区间与大小断言会红。
        val early = Contract.resolve(2026, 2, 8, 720.0)
        val late = Contract.resolve(2026, 2, 12, 720.0)
        val earlyClimate = resolvedClimate(early)
        val lateClimate = resolvedClimate(late)
        val earlyTerm = (early as WeatherOutcome.Resolved).term
        val lateTerm = (late as WeatherOutcome.Resolved).term
        assertTrue(earlyTerm.progress01 in 0.0..1.0)
        assertTrue(lateTerm.progress01 in 0.0..1.0)
        assertTrue(lateTerm.progress01 > earlyTerm.progress01)
        assertEquals(WeatherKind.FOG, earlyClimate.kind)
    }

    @Test
    fun `冬至为全年最冷`() {
        // 红点：冷暖指数排布反转、或冬至未压到 -1.0，数值与大小断言会红。
        val winter = Contract.resolve(2026, 12, 22, 720.0)
        val winterClimate = resolvedClimate(winter)
        assertEquals(-1.0, winterClimate.warmthIndex.toDouble(), 1e-9)
        val summer = Contract.resolve(2026, 6, 21, 720.0)
        val summerClimate = resolvedClimate(summer)
        assertTrue(winterClimate.warmthIndex < summerClimate.warmthIndex)
    }

    @Test
    fun `夏至为全年最热且晴态云量最低档之一`() {
        // 红点：夏至未取晴态 / 未压到 +1.0，气象态与冷暖断言会红。
        val outcome = Contract.resolve(2026, 6, 21, 720.0)
        val climate = resolvedClimate(outcome)
        assertEquals(1.0, climate.warmthIndex.toDouble(), 1e-9)
        assertEquals(WeatherKind.CLEAR, climate.kind)
        assertTrue(climate.cloudCover <= 0.30)
    }

    @Test
    fun `雾态基线参数强度与云量非零`() {
        // 红点：雾档基线被清零或错配成降水态，气象态 / 强度断言会红。
        val outcome = Contract.resolve(2026, 4, 5, 720.0) // 清明
        val climate = resolvedClimate(outcome)
        assertEquals(WeatherKind.FOG, climate.kind)
        assertTrue(climate.intensity > 0.0)
        assertTrue(climate.cloudCover > 0.0)
        assertTrue(climate.particleCap >= 0)
    }

    @Test
    fun `雨态基线参数云量高于晴档`() {
        // 红点：雨档云量未高于晴态基线，云量大小断言会红。
        val rain = resolvedClimate(Contract.resolve(2026, 4, 20, 720.0)) // 谷雨
        val clear = resolvedClimate(Contract.resolve(2026, 5, 6, 720.0)) // 立夏
        assertEquals(WeatherKind.RAIN, rain.kind)
        assertTrue(rain.cloudCover > clear.cloudCover)
    }

    @Test
    fun `雪态基线粒子上限为正且强度非零`() {
        // 红点：雪档粒子上限取负或清零，上限与强度断言会红。
        val outcome = Contract.resolve(2026, 12, 7, 720.0) // 大雪
        val climate = resolvedClimate(outcome)
        assertEquals(WeatherKind.SNOW, climate.kind)
        assertTrue(climate.particleCap > 0)
        assertTrue(climate.intensity > 0.0)
    }

    @Test
    fun `正文气象词覆盖节气默认氛围并标注来源`() {
        // 红点：正文词未覆盖基线、或覆盖后仍保留原节气气象态，气象态 / 来源断言会红。
        val outcome = Contract.resolve(
            year = 2026, month = 6, day = 21, localMinute = 720.0,
            bodyText = "推开窗，只见雪满庭阶",
        )
        val overridden = outcome as WeatherOutcome.Overridden
        assertEquals(WeatherKind.SNOW, overridden.climate.kind)
        assertTrue(overridden.source.contains("雪"))
        assertTrue(overridden.reason.contains("正文"))
        // 覆盖只改气象档：节气冷暖指数仍沿用夏至基线。
        assertEquals(1.0, overridden.climate.warmthIndex.toDouble(), 1e-9)
    }

    @Test
    fun `长词优先于单字前缀匹配`() {
        // 红点：词条匹配未按长度降序，「大雪」被「大」类单字截走（本仓单字表内无「大」），
        // 此处锁定「大雪」命中独立条目，覆盖强度应高于普通「雪」档。
        val plain = Contract.resolve(2026, 6, 21, 720.0, bodyText = "雪落无声")
        val heavy = Contract.resolve(2026, 6, 21, 720.0, bodyText = "一夜大雪")
        val plainClimate = (plain as WeatherOutcome.Overridden).climate
        val heavyClimate = (heavy as WeatherOutcome.Overridden).climate
        assertTrue(heavyClimate.intensity > plainClimate.intensity)
    }

    @Test
    fun `交界前后过渡窗内为跨节气过渡结论`() {
        // 红点：过渡窗判定漏做，交界前一日仍落 Resolved；from / to 快照断言会红。
        val outcome = Contract.resolve(2026, 2, 2, 720.0) // 立春 2/4 前两天，窗宽 3 天内
        val transition = outcome as WeatherOutcome.Transitioning
        assertEquals("大寒", transition.from.label)
        assertEquals("立春", transition.to.label)
        assertTrue(transition.climate.warmthIndex in -1.0..1.0)
    }

    @Test
    fun `交节后半窗仍为跨节气过渡结论`() {
        // 红点：后半窗未纳入过渡（只做交节前半窗），交节次日落回纯当前节气，from / to 断言会红。
        val outcome = Contract.resolve(2026, 2, 5, 720.0) // 立春次日，窗宽 3 天后半窗内
        val transition = outcome as WeatherOutcome.Transitioning
        assertEquals("大寒", transition.from.label)
        assertEquals("立春", transition.to.label)
    }

    @Test
    fun `日期非法落数据不足不臆断节气`() {
        // 红点：非法日期被夹到相邻日期继续求解，结论类型断言会红。
        val badMonth = Contract.resolve(2026, 13, 1, 720.0)
        val badDay = Contract.resolve(2026, 2, 30, 720.0)
        assertTrue(badMonth is WeatherOutcome.InsufficientData)
        assertTrue(badDay is WeatherOutcome.InsufficientData)
    }

    @Test
    fun `粒子上限为负的条目落数据不足`() {
        // 红点：负粒子上限被夹到 0 或静默放行，结论类型断言会红。
        val badRegistry = listOf(
            TermEntry("小寒", 1, 6, WeatherKind.SNOW, -0.85, 0.55, 0.70, -150.0, -1),
        )
        val outcome = Contract.resolve(2026, 1, 10, 720.0, registry = badRegistry)
        assertTrue(outcome is WeatherOutcome.InsufficientData)
        assertTrue((outcome as WeatherOutcome.InsufficientData).reason.contains("粒子上限为负"))
    }

    @Test
    fun `同输入两次求解结论确定一致`() {
        // 红点：求解引入无序遍历 / 随机态，两次同输入不一致，字段相等断言会红。
        val first = Contract.resolve(2026, 3, 15, 540.0)
        val second = Contract.resolve(2026, 3, 15, 540.0)
        assertEquals(resolvedClimate(first), resolvedClimate(second))
    }

    @Test
    fun `同日清晨到正午日照剖面单调上升`() {
        // 红点：日照剖面反向或持平，清晨 / 正午大小断言会红；同日冷暖指数须保持一致。
        val dawn = Contract.resolve(2026, 4, 15, 360.0) // 06:00
        val noon = Contract.resolve(2026, 4, 15, 720.0) // 12:00
        val dawnClimate = resolvedClimate(dawn)
        val noonClimate = resolvedClimate(noon)
        assertTrue(dawnClimate.daylight < noonClimate.daylight)
        assertEquals(dawnClimate.warmthIndex, noonClimate.warmthIndex, 1e-9)
    }

    @Test
    fun `覆盖词未登记落数据不足不臆断归属`() {
        // 红点：未登记词被猜成某气象档，结论类型断言会红。
        val outcome = Contract.resolve(2026, 6, 21, 720.0, overrideWord = "雷电")
        assertTrue(outcome is WeatherOutcome.InsufficientData)
        assertTrue((outcome as WeatherOutcome.InsufficientData).reason.contains("未登记"))
    }

    @Test
    fun `过渡窗超半径落数据不足`() {
        // 红点：超半径窗被夹到上限继续插值，结论类型断言会红。
        val outcome = Contract.resolve(
            2026, 2, 2, 720.0,
            transitionWindowDays = Contract.MAX_TRANSITION_DAYS + 1.0,
        )
        assertTrue(outcome is WeatherOutcome.InsufficientData)
        assertTrue((outcome as WeatherOutcome.InsufficientData).reason.contains("超半径"))
    }

    @Test
    fun `节气表为空落数据不足`() {
        // 红点：空表被填默认节气基线，结论类型断言会红。
        val outcome = Contract.resolve(2026, 3, 15, 720.0, registry = emptyList())
        assertTrue(outcome is WeatherOutcome.InsufficientData)
        assertTrue((outcome as WeatherOutcome.InsufficientData).reason.contains("节气表缺失"))
    }

    @Test
    fun `时刻越界与非有限输入落数据不足`() {
        // 红点：越界分钟被取模回卷、NaN 进入剖面计算，结论类型断言会红。
        val outOfRange = Contract.resolve(2026, 3, 15, 1500.0)
        val nanMinute = Contract.resolve(2026, 3, 15, Double.NaN)
        assertTrue(outOfRange is WeatherOutcome.InsufficientData)
        assertTrue(nanMinute is WeatherOutcome.InsufficientData)
    }
}
