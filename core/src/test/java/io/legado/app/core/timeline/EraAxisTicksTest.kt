package io.legado.app.core.timeline

import io.legado.app.core.timeline.EraAxisTicks.AxisTicksResult
import io.legado.app.core.timeline.EraAxisTicks.DynastySegment
import io.legado.app.core.timeline.EraAxisTicks.AxisTicksResult.InvalidInterval
import io.legado.app.core.timeline.EraAxisTicks.AxisTicksResult.InvalidParameter
import io.legado.app.core.timeline.EraAxisTicks.AxisTicksResult.MissingYears
import io.legado.app.core.timeline.EraAxisTicks.AxisTicksResult.SegmentConflict
import io.legado.app.core.timeline.EraAxisTicks.SegmentBinding
import io.legado.app.core.timeline.EraAxisTicks.AxisTicksResult.Success
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [EraAxisTicks] 纪年刻度分段纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：正年区间、跨公元前后（-1→1，无 0 年）、边界年强制落刻度、
 * 步长择优、目标刻度数收敛、缺年缺口、分段重叠、区间倒置、起止年相同、参数非法、刻度
 * 有序去重、同输入确定性、分段绑定、空分段表整段缺年、段内边界倒置、全覆盖缺口为空、
 * 纯公元前区间、步长表集中。每条用例标注「改坏哪条生产规则会让它红」。
 */
class EraAxisTicksTest {

    /** 夹具：整段覆盖区间的单分段。 */
    private fun cover(name: String, start: Int, end: Int) = DynastySegment(name, start, end)

    /** 夹具快捷发起刻度分段。 */
    private fun axis(
        start: Int,
        end: Int,
        target: Int,
        segments: List<DynastySegment>,
    ): AxisTicksResult = EraAxisTicks.buildAxis(
        startYear = start,
        endYear = end,
        targetTicks = target,
        segments = segments,
    )

    @Test
    fun `正年区间成功出轴且起点终点落刻度`() {
        // 红点：成功分支被误判成缺年 / 冲突，或起点终点未强制落轴，下列断言会红。
        val result = axis(618, 907, 12, listOf(cover("唐", 618, 907)))
        assertEquals(true, result is Success)
        val success = result as Success
        assertEquals(618, success.ticks.first().year)
        assertEquals(EraAxisTicks.TickRole.START, success.ticks.first().role)
        assertEquals(907, success.ticks.last().year)
        assertEquals(EraAxisTicks.TickRole.END, success.ticks.last().role)
        assertTrue(success.ticks.size >= 2)
    }

    @Test
    fun `跨公元前后区间不含公元0年且两端落轴`() {
        // 红点：折算仍按带符号整数直算，-1 与 1 之间会多出 0 年刻度，本用例命中 0 即红。
        val result = axis(-1, 1, 3, listOf(cover("交界", -1, -1), cover("公元", 1, 1)))
        assertEquals(true, result is Success)
        val ticks = (result as Success).ticks.map { it.year }
        assertTrue(ticks.contains(-1))
        assertTrue(ticks.contains(1))
        assertFalse(ticks.contains(0))
    }

    @Test
    fun `边界年在步长不对齐时仍强制落刻度`() {
        // 红点：终点只按整步落点生成、未强制补端点，907 缺席即红。
        val result = axis(618, 907, 12, listOf(cover("唐", 618, 907)))
        val ticks = (result as Success).ticks.map { it.year }
        assertTrue(ticks.contains(618))
        assertTrue(ticks.contains(907))
    }

    @Test
    fun `长区间步长择优命中25年档`() {
        // 红点：择优口径改成只看步长大小或不估算刻度数，命中档与预期 25 不符即红。
        // 跨度 200：step25 估 9 刻（差 1），step10 估 21 刻（差 11），step50 估 5 刻（差 5）。
        val result = axis(1, 200, 10, listOf(cover("全段", 1, 200)))
        val success = result as Success
        assertEquals(25, success.stepYears)
    }

