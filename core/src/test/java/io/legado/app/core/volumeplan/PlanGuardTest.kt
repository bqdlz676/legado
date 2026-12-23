// PlanGuardTest：覆盖 validate 三条件（首卷起 0、衔接无空洞无重叠、末卷覆盖末章）及空表边界。
package io.legado.app.core.volumeplan

import io.legado.app.core.volumeplan.measure.ChapterMetric
import io.legado.app.core.volumeplan.plan.BalancedPlanner
import io.legado.app.core.volumeplan.plan.PlanGuard
import io.legado.app.core.volumeplan.plan.VolumeRange
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanGuardTest {

    private fun metrics(size: Int): List<ChapterMetric> {
        val m = ArrayList<ChapterMetric>()
        for (i in 0 until size) m.add(ChapterMetric(i, "章$i", 1))
        return m
    }

    @Test
    fun validate_acceptsChainedRanges() {
        val ranges = listOf(VolumeRange(0, 1, 2), VolumeRange(2, 3, 2))
        assertTrue(PlanGuard.validate(ranges, metrics(4)))
    }

    @Test
    fun validate_rejectsWhenFirstDoesNotStartAtZero() {
        val ranges = listOf(VolumeRange(1, 1, 1), VolumeRange(2, 3, 2))
        assertFalse(PlanGuard.validate(ranges, metrics(4))) // 首卷必须从第 0 章起
    }

    @Test
    fun validate_rejectsHole() {
        val ranges = listOf(VolumeRange(0, 0, 1), VolumeRange(2, 3, 2))
        assertFalse(PlanGuard.validate(ranges, metrics(4))) // 缺第 1 章，存在空洞
    }

    @Test
    fun validate_rejectsOverlap() {
        val ranges = listOf(VolumeRange(0, 2, 3), VolumeRange(2, 3, 2))
        assertFalse(PlanGuard.validate(ranges, metrics(4))) // 第 2 章被两卷重叠
    }

    @Test
    fun validate_rejectsWhenLastDoesNotCoverEnd() {
        val ranges = listOf(VolumeRange(0, 1, 2), VolumeRange(2, 2, 1))
        assertFalse(PlanGuard.validate(ranges, metrics(4))) // 末卷未覆盖到最后一章
    }

    @Test
    fun validate_rejectsReversedRange() {
        val ranges = listOf(VolumeRange(3, 0, 4))
        assertFalse(PlanGuard.validate(ranges, metrics(4))) // 闭区间首章不得大于末章
    }

    @Test
    fun validate_emptyCases() {
        assertFalse(PlanGuard.validate(emptyList(), metrics(4))) // 非空度量配空区间非法
        assertTrue(PlanGuard.validate(emptyList(), emptyList())) // 空度量配空区间合法
        assertFalse(PlanGuard.validate(listOf(VolumeRange(0, 0, 1)), emptyList())) // 空度量配非空区间非法
    }

    @Test
    fun validate_singleChapter() {
        assertTrue(PlanGuard.validate(listOf(VolumeRange(0, 0, 1)), metrics(1)))
    }

    @Test
    fun validate_threeRangesChain() {
        val ranges = listOf(VolumeRange(0, 0, 1), VolumeRange(1, 2, 2), VolumeRange(3, 3, 1))
        assertTrue(PlanGuard.validate(ranges, metrics(4)))
    }

    @Test
    fun validate_acceptsBalancedPlannerOutput() {
        val metrics = metrics(4)
        val ranges = BalancedPlanner.plan(metrics, 2)
        assertTrue(PlanGuard.validate(ranges, metrics)) // 规划产物必须通过守卫校验
    }
}
