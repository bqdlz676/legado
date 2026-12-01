package io.legado.app.core.chronicle

import io.legado.app.core.chronicle.DynasticVitalityContract.Contract
import io.legado.app.core.chronicle.DynasticVitalityContract.DynastyProfile
import io.legado.app.core.chronicle.DynasticVitalityContract.Milestone
import io.legado.app.core.chronicle.DynasticVitalityContract.MilestoneKind
import io.legado.app.core.chronicle.DynasticVitalityContract.VitalityResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DynasticVitalityContract] 盛衰曲线单测（纯 JVM，只用 org.junit）。
 * 断言回源生产件 KDoc：锚点分段单调插值不过冲、强度恒落 0..1、区间外置 0、并立并列不择优、
 * 交叉年显式标记、硬伤落数据不足、锚点不足走默认弧线近似。
 */
class DynasticVitalityTest {

    /** 浮点插值比对容差；Hermite / smoothstep 实现偏差不得超过此档。 */
    private val delta = 1e-6

    private fun milestone(
        year: Int, strength: Double,
        kind: MilestoneKind = MilestoneKind.TURNING, label: String = "锚点 $year",
    ): Milestone = Milestone(year, strength, kind, label)

    private fun profile(
        regime: String, label: String, firstYear: Int, lastYear: Int,
        milestones: List<Milestone> = emptyList(),
    ): DynastyProfile = DynastyProfile(regime, label, firstYear, lastYear, milestones)

    @Test
    fun `两里程碑线性段中点贴合直线插值`() {
        val outcome = Contract.build(profile("linear", "直线朝", 600, 620, listOf(
            milestone(600, 0.2, MilestoneKind.FOUNDING, "开国"),
            milestone(620, 0.8, MilestoneKind.FALL, "亡国"))))
        val curved = outcome as VitalityResult.Curved
        assertEquals(0.5, curved.series.first { it.year == 610 }.strength, delta)
        assertEquals(0.2, curved.series.first().strength, delta)
        assertEquals(0.8, curved.series.last().strength, delta)
    }

    @Test
    fun `默认弧线三分段起势平缓后段跌落`() {
        val approximated = Contract.build(profile("arc", "弧线朝", 100, 130))
            as VitalityResult.Approximated
        val points = approximated.series
        assertTrue(points.size >= 3)
        assertTrue(points.first().strength < points[points.size / 2].strength)
        assertTrue(points[points.size / 2].strength > points.last().strength)
        assertTrue(approximated.reason.isNotBlank())
    }

    @Test
    fun `单调插值不过冲越过锚点包络`() {
        val outcome = Contract.build(profile("swing", "起伏朝", 100, 120, listOf(
            milestone(100, 0.2, MilestoneKind.FOUNDING, "开国"),
            milestone(110, 0.8, MilestoneKind.ZENITH, "盛世"),
            milestone(120, 0.2, MilestoneKind.FALL, "亡国"))))
        val curved = outcome as VitalityResult.Curved
        assertTrue(curved.series.minOf { it.strength } >= 0.2 - delta)
        assertTrue(curved.series.maxOf { it.strength } <= 0.8 + delta)
    }

    @Test
    fun `全部采样强度落在 0 到 1 闭区间`() {
        val outcome = Contract.build(profile("edge", "极界朝", 100, 120, listOf(
            milestone(100, 0.0, MilestoneKind.FOUNDING, "开国"),
            milestone(110, 1.0, MilestoneKind.ZENITH, "极盛"),
            milestone(120, 0.0, MilestoneKind.FALL, "亡国"))))
        val series = when (val r = outcome) {
            is VitalityResult.Curved -> r.series
            is VitalityResult.Degraded -> r.series
            else -> error("边界锚点应可成曲线，实得 $r")
        }
        assertTrue(series.isNotEmpty())
        assertTrue(series.all { it.strength in 0.0..1.0 })
    }

    @Test
    fun `在册区间外置强度为 0`() {
        val curved = Contract.build(profile("span", "跨度朝", 200, 220, listOf(
            milestone(200, 0.3, MilestoneKind.FOUNDING, "开国"),
            milestone(220, 0.3, MilestoneKind.FALL, "亡国")))) as VitalityResult.Curved
        assertEquals(0.0, Contract.strengthAt(curved.series, 200, 220, 199), delta)
        assertEquals(0.0, Contract.strengthAt(curved.series, 200, 220, 221), delta)
        assertEquals(0.0, Contract.strengthAt(curved.series, 200, 220, 0), delta)
        assertTrue(curved.series.first().year == 200)
        assertTrue(curved.series.last().year == 220)
    }

    @Test
    fun `并立两朝并列两条曲线不择一`() {
        val outcome = Contract.compare(listOf(
            profile("east", "东朝", 100, 120, listOf(
                milestone(100, 0.2, MilestoneKind.FOUNDING, "开国"),
                milestone(120, 0.7, MilestoneKind.ZENITH, "盛世"))),
            profile("west", "西朝", 100, 120, listOf(
                milestone(100, 0.7, MilestoneKind.ZENITH, "开国"),
                milestone(120, 0.2, MilestoneKind.DECLINE, "衰乱")))))
        val curved = outcome as VitalityResult.Curved
        assertEquals(2, curved.regimes.size)
        assertEquals(setOf("east", "west"), curved.regimes.map { it.regime }.toSet())
    }