    @Test
    fun `目标刻度数极少时收敛到百年级大步长且只出三刻`() {
        // 红点：择优不向目标数量收敛，长区间被密步长撑出上百刻度，刻度数断言会红。
        val result = axis(1, 200, 3, listOf(cover("全段", 1, 200)))
        val success = result as Success
        assertEquals(100, success.stepYears)
        assertEquals(3, success.ticks.size)
    }

    @Test
    fun `分段表未覆盖年份列出两段缺年缺口`() {
        // 红点：缺年被静默补段或缺口合并成一段，缺口数量 / 端点 / 年数断言会红。
        val result = axis(50, 300, 10, listOf(cover("中段", 100, 200)))
        assertEquals(true, result is MissingYears)
        val missing = result as MissingYears
        assertEquals(2, missing.gaps.size)
        assertEquals(50, missing.gaps[0].startYear)
        assertEquals(99, missing.gaps[0].endYear)
        assertEquals(50, missing.gaps[0].yearCount)
        assertEquals(201, missing.gaps[1].startYear)
        assertEquals(300, missing.gaps[1].endYear)
        assertEquals(100, missing.gaps[1].yearCount)
    }

    @Test
    fun `分段两两重叠落入分段冲突态并列冲突段名`() {
        // 红点：重叠未被检出而进入覆盖闸，结果会落缺年或成功，类型断言即红。
        val result = axis(100, 250, 10, listOf(
            cover("甲", 100, 200),
            cover("乙", 150, 250),
        ))
        assertEquals(true, result is SegmentConflict)
        val conflict = result as SegmentConflict
        assertEquals(1, conflict.conflicts.size)
        assertTrue(conflict.conflicts[0].names.contains("甲"))
        assertTrue(conflict.conflicts[0].names.contains("乙"))
        assertEquals(150, conflict.conflicts[0].overlapStartYear)
        assertEquals(200, conflict.conflicts[0].overlapEndYear)
    }

    @Test
    fun `区间倒置落入区间非法态`() {
        // 红点：倒置区间被夹取成正区间继续出轴，类型断言即红。
        val result = axis(907, 618, 10, listOf(cover("唐", 618, 907)))
        assertEquals(true, result is InvalidInterval)
        assertTrue((result as InvalidInterval).reason.contains("倒置"))
    }

    @Test
    fun `起止年相同落入区间非法态`() {
        // 红点：单点区间被当成跨度 0 出一条刻度，类型断言即红。
        val result = axis(100, 100, 10, listOf(cover("单点", 100, 100)))
        assertEquals(true, result is InvalidInterval)
    }

    @Test
    fun `目标刻度数为零落入参数非法态`() {
        // 红点：≤0 目标数被当成默认值继续出轴，类型断言即红。
        val result = axis(1, 100, 0, listOf(cover("全段", 1, 100)))
        assertEquals(true, result is InvalidParameter)
    }

    @Test
    fun `目标刻度数超上限落入参数非法态`() {
        // 红点：>200 未被上限闸拦住而继续择优，类型断言即红。
        val over = axis(1, 100, 201, listOf(cover("全段", 1, 100)))
        assertEquals(true, over is InvalidParameter)
        val negative = axis(1, 100, -3, listOf(cover("全段", 1, 100)))
        assertEquals(true, negative is InvalidParameter)
    }

    @Test
    fun `刻度按年序升序且无重复`() {
        // 红点：刻度插入顺序未排序或端点覆盖内点产生重复，有序 / 去重断言会红。
        val result = axis(-300, 300, 30, listOf(cover("全段", -300, 300)))
        val ticks = (result as Success).ticks.map { it.year }
        assertEquals(ticks.size, ticks.distinct().size)
        assertEquals(ticks, ticks.sorted())
    }

