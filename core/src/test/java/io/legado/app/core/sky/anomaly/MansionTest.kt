package io.legado.app.core.sky.anomaly

import io.legado.app.core.sky.anomaly.mansion.MansionBatch
import io.legado.app.core.sky.anomaly.mansion.MansionCatalog
import io.legado.app.core.sky.anomaly.mansion.MansionLocator
import io.legado.app.core.sky.anomaly.mansion.MansionOutcome
import io.legado.app.core.sky.anomaly.mansion.MansionProfileRecorder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 二十八宿定位单测（批号 W617 · 纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：宿序逐字固定、区间左闭右开、边界含等号、越界折回 [0,360)、
 * 非法值落封闭回执分支；每条用例标注「改坏哪条生产规则会让它红」。
 */
class MansionTest {

    @Test
    fun `内置表二十八宿名称与稳定序逐字固定`() {
        // 红点：宿序错位、宿名被改写或漏宿，名称 / 数量断言会红。
        val expected = listOf(
            "角宿", "亢宿", "氐宿", "房宿", "心宿", "尾宿", "箕宿",
            "斗宿", "牛宿", "女宿", "虚宿", "危宿", "室宿", "壁宿",
            "奎宿", "娄宿", "胃宿", "昴宿", "毕宿", "觜宿", "参宿",
            "井宿", "鬼宿", "柳宿", "星宿", "张宿", "翼宿", "轸宿",
        )
        assertEquals(expected.size, MansionCatalog.MANSION_COUNT)
        assertEquals(expected, MansionCatalog.TABLE.map { it.name })
        assertEquals(28, MansionCatalog.TABLE.size)
    }

    @Test
    fun `七宿分组按东东北西南方位归属`() {
        // 红点：分组串列错位（如北宿挂到西组），对应组名断言会红。
        val table = MansionCatalog.TABLE
        assertEquals("东方苍龙七宿", table[0].quadrant.label)
        assertEquals("北方玄武七宿", table[7].quadrant.label)
        assertEquals("西方白虎七宿", table[14].quadrant.label)
        assertEquals("南方朱雀七宿", table[21].quadrant.label)
    }

    @Test
    fun `黄经正中定位到对应宿`() {
        // 红点：区间累加错位，正中点位会落到邻宿。
        val first = MansionLocator.locate(0.0)
        assertTrue(first is MansionOutcome.Resolved)
        assertEquals("角宿", (first as MansionOutcome.Resolved).name)
        val span = MansionCatalog.EQUAL_SPAN_DEG
        val third = MansionLocator.locate(span * 3.0 + span / 2.0)
        assertTrue(third is MansionOutcome.Resolved)
        assertEquals("房宿", (third as MansionOutcome.Resolved).name)
    }

    @Test
    fun `宿界含等号压界归本宿并标记边界`() {
        // 红点：左闭右开写成左开右闭，起度等号会落到前一宿。
        val span = MansionCatalog.EQUAL_SPAN_DEG
        val onStart = MansionLocator.locate(span)
        assertTrue(onStart is MansionOutcome.Resolved)
        val resolved = onStart as MansionOutcome.Resolved
        assertEquals("亢宿", resolved.name)
        assertTrue(resolved.onBoundary)
    }

    @Test
    fun `越界黄经折回整圈`() {
        // 红点：归一缺失，360 / 负值 / 超圈值会落非法或错宿。
        val wrap360 = MansionLocator.locate(360.0)
        assertTrue(wrap360 is MansionOutcome.Resolved)
        assertEquals("角宿", (wrap360 as MansionOutcome.Resolved).name)
        val negative = MansionLocator.locate(-1.0)
        assertTrue(negative is MansionOutcome.Resolved)
        assertEquals("轸宿", (negative as MansionOutcome.Resolved).name)
        val overshoot = MansionLocator.locate(370.0)
        assertTrue(overshoot is MansionOutcome.Resolved)
        assertEquals("角宿", (overshoot as MansionOutcome.Resolved).name)
    }

    @Test
    fun `非有限黄经落非法回执不崩溃`() {
        // 红点：闸门①缺失，NaN / 无穷会穿透定位逻辑产生异常或错宿。
        val nan = MansionLocator.locate(Double.NaN)
        assertTrue(nan is MansionOutcome.InvalidInput)
        val inf = MansionLocator.locate(Double.POSITIVE_INFINITY)
        assertTrue(inf is MansionOutcome.InvalidInput)
        assertFalse(nan is MansionOutcome.Resolved)
    }

    @Test
    fun `空宿表落空表回执`() {
        // 红点：闸门②缺失，空表会触发越界或空指针。
        val empty = MansionLocator.locate(0.0, emptyList())
        assertTrue(empty is MansionOutcome.EmptyTable)
    }

    @Test
    fun `宿内度数夹在宿宽之内`() {
        // 红点：宿内度算成负度数或超出宿宽，夹回逻辑缺失会红。
        val span = MansionCatalog.EQUAL_SPAN_DEG
        val outcome = MansionLocator.locate(span / 2.0) as MansionOutcome.Resolved
        assertTrue(outcome.degreeInMansion >= 0.0)
        assertTrue(outcome.degreeInMansion < span)
        assertEquals(0.0, outcome.startDeg, MansionCatalog.EPS_DEG)
    }

    @Test
    fun `批量定位顺序与入参一一对应`() {
        // 红点：批量转发丢序或漏条，条数 / 首末归属断言会红。
        val outcomes = MansionBatch.locateBatch(listOf(0.0, 360.0, -1.0))
        assertEquals(3, outcomes.size)
        assertEquals("角宿", (outcomes[0] as MansionOutcome.Resolved).name)
        assertEquals("角宿", (outcomes[1] as MansionOutcome.Resolved).name)
        assertEquals("轸宿", (outcomes[2] as MansionOutcome.Resolved).name)
    }

    @Test
    fun `分组归约按四方计数并保留未归属桶`() {
        // 红点：归约漏桶或把非法计入方组，计数断言会红。
        val outcomes = MansionBatch.locateBatch(listOf(0.0, spanSafe(), Double.NaN))
        val rollup = MansionBatch.groupRollup(outcomes)
        assertEquals(3L, rollup.values.sum())
        assertTrue(rollup.containsKey("未归属"))
        assertEquals(1L, rollup.getValue("未归属"))
    }

    @Test
    fun `取方组宿名按稳定序排列`() {
        // 红点：过滤分组错位，苍龙组条数 / 首名断言会红。
        val azure = MansionBatch.namesOf(MansionCatalog.TABLE.first().quadrant)
        assertEquals(7, azure.size)
        assertEquals("角宿", azure.first())
        assertEquals("箕宿", azure.last())
    }

    @Test
    fun `画像记录分流计数与快照闭环`() {
        // 红点：累加器漏分支或快照总次不闭合，分流与总数断言会红。
        val recorder = MansionProfileRecorder()
        recorder.record(MansionLocator.locate(0.0))
        recorder.record(MansionLocator.locate(Double.NaN))
        recorder.record(MansionLocator.locate(0.0, emptyList()))
        val snapshot = recorder.snapshot()
        assertEquals(3L, snapshot.total)
        assertEquals(1L, snapshot.resolved)
        assertEquals(1L, snapshot.invalid)
        assertEquals(1L, snapshot.empty)
    }

    private fun spanSafe(): Double = MansionCatalog.EQUAL_SPAN_DEG
}
