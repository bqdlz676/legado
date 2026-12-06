package io.legado.app.core.emptystate.fallback

import io.legado.app.core.emptystate.EmptyState
import io.legado.app.core.emptystate.StateClassifier
import io.legado.app.core.emptystate.StateSignals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 兜底规划器 / 预算 / 分类优先级纯 JVM 校验（只用 org.junit）。
 * 断言回源生产件口径：动作组非空、就地恢复布尔、断网按缓存分流、预算去重截断与重复抑制、
 * 失败 > 加载 > 空 > 就绪的既有优先序。每条用例标注改坏哪条规则会让它红。
 */
class FallbackPlannerTest {

    private fun signals(
        loading: Boolean = false,
        hasNetwork: Boolean = true,
        hasCache: Boolean = false,
        hasQuery: Boolean = false,
        hitCount: Int = 0,
        candidateCount: Int = 0,
        parsedYear: Boolean = true,
        frameDurationMs: Int = 0,
        permissionGranted: Boolean = true,
        hasContent: Boolean = false,
    ) = StateSignals(
        loading = loading,
        hasNetwork = hasNetwork,
        hasCache = hasCache,
        hasQuery = hasQuery,
        hitCount = hitCount,
        candidateCount = candidateCount,
        parsedYear = parsedYear,
        frameDurationMs = frameDurationMs,
        permissionGranted = permissionGranted,
        hasContent = hasContent,
    )

    @Test
    fun `权限拒计划引导开权限且不可就地恢复`() {
        // 红点：权限拒被配成可就地恢复，或首选动作不是引导开权限，本用例红。
        val plan = FallbackPlanner.plan(EmptyState.PermissionDenied)
        assertEquals(FallbackAction.GuidePermission, plan.primary)
        assertFalse(plan.canRecoverInPlace)
    }

    @Test
    fun `断网无快照预缓存且不可就地恢复`() {
        // 红点：无快照仍被判可就地恢复，或首选动作不是预缓存，本用例红。
        val plan = FallbackPlanner.plan(EmptyState.NetworkDown, signals(hasCache = false))
        assertEquals(FallbackAction.PreCache, plan.primary)
        assertFalse(plan.canRecoverInPlace)
    }

    @Test
    fun `断网有快照最近快照且可就地恢复`() {
        // 红点：有快照却给预缓存，或快照不可就地展示，本用例红。
        val plan = FallbackPlanner.plan(EmptyState.NetworkDown, signals(hasCache = true))
        assertEquals(FallbackAction.RecentSnapshot, plan.primary)
        assertTrue(plan.canRecoverInPlace)
    }

    @Test
    fun `同名歧义展开候选且可就地恢复`() {
        val plan = FallbackPlanner.plan(EmptyState.DisambiguationFailed)
        assertEquals(FallbackAction.ExpandCandidates, plan.primary)
        assertTrue(plan.canRecoverInPlace)
    }

    @Test
    fun `年份缺失放宽筛选且不可就地恢复`() {
        // 红点：缺年份被标成可就地补全，本用例红。
        val plan = FallbackPlanner.plan(EmptyState.YearMissing)
        assertEquals(FallbackAction.RelaxFilter, plan.primary)
        assertFalse(plan.canRecoverInPlace)
    }

    @Test
    fun `掉帧降画质且可就地恢复`() {
        val plan = FallbackPlanner.plan(EmptyState.FrameDropped)
        assertEquals(FallbackAction.LowerQuality, plan.primary)
        assertTrue(plan.canRecoverInPlace)
    }

    @Test
    fun `加载中预缓存可就地恢复`() {
        val plan = FallbackPlanner.plan(EmptyState.Loading)
        assertEquals(FallbackAction.PreCache, plan.primary)
        assertTrue(plan.canRecoverInPlace)
    }

    @Test
    fun `无数据放宽筛选可就地恢复`() {
        val plan = FallbackPlanner.plan(EmptyState.NoData)
        assertEquals(FallbackAction.RelaxFilter, plan.primary)
        assertTrue(plan.canRecoverInPlace)
    }

