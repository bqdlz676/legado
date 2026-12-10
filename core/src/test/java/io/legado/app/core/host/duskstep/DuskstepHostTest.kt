package io.legado.app.core.host.duskstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * duskstep 纯 JVM 单测：五段落段、等值归属、边界顺序与越界、整日计划时长对账。
 */
class DuskstepHostTest {

    private fun host() = DuskstepHost()

    private fun boundaries() = StepBoundaries(
        morningTwilightStart = 300,
        sunrise = 420,
        sunset = 1080,
        eveningTwilightEnd = 1200,
    )

    /** 前段夜：100 落前夜。 */
    @Test
    fun `前夜分钟落前夜段`() {
        val result = host().classify(100, boundaries())
        assertTrue(result.isOk)
        assertEquals(SegmentLabel.NIGHT_MORNING, result.label)
        assertEquals(0, result.segmentIndex)
    }

    /** 晨昏：360 落晨昏段。 */
    @Test
    fun `晨昏分钟落晨昏段`() {
        val result = host().classify(360, boundaries())
        assertEquals(SegmentLabel.TWILIGHT_MORNING, result.label)
    }

    /** 昼：720 落昼段。 */
    @Test
    fun `白昼分钟落昼段`() {
        val result = host().classify(720, boundaries())
        assertEquals(SegmentLabel.DAY, result.label)
        assertEquals(2, result.segmentIndex)
    }

    /** 暮：1140 落暮段。 */
    @Test
    fun `傍晚分钟落暮段`() {
        val result = host().classify(1140, boundaries())
        assertEquals(SegmentLabel.TWILIGHT_EVENING, result.label)
    }

    /** 后段夜：1300 落夜后段。 */
    @Test
    fun `夜后分钟落夜后段`() {
        val result = host().classify(1300, boundaries())
        assertEquals(SegmentLabel.NIGHT_EVENING, result.label)
    }

    /** 等值归属：恰等于晨昏起点，归晨昏而非前夜。 */
    @Test
    fun `边界分钟归右段-晨昏起点`() {
        val result = host().classify(300, boundaries())
        assertEquals(SegmentLabel.TWILIGHT_MORNING, result.label)
    }

    /** 等值归属：恰等于日出，归昼而非晨昏。 */
    @Test
    fun `边界分钟归右段-日出`() {
        val result = host().classify(420, boundaries())
        assertEquals(SegmentLabel.DAY, result.label)
    }

    /** 等值归属：恰等于日落，归暮而非昼。 */
    @Test
    fun `边界分钟归右段-日落`() {
        val result = host().classify(1080, boundaries())
        assertEquals(SegmentLabel.TWILIGHT_EVENING, result.label)
    }

    /** 等值归属：恰等于暮终点，归夜后而非暮。 */
    @Test
    fun `边界分钟归右段-暮终点`() {
        val result = host().classify(1200, boundaries())
        assertEquals(SegmentLabel.NIGHT_EVENING, result.label)
    }

    /** 整日计划生成五段且顺序与枚举一致。 */
    @Test
    fun `计划生成五段有序`() {
        val plan = host().plan(boundaries())
        assertTrue(plan.isOk)
        assertEquals(5, plan.segments.size)
        assertEquals(SegmentLabel.NIGHT_MORNING, plan.segments[0].label)
        assertEquals(SegmentLabel.NIGHT_EVENING, plan.segments[4].label)
    }

    /** 五段时长之和等于一日 1440 分钟。 */
    @Test
    fun `五段时长对账一日`() {
        val plan = host().plan(boundaries())
        val total = plan.segments.sumOf { it.duration }
        assertEquals(1440, total)
    }

    /** 边界顺序倒挂判 BAD_ORDER。 */
    @Test
    fun `边界倒挂判顺序非法`() {
        val bad = StepBoundaries(morningTwilightStart = 500, sunrise = 400, sunset = 300, eveningTwilightEnd = 200)
        assertEquals(StepCode.BAD_ORDER, host().validate(bad))
    }

    /** 边界超出 0..1440 判 BAD_BOUNDARY。 */
    @Test
    fun `边界越界判非法`() {
        val bad = StepBoundaries(morningTwilightStart = 0, sunrise = 100, sunset = 1500, eveningTwilightEnd = 1440)
        assertEquals(StepCode.BAD_BOUNDARY, host().validate(bad))
    }

    /** 查询分钟 1440 越出当日，判 BAD_MINUTE。 */
    @Test
    fun `查询分钟越界`() {
        val result = host().classify(1440, boundaries())
        assertEquals(StepCode.BAD_MINUTE, result.code)
    }

    /** 统计归并：昼 660、晨昏 240、夜 540，且对账一致。 */
    @Test
    fun `统计三类时长归并`() {
        val plan = host().plan(boundaries())
        val stats = DuskstepStats().summarize(plan)
        assertEquals(660, stats.dayMinutes)
        assertEquals(240, stats.twilightMinutes)
        assertEquals(540, stats.nightMinutes)
        assertTrue(stats.consistent)
    }

    @Test
    fun `昼段时长落点边界清单与白昼判定`() {
        val h = host()
        val plan = h.plan(boundaries())
        assertEquals(660, h.dayDuration(plan))
        assertEquals(660, h.durationOf(plan, SegmentLabel.DAY))
        assertEquals(SegmentLabel.DAY, h.segmentAt(720, boundaries())!!.label)
        assertEquals(listOf(300, 420, 1080, 1200), h.boundaryMinutes(boundaries()))
        assertTrue(h.isDaytime(720, boundaries()))
        assertTrue(!h.isDaytime(1300, boundaries()))
    }

    @Test
    fun `边界描述段序完整与下标回查`() {
        val h = host()
        assertTrue(h.describe(boundaries()).contains("300"))
        assertEquals(SegmentLabel.DAY, SegmentLabel.byOrdinal(2))
        // 契约补码线虚构成员：isComplete 是 DuskstepStats 计算器方法（接 stats 参数），并非 StepStats 属性；已按主源实际 API 改写，未新增主源成员。
        val calc = DuskstepStats()
        val stats = calc.summarize(h.plan(boundaries()))
        assertTrue(calc.isComplete(stats))
    }

    @Test
    fun `昼夜差昼长暮色占比与最长段`() {
        val calc = DuskstepStats()
        val stats = calc.summarize(host().plan(boundaries()))
        // 契约补码线虚构成员：nightMinusDay/isDayLonger/isNightLonger/twilightTotal/twilightShare 均为计算器方法（接 stats 参数），非 StepStats 属性；已按主源实际 API 改写，未新增主源成员。
        assertEquals(-120, calc.nightMinusDay(stats))
        assertTrue(calc.isDayLonger(stats))
        assertTrue(!calc.isNightLonger(stats))
        assertEquals(240, calc.twilightTotal(stats))
        assertEquals(1.0 / 6.0, calc.twilightShare(stats), 1e-9)
        assertEquals(SegmentLabel.DAY, stats.longestLabel)
    }
}
