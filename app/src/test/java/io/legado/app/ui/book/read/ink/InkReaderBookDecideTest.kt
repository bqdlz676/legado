package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读页宿主纯裁决单测（W78，离线 JVM，不触 Android / Compose / ReadBook / 控制器）。
 *
 * 覆盖 [InkReaderBookDecide] 四类裁决：
 *  1. 回调覆盖路由（动作 / 候选 / 兜底：宿主接管 vs 缺省默认通路）；
 *  2. 动作码分类（已知码逐条落目标页；未知 / 0 / 负数 / 极大码落 Unsupported 兜底不抛）；
 *  3. 候选列表循环（首项上一个、末项下一个、单元素、空列表；越界下标先夹取）；
 *  4. 安全区可空链（全 null / 部分 null / 全有值；0 / 负 / 超大值的夹取口径）。
 */
class InkReaderBookDecideTest {

    // ── 1. 回调覆盖路由 ──────────────────────────────────────────────────

    @Test
    fun `动作回调 宿主传入走宿主 未传入走分发器缺省`() {
        assertEquals(
            InkReaderBookDecide.ActionRoute.HostHandler,
            InkReaderBookDecide.routeAction(hasHostHandler = true),
        )
        assertEquals(
            InkReaderBookDecide.ActionRoute.DefaultDispatcher,
            InkReaderBookDecide.routeAction(hasHostHandler = false),
        )
    }

    @Test
    fun `候选回调 宿主传入走宿主 未传入走控制器切换缺省`() {
        assertEquals(
            InkReaderBookDecide.CandidateRoute.HostHandler,
            InkReaderBookDecide.routeCandidate(hasHostHandler = true),
        )
        assertEquals(
            InkReaderBookDecide.CandidateRoute.ControllerSwitch,
            InkReaderBookDecide.routeCandidate(hasHostHandler = false),
        )
    }

    @Test
    fun `兜底入口 宿主传入走宿主 未传入走空操作缺省`() {
        assertEquals(
            InkReaderBookDecide.FallbackRoute.HostHandler,
            InkReaderBookDecide.routeFallback(hasHostHandler = true),
        )
        assertEquals(
            InkReaderBookDecide.FallbackRoute.Noop,
            InkReaderBookDecide.routeFallback(hasHostHandler = false),
        )
    }

    // ── 2. 动作码分类 ────────────────────────────────────────────────────

    @Test
    fun `已知动作码逐条落到对应目标页`() {
        assertEquals(
            InkReaderBookDecide.ActionTarget.Map,
            InkReaderBookDecide.classifyActionCode(InkReaderBookDecide.ACTION_CODE_MAP),
        )
        assertEquals(
            InkReaderBookDecide.ActionTarget.Person,
            InkReaderBookDecide.classifyActionCode(InkReaderBookDecide.ACTION_CODE_PERSON),
        )
        assertEquals(
            InkReaderBookDecide.ActionTarget.Era,
            InkReaderBookDecide.classifyActionCode(InkReaderBookDecide.ACTION_CODE_ERA),
        )
        assertEquals(
            InkReaderBookDecide.ActionTarget.Relation,
            InkReaderBookDecide.classifyActionCode(InkReaderBookDecide.ACTION_CODE_RELATION),
        )
    }

    @Test
    fun `未知码 0 负数 极大码 边界值一律落 Unsupported 兜底不抛`() {
        val fallback = InkReaderBookDecide.ActionTarget.Unsupported
        assertEquals(fallback, InkReaderBookDecide.classifyActionCode(0))
        assertEquals(fallback, InkReaderBookDecide.classifyActionCode(-1))
        assertEquals(fallback, InkReaderBookDecide.classifyActionCode(-999999))
        assertEquals(fallback, InkReaderBookDecide.classifyActionCode(5))
        assertEquals(fallback, InkReaderBookDecide.classifyActionCode(999999))
        assertEquals(fallback, InkReaderBookDecide.classifyActionCode(Int.MAX_VALUE))
        assertEquals(fallback, InkReaderBookDecide.classifyActionCode(Int.MIN_VALUE))
    }

    // ── 3. 候选列表循环 ──────────────────────────────────────────────────

    @Test
    fun `首项上一个 阻断在首项 不回绕到尾`() {
        val result = InkReaderBookDecide.cycleCandidate(
            currentIndex = 0,
            size = 3,
            direction = InkReaderBookDecide.CandidateDirection.Prev,
        )
        assertEquals(0, result.index)
        assertTrue(result.atBoundary)
    }

    @Test
    fun `末项下一个 阻断在末项 不回绕到头`() {
        val result = InkReaderBookDecide.cycleCandidate(
            currentIndex = 2,
            size = 3,
            direction = InkReaderBookDecide.CandidateDirection.Next,
        )
        assertEquals(2, result.index)
        assertTrue(result.atBoundary)
    }

    @Test
    fun `单元素列表 上下都留在唯一下标 边界阻断`() {
        val prev = InkReaderBookDecide.cycleCandidate(
            currentIndex = 0,
            size = 1,
            direction = InkReaderBookDecide.CandidateDirection.Prev,
        )
        val next = InkReaderBookDecide.cycleCandidate(
            currentIndex = 0,
            size = 1,
            direction = InkReaderBookDecide.CandidateDirection.Next,
        )
        assertEquals(0, prev.index)
        assertTrue(prev.atBoundary)
        assertEquals(0, next.index)
        assertTrue(next.atBoundary)
    }