    @Test
    fun `搜索无果放宽筛选可就地恢复`() {
        val plan = FallbackPlanner.plan(EmptyState.SearchNoResult)
        assertEquals(FallbackAction.RelaxFilter, plan.primary)
        assertTrue(plan.canRecoverInPlace)
    }

    @Test
    fun `就绪仍产出非空中性计划但不挂兜底`() {
        // 红点：就绪计划动作组为空，破坏非空不变量，本用例红。
        val plan = FallbackPlanner.plan(EmptyState.Ready)
        assertTrue(plan.actions.isNotEmpty())
        assertTrue(plan.canRecoverInPlace)
    }

    @Test
    fun `九态计划动作组全部非空`() {
        // 红点：任一态计划空组，兜底块会退化成空白屏，本用例红。
        EmptyState.values().forEach { state ->
            assertTrue(FallbackPlanner.plan(state, signals()).actions.isNotEmpty())
        }
    }

    @Test
    fun `空动作组构造计划被拒绝`() {
        // 红点：构造期不拦空组，本应抛错却落成空计划，本用例红。
        assertThrows(IllegalArgumentException::class.java) {
            FallbackPlan(actions = emptyList(), canRecoverInPlace = true)
        }
    }

    @Test
    fun `预算去重并截断到上限`() {
        // 红点：重复动作未去重，或超出上限未截断，本用例红。
        val budget = FallbackBudget(maxActions = 3, repeatAllowance = 1)
        val trimmed = budget.trim(
            listOf(
                FallbackAction.PreCache,
                FallbackAction.PreCache,
                FallbackAction.RelaxFilter,
                FallbackAction.ExpandCandidates,
                FallbackAction.LowerQuality,
            ),
        )
        assertEquals(listOf(FallbackAction.PreCache, FallbackAction.RelaxFilter, FallbackAction.ExpandCandidates), trimmed)
    }

    @Test
    fun `预算重复动作超额度被抑制`() {
        // 红点：同一动作出现两次仍放行，兜底键会反复弹出，本用例红。
        val budget = FallbackBudget(repeatAllowance = 1)
        assertFalse(budget.admits(FallbackAction.GuidePermission, listOf(FallbackAction.GuidePermission, FallbackAction.GuidePermission)))
        assertTrue(budget.admits(FallbackAction.GuidePermission, listOf(FallbackAction.GuidePermission)))
    }

    @Test
    fun `预算动作数在额度内外判定`() {
        val budget = FallbackBudget(maxActions = 3)
        assertTrue(budget.withinBudget(3))
        assertFalse(budget.withinBudget(4))
        assertFalse(budget.withinBudget(0))
    }

    @Test
    fun `预算非法值归一夹取`() {
        // 红点：负上限 / 负额度穿透到判定，本用例红。
        val normalized = FallbackBudget(maxActions = -2, repeatAllowance = -1).normalized()
        assertEquals(1, normalized.maxActions)
        assertEquals(0, normalized.repeatAllowance)
    }

    @Test
    fun `优先级权限拒先于断网`() {
        // 红点：断网盖过权限拒，硬阻塞被藏掉，本用例红。
        assertEquals(EmptyState.PermissionDenied, StateClassifier.classify(signals(permissionGranted = false, hasNetwork = false)))
    }

    @Test
    fun `优先级断网先于掉帧与歧义`() {
        assertEquals(EmptyState.NetworkDown, StateClassifier.classify(signals(hasNetwork = false, frameDurationMs = 60, candidateCount = 2)))
    }

    @Test
    fun `优先级加载先于空态`() {
        // 红点：回灌途中抢画空态文案，本用例红。
        assertEquals(EmptyState.Loading, StateClassifier.classify(signals(loading = true, hitCount = 0)))
    }

    @Test
    fun `优先级年份缺失先于搜索无果`() {
        assertEquals(EmptyState.YearMissing, StateClassifier.classify(signals(parsedYear = false, hasQuery = true, hitCount = 0)))
    }
}
