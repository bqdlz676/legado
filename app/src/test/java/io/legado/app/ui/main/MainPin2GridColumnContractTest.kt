package io.legado.app.ui.main

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB221 · 书架网格列数自适应解析器回归 pin 契约测试（决策表钉既有行为；纯 JVM，
 * 只用 org.junit，不引 Android / Compose 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义（W22），只把 [GridColumnResolver] /
 * [GridColumnState] 既有公开入口尚未被 [GridColumnResolverTest] 按行号钉死的
 * 分支逐条补钉：每条断言注释标注被 pin 的源码文件与行号；阈值沿用既有实现，不新增口径。
 *
 * 〔与既有测试分工〕两 / 三 / 四列主路径、上下限夹取、卡宽反算、四类拒绝、幂等、
 * 极端屏宽、阈值常量、空序列与末事件胜出已由 [GridColumnResolverTest] 覆盖；本件只补：
 * 校验闸序前置（屏宽 → 卡宽 → 间距 → 区间）、min==max 闭合区间放行、拒绝明细留痕、
 * 序列末条拒绝胜出、整宽刚好占满的取整边界。
 */
class MainPin2GridColumnContractTest {

    private fun request(
        screenWidth: Double = 360.0,
        targetCardWidth: Double = 100.0,
        spacing: Double = 12.0,
        minColumns: Int = 1,
        maxColumns: Int = 5,
    ) = GridColumnRequest(
        screenWidth = screenWidth,
        targetCardWidth = targetCardWidth,
        spacing = spacing,
        minColumns = minColumns,
        maxColumns = maxColumns,
    )

    private fun rejected(
        state: GridColumnState,
        reason: GridColumnRejectReason,
    ): GridColumnState.Rejected {
        assertTrue("应被拒绝：$state", state is GridColumnState.Rejected)
        val rejected = state as GridColumnState.Rejected
        assertEquals(reason, rejected.reason)
        return rejected
    }

    // ---- 校验闸序：屏宽最先 ----

    /** 屏宽非正闸最先：卡宽 / 间距 / 区间同时非法时仍落屏宽拒绝，拒绝原因确定可复现。 */
    @Test
    fun pin_validationOrderScreenWidthFirst() {
        // GridColumnResolver.kt:83-88 屏宽 <= 0 落 SCREEN_WIDTH_NOT_POSITIVE（闸序第一）
        val state = GridColumnResolver.resolve(
            request(screenWidth = 0.0, targetCardWidth = 0.0, spacing = -1.0, minColumns = 3, maxColumns = 2),
        )
        val rejected = rejected(state, GridColumnRejectReason.SCREEN_WIDTH_NOT_POSITIVE)
        assertEquals(0.0, rejected.request.screenWidth, 1e-9)
    }

    // ---- 校验闸序：目标卡宽次之 ----

    /** 屏宽合法而卡宽非正，即使间距为负、区间非法，仍落目标卡宽拒绝。 */
    @Test
    fun pin_validationOrderTargetCardWidthSecond() {
        // GridColumnResolver.kt:89-93 目标卡宽 <= 0 落 TARGET_CARD_WIDTH_NOT_POSITIVE（闸序第二）
        val state = GridColumnResolver.resolve(
            request(screenWidth = 360.0, targetCardWidth = 0.0, spacing = -1.0, minColumns = 3, maxColumns = 2),
        )
        rejected(state, GridColumnRejectReason.TARGET_CARD_WIDTH_NOT_POSITIVE)
    }

    // ---- 校验闸序：间距第三 ----

    /** 屏宽 / 卡宽合法而间距为负，即使区间非法，仍落负间距拒绝。 */
    @Test
    fun pin_validationOrderSpacingThird() {
        // GridColumnResolver.kt:94-98 间距 < 0 落 NEGATIVE_SPACING（闸序第三）
        val state = GridColumnResolver.resolve(
            request(screenWidth = 360.0, targetCardWidth = 100.0, spacing = -1.0, minColumns = 3, maxColumns = 2),
        )
        rejected(state, GridColumnRejectReason.NEGATIVE_SPACING)
    }

    // ---- min == max 闭合区间放行 ----

    /** 区间闸只拒下限 ≤ 0 或下限 > 上限；下限等于上限的闭合区间合法，原算列数落已定列。 */
    @Test
    fun pin_minEqualsMaxRangeAccepted() {
        // GridColumnResolver.kt:99-104 区间非法闸不拦 min==max；:38-44 落在区间内落 Resolved
        val state = GridColumnResolver.resolve(
            request(screenWidth = 250.0, targetCardWidth = 90.0, spacing = 12.0, minColumns = 2, maxColumns = 2),
        )
        assertTrue(state is GridColumnState.Resolved)
        val resolved = state as GridColumnState.Resolved
        assertEquals(2, resolved.columns)
        assertEquals(119.0, resolved.actualCardWidth, 1e-9)
        assertEquals(29.0, resolved.cardWidthDelta, 1e-9)
    }

    // ---- 拒绝明细与原始输入留痕 ----

    /** 拒绝态携带非空人读明细与被拒原始请求快照，非法原值原样保留，不补默认列数。 */
    @Test
    fun pin_rejectedDetailCarriesInvalidRequest() {
        // GridColumnState.kt:175-179 Rejected(reason, detail, request)；
        // GridColumnResolver.kt:122-130 明细含非法入参原值，request 原样回传
        val state = GridColumnResolver.resolve(request(screenWidth = -40.0))
        val rejected = rejected(state, GridColumnRejectReason.SCREEN_WIDTH_NOT_POSITIVE)
        assertTrue(rejected.detail.isNotEmpty())
        assertEquals(-40.0, rejected.request.screenWidth, 1e-9)
        assertEquals(100.0, rejected.request.targetCardWidth, 1e-9)
    }

    // ---- 序列归约末条拒绝胜出 ----

    /** 先接受后拒绝的事件序列，末条拒绝结论原样胜出，不被前一条接受态覆盖。 */
    @Test
    fun pin_resolveAllRejectedLastEventWins() {
        // GridColumnResolver.kt:69-77 resolveAll 顺序映射，末事件结论胜出；拒绝态同样回传
        val valid = request(screenWidth = 360.0)
        val invalid = request(screenWidth = 0.0)
        val outcome = GridColumnResolver.resolveAll(
            listOf(GridColumnEvent.Resolve(valid), GridColumnEvent.Resolve(invalid)),
        )
        assertTrue(outcome is GridColumnState.Rejected)
        assertEquals(
            GridColumnRejectReason.SCREEN_WIDTH_NOT_POSITIVE,
            (outcome as GridColumnState.Rejected).reason,
        )
    }

    // ---- 整宽刚好占满的取整边界 ----

    /** n 张目标宽卡加 n−1 个间距刚好占满屏宽时，向下取整为 n，不进位；补偿量为 0。 */
    @Test
    fun pin_rawCountExactFitFloorBoundary() {
        // GridColumnResolver.kt:109-113 原算列数 floor((屏宽+间距)/(目标卡宽+间距))；
        // 2×100 + 1×12 = 212，(212+12)/(100+12) = 2.0 → 2 列，等值不进位
        val state = GridColumnResolver.resolve(
            request(screenWidth = 212.0, targetCardWidth = 100.0, spacing = 12.0),
        )
        assertTrue(state is GridColumnState.Resolved)
        val resolved = state as GridColumnState.Resolved
        assertEquals(2, resolved.columns)
        assertEquals(100.0, resolved.actualCardWidth, 1e-9)
        assertEquals(0.0, resolved.cardWidthDelta, 1e-9)
    }
}