    @Test
    fun `同输入两次调用结果逐字一致确定性`() {
        // 红点：内核混入时钟 / 哈希序 / 随机源，两次结果不等即红。
        val first = axis(-770, -221, 12, listOf(
            cover("春秋", -770, -476),
            cover("战国", -475, -221),
        ))
        val second = axis(-770, -221, 12, listOf(
            cover("春秋", -770, -476),
            cover("战国", -475, -221),
        ))
        assertEquals(first, second)
    }

    @Test
    fun `分段绑定只收本段闭区间内的刻度`() {
        // 红点：绑定边界按错位（含端点被划到邻段），段内刻度归属断言会红。
        val result = axis(-770, -221, 12, listOf(
            cover("春秋", -770, -476),
            cover("战国", -475, -221),
        ))
        val success = result as Success
        assertEquals(2, success.segments.size)
        val chunqiu: SegmentBinding = success.segments[0]
        val zhanguo: SegmentBinding = success.segments[1]
        assertTrue(chunqiu.tickYears.all { it <= -476 })
        assertTrue(zhanguo.tickYears.all { it >= -475 })
        assertTrue(chunqiu.tickYears.contains(-770))
        assertTrue(zhanguo.tickYears.contains(-221))
    }

    @Test
    fun `空分段表整段判缺年不出空白成功态`() {
        // 红点：空表被静默当成全覆盖出轴，类型断言即红。
        val result = axis(100, 200, 10, emptyList())
        assertEquals(true, result is MissingYears)
        val missing = result as MissingYears
        assertEquals(1, missing.gaps.size)
        assertEquals(100, missing.gaps[0].startYear)
        assertEquals(200, missing.gaps[0].endYear)
        assertEquals(101, missing.gaps[0].yearCount)
    }

    @Test
    fun `段内边界倒置落入分段冲突态`() {
        // 红点：段内 start>end 未被结构闸检出，被当成正常区间参与重叠 / 覆盖计算即红。
        val result = axis(100, 200, 10, listOf(cover("倒段", 200, 100)))
        assertEquals(true, result is SegmentConflict)
        val conflict = result as SegmentConflict
        assertEquals(1, conflict.conflicts[0].names.size)
        assertEquals("倒段", conflict.conflicts[0].names[0])
    }

    @Test
    fun `全段覆盖时成功态缺口列表为空`() {
        // 红点：覆盖合并把衔接段误判成缺口，成功态 gaps 非空即红。
        val result = axis(100, 200, 10, listOf(cover("全段", 100, 200)))
        val success = result as Success
        assertEquals(0, success.gaps.size)
    }

    @Test
    fun `纯公元前区间刻度年份全部为负且两端落轴`() {
        // 红点：负年折算错位产生正年 / 0 年刻度，符号与端点断言会红。
        val result = axis(-722, -453, 10, listOf(cover("春秋", -722, -453)))
        val success = result as Success
        assertTrue(success.ticks.all { it.year < 0 })
        assertEquals(-722, success.ticks.first().year)
        assertEquals(-453, success.ticks.last().year)
    }

    @Test
    fun `步长表与上限集中定义与规格一致`() {
        // 红点：步长档被散落改到分支内、或上限被抬高，常量断言会红。
        assertEquals(listOf(1, 5, 10, 25, 50, 100), EraAxisTicks.STEP_YEARS)
        assertEquals(200, EraAxisTicks.MAX_TARGET_TICKS)
        assertEquals(1, EraAxisTicks.MIN_TARGET_TICKS)
    }

    @Test
    fun `相邻分段在公元交界衔接不留缺年`() {
        // 红点：-1 与 1 被当成中间隔了一年而报缺口，覆盖闸误判即红。
        val result = axis(-10, 10, 8, listOf(
            cover("前", -10, -1),
            cover("后", 1, 10),
        ))
        assertEquals(true, result is Success)
        assertEquals(0, (result as Success).gaps.size)
    }
}