    @Test
    fun `空列表 返回非法下标 边界阻断`() {
        val prev = InkReaderBookDecide.cycleCandidate(
            currentIndex = 0,
            size = 0,
            direction = InkReaderBookDecide.CandidateDirection.Prev,
        )
        val next = InkReaderBookDecide.cycleCandidate(
            currentIndex = 0,
            size = 0,
            direction = InkReaderBookDecide.CandidateDirection.Next,
        )
        assertEquals(InkReaderBookDecide.INVALID_INDEX, prev.index)
        assertTrue(prev.atBoundary)
        assertEquals(InkReaderBookDecide.INVALID_INDEX, next.index)
        assertTrue(next.atBoundary)
    }

    @Test
    fun `中间项切换 不触边界 下标按方向步进`() {
        val prev = InkReaderBookDecide.cycleCandidate(
            currentIndex = 2,
            size = 3,
            direction = InkReaderBookDecide.CandidateDirection.Prev,
        )
        val next = InkReaderBookDecide.cycleCandidate(
            currentIndex = 1,
            size = 3,
            direction = InkReaderBookDecide.CandidateDirection.Next,
        )
        assertEquals(1, prev.index)
        assertFalse(prev.atBoundary)
        assertEquals(2, next.index)
        assertFalse(next.atBoundary)
    }

    @Test
    fun `越界下标先夹取到合法区间 再裁决`() {
        val high = InkReaderBookDecide.cycleCandidate(
            currentIndex = 9,
            size = 3,
            direction = InkReaderBookDecide.CandidateDirection.Next,
        )
        val low = InkReaderBookDecide.cycleCandidate(
            currentIndex = -5,
            size = 3,
            direction = InkReaderBookDecide.CandidateDirection.Prev,
        )
        assertEquals(2, high.index)
        assertTrue(high.atBoundary)
        assertEquals(0, low.index)
        assertTrue(low.atBoundary)
    }

    // ── 4. 安全区可空链 ───────────────────────────────────────────────────

    @Test
    fun `两路 inset 全 null 四路兜底落 0`() {
        val result = InkReaderBookDecide.resolveSafeInsets(
            systemBars = null,
            cutout = null,
            density = 2f,
        )
        assertEquals(0f, result.topDp, 0.0001f)
        assertEquals(0f, result.bottomDp, 0.0001f)
    }

    @Test
    fun `部分 null 缺失轴向落 0 有值轴向取该路`() {
        val result = InkReaderBookDecide.resolveSafeInsets(
            systemBars = InkReaderBookDecide.NullableInsets(top = 10, bottom = 20),
            cutout = null,
            density = 2f,
        )
        // 顶 = max(10, cutout 缺省 0) = 10px → 5dp；底 = max(20, 0) = 20px → 10dp。
        assertEquals(5f, result.topDp, 0.0001f)
        assertEquals(10f, result.bottomDp, 0.0001f)
    }

    @Test
    fun `全有值 顶底分别取两路 max 再除以 density`() {
        val result = InkReaderBookDecide.resolveSafeInsets(
            systemBars = InkReaderBookDecide.NullableInsets(top = 10, bottom = 20),
            cutout = InkReaderBookDecide.NullableInsets(top = 30, bottom = 5),
            density = 2f,
        )
        // 顶 = max(10, 30) = 30px → 15dp；底 = max(20, 5) = 20px → 10dp。
        assertEquals(15f, result.topDp, 0.0001f)
        assertEquals(10f, result.bottomDp, 0.0001f)
    }

    @Test
    fun `安全区 0 值 结果为 0`() {
        val result = InkReaderBookDecide.resolveSafeInsets(
            systemBars = InkReaderBookDecide.NullableInsets(top = 0, bottom = 0),
            cutout = InkReaderBookDecide.NullableInsets(top = 0, bottom = 0),
            density = 2f,
        )
        assertEquals(0f, result.topDp, 0.0001f)
        assertEquals(0f, result.bottomDp, 0.0001f)
    }

    @Test
    fun `负值 inset 先夹 0 不产负边距`() {
        val result = InkReaderBookDecide.resolveSafeInsets(
            systemBars = InkReaderBookDecide.NullableInsets(top = -50, bottom = -30),
            cutout = InkReaderBookDecide.NullableInsets(top = -10, bottom = -20),
            density = 2f,
        )
        assertEquals(0f, result.topDp, 0.0001f)
        assertEquals(0f, result.bottomDp, 0.0001f)
    }

    @Test
    fun `超大 inset 不设上钳位 结果有限非负 按 px 除以 density`() {
        val result = InkReaderBookDecide.resolveSafeInsets(
            systemBars = InkReaderBookDecide.NullableInsets(top = 100000, bottom = 0),
            cutout = InkReaderBookDecide.NullableInsets(top = 0, bottom = 0),
            density = 2.5f,
        )
        assertEquals(40000f, result.topDp, 0.0001f)
        assertTrue(result.topDp.isFinite())
        assertTrue(result.topDp >= 0f)
        assertEquals(0f, result.bottomDp, 0.0001f)
    }

    @Test
    fun `density 非正 两路兜底落 0f 不除零`() {
        val zeroDensity = InkReaderBookDecide.resolveSafeInsets(
            systemBars = InkReaderBookDecide.NullableInsets(top = 100, bottom = 100),
            cutout = InkReaderBookDecide.NullableInsets(top = 100, bottom = 100),
            density = 0f,
        )
        assertEquals(0f, zeroDensity.topDp, 0.0001f)
        assertEquals(0f, zeroDensity.bottomDp, 0.0001f)

        val negativeDensity = InkReaderBookDecide.resolveSafeInsets(
            systemBars = InkReaderBookDecide.NullableInsets(top = 100, bottom = 100),
            cutout = InkReaderBookDecide.NullableInsets(top = 100, bottom = 100),
            density = -1f,
        )
        assertEquals(0f, negativeDensity.topDp, 0.0001f)
        assertEquals(0f, negativeDensity.bottomDp, 0.0001f)
    }
}