    @Test
    fun `两朝曲线交叉年被标记落在重叠区间`() {
        val outcome = Contract.compare(listOf(
            profile("rising", "上升朝", 100, 119, listOf(
                milestone(100, 0.1, MilestoneKind.FOUNDING, "开国"),
                milestone(119, 0.9, MilestoneKind.ZENITH, "盛世"))),
            profile("falling", "下降朝", 100, 120, listOf(
                milestone(100, 0.9, MilestoneKind.ZENITH, "开国"),
                milestone(120, 0.1, MilestoneKind.FALL, "亡国")))))
        val crossings = (outcome as VitalityResult.Curved).regimes.flatMap { it.crossings }
        assertTrue("两朝一升一降必存在交叉年", crossings.isNotEmpty())
        crossings.forEach {
            assertTrue(it.year in 100..119)
            assertEquals("rising", it.regimeA)
            assertEquals("falling", it.regimeB)
        }
    }

    @Test
    fun `起止年倒置拒绝推演`() {
        val outcome = Contract.build(profile("reversed", "倒置朝", 200, 100, listOf(
            milestone(150, 0.5, MilestoneKind.TURNING, "转折"))))
        assertTrue(outcome is VitalityResult.InsufficientData)
        assertTrue((outcome as VitalityResult.InsufficientData).reason.contains("倒置"))
    }

    @Test
    fun `里程碑年越出在册区间拒绝`() {
        val outcome = Contract.build(profile("out-of-range", "越界朝", 100, 200, listOf(
            milestone(90, 0.4, MilestoneKind.FOUNDING, "早于开国"),
            milestone(200, 0.3, MilestoneKind.FALL, "亡国"))))
        assertTrue(outcome is VitalityResult.InsufficientData)
        assertTrue((outcome as VitalityResult.InsufficientData).reason.contains("越出"))
    }

    @Test
    fun `里程碑强度越出 0 到 1 拒绝`() {
        val tooStrong = Contract.build(profile("over", "过强朝", 100, 120, listOf(
            milestone(100, 0.2, MilestoneKind.FOUNDING, "开国"),
            milestone(120, 1.5, MilestoneKind.ZENITH, "爆表"))))
        assertTrue(tooStrong is VitalityResult.InsufficientData)
        val tooWeak = Contract.build(profile("under", "过弱朝", 100, 120, listOf(
            milestone(100, -0.1, MilestoneKind.FOUNDING, "过弱"),
            milestone(120, 0.3, MilestoneKind.FALL, "亡国"))))
        assertTrue(tooWeak is VitalityResult.InsufficientData)
    }

    @Test
    fun `里程碑少于两个落近似态`() {
        val oneAnchor = Contract.build(profile("one", "单锚朝", 100, 130,
            listOf(milestone(115, 0.6, MilestoneKind.ZENITH, "盛世"))))
        assertTrue(oneAnchor is VitalityResult.Approximated)
        assertTrue((oneAnchor as VitalityResult.Approximated).series.size >= 2)
        assertTrue(Contract.build(profile("none", "无锚朝", 100, 130))
            is VitalityResult.Approximated)
    }

    @Test
    fun `采样步长非正拒绝`() {
        val zeroStep = Contract.build(profile("zero", "零步朝", 100, 120, listOf(
            milestone(100, 0.2, MilestoneKind.FOUNDING, "开国"),
            milestone(120, 0.3, MilestoneKind.FALL, "亡国"))), step = 0)
        assertTrue(zeroStep is VitalityResult.InsufficientData)
        val negativeStep = Contract.compare(listOf(profile("neg", "负步朝", 100, 120)), step = -3)
        assertTrue(negativeStep is VitalityResult.InsufficientData)
    }

    @Test
    fun `同输入两次推演确定性一致`() {
        val p = profile("det", "确定朝", 300, 320, listOf(
            milestone(300, 0.25, MilestoneKind.FOUNDING, "开国"),
            milestone(310, 0.75, MilestoneKind.ZENITH, "盛世"),
            milestone(320, 0.2, MilestoneKind.FALL, "亡国")))
        assertEquals(Contract.build(p), Contract.build(p))
        assertEquals(Contract.compare(listOf(p)), Contract.compare(listOf(p)))
    }

    @Test
    fun `锚点未覆盖端点落降级态并补接默认弧线`() {
        val degraded = Contract.build(profile("tails", "补接朝", 100, 140, listOf(
            milestone(108, 0.5, MilestoneKind.TURNING, "中段"),
            milestone(132, 0.4, MilestoneKind.DECLINE, "衰乱")))) as VitalityResult.Degraded
        assertTrue(degraded.series.first().year == 100)
        assertTrue(degraded.series.last().year == 140)
        assertTrue(degraded.reason.contains("默认弧线"))
        assertTrue(degraded.series.all { it.strength in 0.0..1.0 })
    }

    @Test
    fun `锚点齐备覆盖端点落成曲线态`() {
        val curved = Contract.build(profile("full", "全程朝", 100, 120, listOf(
            milestone(100, 0.3, MilestoneKind.FOUNDING, "开国"),
            milestone(110, 0.7, MilestoneKind.ZENITH, "盛世"),
            milestone(120, 0.25, MilestoneKind.FALL, "亡国")))) as VitalityResult.Curved
        assertEquals(1, curved.regimes.size)
        assertTrue(curved.regimes.first().crossings.isEmpty())
    }

    @Test
    fun `同年重复里程碑拒绝入表`() {
        val outcome = Contract.build(profile("dup", "重复朝", 100, 120, listOf(
            milestone(110, 0.4, MilestoneKind.TURNING, "转折甲"),
            milestone(110, 0.6, MilestoneKind.ZENITH, "转折乙"))))
        assertTrue(outcome is VitalityResult.InsufficientData)
        assertTrue((outcome as VitalityResult.InsufficientData).reason.contains("同年"))
    }

    @Test
    fun `空画像表并立对照落数据不足`() {
        val outcome = Contract.compare(emptyList())
        assertTrue(outcome is VitalityResult.InsufficientData)
        assertTrue((outcome as VitalityResult.InsufficientData).reason.isNotBlank())
    }
}
