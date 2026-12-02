package io.legado.app.core.sky

import io.legado.app.core.sky.TwentyEightMansionsContract.BandState
import io.legado.app.core.sky.TwentyEightMansionsContract.Contract
import io.legado.app.core.sky.TwentyEightMansionsContract.MansionResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TwentyEightMansionsContract] 二十八宿环带定位单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：宿序对齐 asterisms.csv 行 5–32、距度 360/28 等分兜底、
 * 宿界左闭右开、黄经回绕到 [0,360)、方位角正北 0° 顺时针、边界落空档 / 重叠 / 非法 sealed 分支；
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class TwentyEightMansionsTest {

    /** 测试注入表：距度由入参给定，宿名 / 组名为测试占位。 */
    private fun tableOf(vararg spans: Double): List<Contract.MansionEntry> =
        spans.mapIndexed { i, s -> Contract.MansionEntry("c$i", "宿$i", "测试组", s, "测试注入表") }

    @Test
    fun `内置表二十八宿名称与稳定序逐字固定`() {
        // 红点：宿序错位、宿名被改写或漏宿，名称 / 序号断言会红。
        val expected = listOf(
            "角宿", "亢宿", "氐宿", "房宿", "心宿", "尾宿", "箕宿",
            "斗宿", "牛宿", "女宿", "虚宿", "危宿", "室宿", "壁宿",
            "奎宿", "娄宿", "胃宿", "昴宿", "毕宿", "觜宿", "参宿",
            "井宿", "鬼宿", "柳宿", "星宿", "张宿", "翼宿", "轸宿",
        )
        assertEquals(expected.size, Contract.MANSION_COUNT)
        assertEquals(expected, Contract.TABLE.map { it.name })
        Contract.TABLE.forEachIndexed { i, entry -> assertEquals(i, Contract.TABLE.indexOf(entry)) }
    }

    @Test
    fun `七宿分组按东东北西南方位归属`() {
        // 红点：分组串列错位（如北宿挂到西组），对应组名断言会红。
        val byName = Contract.TABLE.associateBy { it.name }
        assertEquals("东方苍龙七宿", byName.getValue("角宿").group)
        assertEquals("东方苍龙七宿", byName.getValue("箕宿").group)
        assertEquals("北方玄武七宿", byName.getValue("斗宿").group)
        assertEquals("北方玄武七宿", byName.getValue("壁宿").group)
        assertEquals("西方白虎七宿", byName.getValue("奎宿").group)
        assertEquals("西方白虎七宿", byName.getValue("参宿").group)
        assertEquals("南方朱雀七宿", byName.getValue("井宿").group)
        assertEquals("南方朱雀七宿", byName.getValue("轸宿").group)
    }

    @Test
    fun `黄经零度起于角宿宿度为零方位正北`() {
        // 红点：起宿取错（如从斗宿起）、起度偏移或方位角口径反转，宿名 / 宿度 / 方位断言会红。
        val resolved = Contract.resolve(0.0) as MansionResult.Resolved
        assertEquals("角宿", resolved.name)
        assertEquals(0, resolved.index)
        assertEquals(0.0, resolved.degreeInMansion, 1.0e-12)
        assertEquals(0.0, resolved.startDeg, 1.0e-12)
        assertEquals(0.0, resolved.azimuthDeg, 1.0e-12)
        assertTrue(resolved.onBoundary)
        assertEquals(BandState.COVERED, resolved.bandState)
    }

    @Test
    fun `黄经359点999落轸宿宿内度逼近宿宽`() {
        // 红点：末宿归属错位或回绕方向相反，宿名 / 序号 / 宿内度断言会红。
        val resolved = Contract.resolve(359.999) as MansionResult.Resolved
        assertEquals("轸宿", resolved.name)
        assertEquals(27, resolved.index)
        assertTrue(resolved.degreeInMansion >= 0.0)
        assertTrue(resolved.degreeInMansion < resolved.spanDeg)
        assertEquals(359.999, resolved.azimuthDeg, 1.0e-9)
    }

    @Test
    fun `黄经360回绕与零度同宿同度`() {
        // 红点：360 未回绕到 0 而落空档或末宿，两次结果逐字段比对会红。
        val atZero = Contract.resolve(0.0) as MansionResult.Resolved
        val atWrap = Contract.resolve(360.0) as MansionResult.Resolved
        assertEquals(atZero.name, atWrap.name)
        assertEquals(atZero.index, atWrap.index)
        assertEquals(atZero.degreeInMansion, atWrap.degreeInMansion, 1.0e-12)
        assertEquals(atZero.startDeg, atWrap.startDeg, 1.0e-12)
        assertEquals(atZero.azimuthDeg, atWrap.azimuthDeg, 1.0e-12)
    }

    @Test
    fun `负数黄经回绕到对应正角度`() {
        // 红点：负数取模未归一（得负角度）会落空档或错宿，宿名断言会红。
        val minusOne = Contract.resolve(-1.0) as MansionResult.Resolved
        assertEquals("轸宿", minusOne.name)
        assertEquals(359.0, minusOne.azimuthDeg, 1.0e-12)

        val fullNegative = Contract.resolve(-360.0) as MansionResult.Resolved
        assertEquals("角宿", fullNegative.name)
        assertEquals(0.0, fullNegative.azimuthDeg, 1.0e-12)
    }

    @Test
    fun `超360多圈仍按整圈回绕`() {
        // 红点：多圈累加未取模，角度越界落空档；宿名 / 方位断言会红。
        val twoTurns = Contract.resolve(720.0) as MansionResult.Resolved
        assertEquals("角宿", twoTurns.name)
        assertEquals(0.0, twoTurns.azimuthDeg, 1.0e-12)

        val oneTurnPlusSpan = Contract.resolve(360.0 + Contract.EQUAL_SPAN_DEG) as MansionResult.Resolved
        assertEquals("亢宿", oneTurnPlusSpan.name)
        assertTrue(oneTurnPlusSpan.onBoundary)
    }

    @Test
    fun `宿界左闭右开压界归属下一宿`() {
        // 红点：右闭（压界归本宿）或左开（起度归上一宿），宿名与宿度断言会红。
        val boundary = Contract.resolve(Contract.EQUAL_SPAN_DEG) as MansionResult.Resolved
        assertEquals("亢宿", boundary.name)
        assertEquals(1, boundary.index)
        assertEquals(0.0, boundary.degreeInMansion, 1.0e-12)
        assertTrue(boundary.onBoundary)
    }

    @Test
    fun `方位角四正与正北零顺时针一致`() {
        // 红点：方位角口径为逆时针或偏移 90°，四正方位断言会红。
        assertEquals(90.0, (Contract.resolve(90.0) as MansionResult.Resolved).azimuthDeg, 1.0e-9)
        assertEquals(180.0, (Contract.resolve(180.0) as MansionResult.Resolved).azimuthDeg, 1.0e-9)
        assertEquals(270.0, (Contract.resolve(270.0) as MansionResult.Resolved).azimuthDeg, 1.0e-9)
    }

    @Test
    fun `NaN与无穷入参落InvalidInput不抛异常`() {
        // 红点：非有限值被当成角度参与取模 / 比较会崩或落空档；分支断言会红。
        assertTrue(Contract.resolve(Double.NaN) is MansionResult.InvalidInput)
        assertTrue(Contract.resolve(Double.POSITIVE_INFINITY) is MansionResult.InvalidInput)
        assertTrue(Contract.resolve(Double.NEGATIVE_INFINITY) is MansionResult.InvalidInput)
    }

    @Test
    fun `空宿表落EmptyTable`() {
        // 红点：空表被默认兜底到内置宿表，分支断言会红。
        val outcome = Contract.resolve(10.0, table = emptyList())
        assertTrue(outcome is MansionResult.EmptyTable)
    }

    @Test
    fun `距度为零落InvalidTable`() {
        // 红点：0 距度段被当成合法空段跳过，分支断言会红。
        val outcome = Contract.resolve(10.0, table = tableOf(120.0, 0.0, 120.0, 120.0))
        assertTrue(outcome is MansionResult.InvalidTable)
    }

    @Test
    fun `距度合计不等于360落MismatchedScale归一化后解得`() {
        // 红点：合计不等被静默摊平进内置口径，分支断言会红；归一化后应按比例缩到整圈。
        val raw = Contract.resolve(50.0, table = tableOf(100.0, 100.0, 100.0))
        val mismatch = raw as MansionResult.MismatchedScale
        assertEquals(300.0, mismatch.totalDeg, 1.0e-9)

        val normalized = Contract.resolve(
            50.0,
            table = tableOf(100.0, 100.0, 100.0),
            normalizeScale = true,
        ) as MansionResult.Resolved
        assertEquals("宿0", normalized.name)
        assertEquals(BandState.COVERED, normalized.bandState)
    }

    @Test
    fun `表段合计不足整圈落点落空档OutOfBand`() {
        // 红点：空档被强行归属末宿或落空默认宿，分支 / 状态断言会红。
        val gap = Contract.resolve(
            300.0,
            table = tableOf(120.0, 120.0),
            enforceScale = false,
        )
        assertTrue(gap is MansionResult.OutOfBand)
        assertEquals(300.0, (gap as MansionResult.OutOfBand).azimuthDeg, 1.0e-9)

        val covered = Contract.resolve(
            100.0,
            table = tableOf(120.0, 120.0),
            enforceScale = false,
        ) as MansionResult.Resolved
        assertEquals("宿0", covered.name)
    }

    @Test
    fun `合计超整圈尾段绕回首段重叠带判OVERLAP`() {
        // 红点：绕圈尾段未回溯首段，重叠被漏判成 COVERED；状态断言会红。
        val overlap = Contract.resolve(
            20.0,
            table = tableOf(200.0, 200.0),
            enforceScale = false,
        ) as MansionResult.Resolved
        assertEquals("宿0", overlap.name)
        assertEquals(BandState.OVERLAP, overlap.bandState)
    }

    @Test
    fun `十万次批量查询确定性且不抛异常`() {
        // 红点：批量结果随遍历序 / 内部状态漂移，两次逐字段比对会红；任一角度抛异常即本测失败。
        val lons = List(100_000) { it * 360.0 / 100_000 }
        val firstPass = Contract.resolveBatch(lons)
        val secondPass = Contract.resolveBatch(lons)
        assertEquals(lons.size, firstPass.size)
        assertEquals(firstPass, secondPass)
        assertTrue(firstPass.none { it is MansionResult.InvalidInput })
    }

    @Test
    fun `等分表每宿弧长按整圈弧长折算`() {
        // 红点：弧长比例算反（宿宽 / 整圈取反）或周长口径丢失，数值断言会红。
        val inDeg = Contract.arcLengthPx(Contract.EQUAL_SPAN_DEG, 360.0, 360.0)
        assertEquals(Contract.EQUAL_SPAN_DEG, inDeg, 1.0e-9)

        val inPx = Contract.arcLengthPx(Contract.EQUAL_SPAN_DEG, 360.0, 1000.0)
        assertEquals(1000.0 / 28.0, inPx, 1.0e-9)
    }

    @Test
    fun `同输入两次调用逐字段相等幂等`() {
        // 红点：函数读了时钟 / 随机源或留可变状态，两次结果不等；字段比对会红。
        val a = Contract.resolve(137.35) as MansionResult.Resolved
        val b = Contract.resolve(137.35) as MansionResult.Resolved
        assertEquals(a.name, b.name)
        assertEquals(a.index, b.index)
        assertEquals(a.spanDeg, b.spanDeg, 1.0e-12)
        assertEquals(a.degreeInMansion, b.degreeInMansion, 1.0e-12)
        assertEquals(a.startDeg, b.startDeg, 1.0e-12)
        assertEquals(a.endDeg, b.endDeg, 1.0e-12)
        assertEquals(a.azimuthDeg, b.azimuthDeg, 1.0e-12)
        assertEquals(a.bandState, b.bandState)
        assertEquals(a.onBoundary, b.onBoundary)
    }

    @Test
    fun `宿内度数始终落在本宿宽度内`() {
        // 红点：宿内度越出本宿区间（起度累加错位），区间断言会红。
        for (i in 0 until 360) {
            val resolved = Contract.resolve(i.toDouble()) as MansionResult.Resolved
            assertTrue(resolved.degreeInMansion >= 0.0)
            assertTrue(resolved.degreeInMansion < resolved.spanDeg)
            assertFalse(resolved.degreeInMansion.isNaN())
        }
    }
}
