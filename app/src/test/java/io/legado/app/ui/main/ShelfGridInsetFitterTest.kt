package io.legado.app.ui.main

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架网格间距与安全区适配归约器单测（纯 JVM，只用 org.junit，不触 Android / Compose 运行时）。
 *
 * 覆盖口径：三档尺寸类主路径、安全区单侧 / 双侧求交、超界按比例收缩、收缩后边距为负
 * 拒绝、六类主拒绝分支（屏宽非正 / 列数 0 或超上限 / 安全区超宽 / 间距非正 / 收缩负边距 /
 * 档位不匹配）加两条非负闸、同输入幂等、结果确定不依赖调用序、行距兜底沿用列距、
 * 原始输入原样保留、集中阈值常量锚值、事件序列空序列与末事件胜出。
 */
class ShelfGridInsetFitterTest {

    private fun request(
        screenWidth: Double = 360.0,
        sizeClass: SizeClass = SizeClass.COMPACT,
        columns: Int = 3,
        baseMargin: Double = 12.0,
        baseSpacing: Double = 12.0,
        insets: SafeAreaInsets = SafeAreaInsets.ZERO,
    ) = ShelfGridInsetRequest(
        screenWidth = screenWidth,
        sizeClass = sizeClass,
        columns = columns,
        baseMargin = baseMargin,
        baseSpacing = baseSpacing,
        insets = insets,
    )

    private fun fitted(state: ShelfGridInsetState): ShelfGridInsetState.Fitted {
        assertTrue("应已适配：$state", state is ShelfGridInsetState.Fitted)
        return state as ShelfGridInsetState.Fitted
    }

    private fun rejected(
        state: ShelfGridInsetState,
        reason: ShelfGridInsetRejectReason,
    ): ShelfGridInsetState.Rejected {
        assertTrue("应被拒绝：$state", state is ShelfGridInsetState.Rejected)
        val rejected = state as ShelfGridInsetState.Rejected
        assertEquals(reason, rejected.reason)
        return rejected
    }

    // ─────────────────────────── 主路径：三档尺寸类 ───────────────────────────

    @Test
    fun `compact three columns baseline fits spec margins`() {
        val state = fitted(ShelfGridInsetFitter.fit(request()))

        assertEquals(12.0, state.leftMargin, 1e-9)
        assertEquals(12.0, state.rightMargin, 1e-9)
        assertEquals(12.0, state.columnGap, 1e-9)
        assertEquals(12.0, state.rowGap, 1e-9)
        assertEquals(336.0, state.contentWidth, 1e-9)
        assertEquals(3, state.columns)
        assertEquals(SizeClass.COMPACT, state.sizeClass)
    }

    @Test
    fun `medium four columns fit wider screen`() {
        val state = fitted(
            ShelfGridInsetFitter.fit(
                request(screenWidth = 600.0, sizeClass = SizeClass.MEDIUM, columns = 4),
            ),
        )

        assertEquals(12.0, state.leftMargin, 1e-9)
        assertEquals(12.0, state.rightMargin, 1e-9)
        // 内容宽 = 600 − 2×12 = 576；列间总量 3×12 = 36。
        assertEquals(576.0, state.contentWidth, 1e-9)
    }

    @Test
    fun `expanded five columns fit wide screen`() {
        val state = fitted(
            ShelfGridInsetFitter.fit(
                request(screenWidth = 900.0, sizeClass = SizeClass.EXPANDED, columns = 5),
            ),
        )

        assertEquals(12.0, state.leftMargin, 1e-9)
        assertEquals(12.0, state.rightMargin, 1e-9)
        assertEquals(876.0, state.contentWidth, 1e-9)
    }

    // ─────────────────────────── 安全区求交 ───────────────────────────

    @Test
    fun `inset larger than base margin raises that side margin`() {
        val state = fitted(
            ShelfGridInsetFitter.fit(
                request(insets = SafeAreaInsets(left = 24.0, right = 0.0, 0.0, 0.0)),
            ),
        )

        assertEquals(24.0, state.leftMargin, 1e-9)
        assertEquals(12.0, state.rightMargin, 1e-9)
        // 内容宽 = 360 − 24 − 12 = 324。
        assertEquals(324.0, state.contentWidth, 1e-9)
    }

    @Test
    fun `symmetric safe insets raise both side margins`() {
        val state = fitted(
            ShelfGridInsetFitter.fit(
                request(insets = SafeAreaInsets(left = 20.0, right = 20.0, 0.0, 0.0)),
            ),
        )

        assertEquals(20.0, state.leftMargin, 1e-9)
        assertEquals(20.0, state.rightMargin, 1e-9)
        assertEquals(320.0, state.contentWidth, 1e-9)
    }

    // ─────────────────────────── 超界收缩 ───────────────────────────

    @Test
    fun `over budget margins shrink proportionally without going negative`() {
        // 屏宽 80、三列、列间总量 24；边距余量 56，双侧原始边距 80 按比例收缩到 28 / 28。
        val state = fitted(
            ShelfGridInsetFitter.fit(
                request(screenWidth = 80.0, baseMargin = 40.0),
            ),
        )

        assertEquals(28.0, state.leftMargin, 1e-9)
        assertEquals(28.0, state.rightMargin, 1e-9)
        assertEquals(24.0, state.contentWidth, 1e-9)
        assertTrue("收缩后边距不得为负：${state.leftMargin}", state.leftMargin >= 0.0)
        assertTrue("收缩后边距不得为负：${state.rightMargin}", state.rightMargin >= 0.0)
    }

    @Test
    fun `insets and gaps exhaust width reject shrunk negative margin`() {
        val state = rejected(
            ShelfGridInsetFitter.fit(
                request(
                    screenWidth = 100.0,
                    sizeClass = SizeClass.MEDIUM,
                    columns = 3,
                    insets = SafeAreaInsets(left = 60.0, right = 30.0, 0.0, 0.0),
                ),
            ),
            ShelfGridInsetRejectReason.SHRUNK_MARGIN_NEGATIVE,
        )
        assertEquals(100.0, state.request.screenWidth, 1e-9)
    }

    // ─────────────────────────── 幂等 / 确定序 ───────────────────────────

    @Test
    fun `same input fitted twice idempotent field by field`() {
        val req = request(screenWidth = 420.0, insets = SafeAreaInsets(16.0, 8.0, 0.0, 0.0))
        val first = ShelfGridInsetFitter.fit(req)
        val second = ShelfGridInsetFitter.fit(req)

        assertEquals(first, second)
    }

    @Test
    fun `results deterministic regardless of call order`() {
        val first = request(screenWidth = 390.0, baseMargin = 16.0)
        val second = request(
            screenWidth = 480.0,
            sizeClass = SizeClass.MEDIUM,
            columns = 4,
            insets = SafeAreaInsets(12.0, 12.0, 0.0, 0.0),
        )

        val forward = listOf(ShelfGridInsetFitter.fit(first), ShelfGridInsetFitter.fit(second))
        val backward = listOf(ShelfGridInsetFitter.fit(second), ShelfGridInsetFitter.fit(first))

        assertEquals(forward[1], backward[0])
        assertEquals(forward[0], backward[1])
    }

    // ─────────────────────────── 行距兜底 / 常量锚值 ───────────────────────────

    @Test
    fun `row gap follows column gap per fallback`() {
        val state = fitted(ShelfGridInsetFitter.fit(request(baseSpacing = 10.0)))

        assertEquals(10.0, state.columnGap, 1e-9)
        assertEquals(10.0, state.rowGap, 1e-9)
    }

    @Test
    fun `threshold constants anchor spec fallback values`() {
        assertEquals(12.0, ShelfGridInsetThresholds.DEFAULT_BASE_MARGIN, 1e-9)
        assertEquals(12.0, ShelfGridInsetThresholds.DEFAULT_BASE_SPACING, 1e-9)
        assertEquals(8, ShelfGridInsetThresholds.MAX_COLUMNS)
        assertEquals(1..4, SizeClass.COMPACT.columnRange)
        assertEquals(3..6, SizeClass.MEDIUM.columnRange)
        assertEquals(4..8, SizeClass.EXPANDED.columnRange)
    }

    // ─────────────────────────── 拒绝分支：六类主态 ───────────────────────────

    @Test
    fun `non positive screen width rejected`() {
        val state = rejected(
            ShelfGridInsetFitter.fit(request(screenWidth = 0.0)),
            ShelfGridInsetRejectReason.SCREEN_WIDTH_NOT_POSITIVE,
        )
        assertEquals(0.0, state.request.screenWidth, 1e-9)
    }

    @Test
    fun `zero columns rejected`() {
        val state = rejected(
            ShelfGridInsetFitter.fit(request(columns = 0)),
            ShelfGridInsetRejectReason.COLUMN_COUNT_INVALID,
        )
        assertEquals(0, state.request.columns)
    }

    @Test
    fun `columns over upper limit rejected`() {
        val state = rejected(
            ShelfGridInsetFitter.fit(
                request(sizeClass = SizeClass.EXPANDED, columns = 9),
            ),
            ShelfGridInsetRejectReason.COLUMN_COUNT_INVALID,
        )
        assertEquals(9, state.request.columns)
    }

    @Test
    fun `safe inset wider than screen rejected`() {
        val state = rejected(
            ShelfGridInsetFitter.fit(
                request(
                    screenWidth = 100.0,
                    sizeClass = SizeClass.MEDIUM,
                    columns = 3,
                    insets = SafeAreaInsets(left = 60.0, right = 50.0, 0.0, 0.0),
                ),
            ),
            ShelfGridInsetRejectReason.SAFE_AREA_INSET_TOO_LARGE,
        )
        assertEquals(100.0, state.request.screenWidth, 1e-9)
    }

    @Test
    fun `non positive base spacing rejected`() {
        val state = rejected(
            ShelfGridInsetFitter.fit(request(baseSpacing = 0.0)),
            ShelfGridInsetRejectReason.BASE_SPACING_NOT_POSITIVE,
        )
        assertEquals(0.0, state.request.baseSpacing, 1e-9)
    }

    @Test
    fun `compact over four columns mismatch rejected`() {
        val state = rejected(
            ShelfGridInsetFitter.fit(request(sizeClass = SizeClass.COMPACT, columns = 5)),
            ShelfGridInsetRejectReason.SIZE_CLASS_COLUMN_MISMATCH,
        )
        assertEquals(SizeClass.COMPACT, state.request.sizeClass)
        assertEquals(5, state.request.columns)
    }

    @Test
    fun `medium under three columns mismatch rejected`() {
        val state = rejected(
            ShelfGridInsetFitter.fit(request(sizeClass = SizeClass.MEDIUM, columns = 2)),
            ShelfGridInsetRejectReason.SIZE_CLASS_COLUMN_MISMATCH,
        )
        assertEquals(SizeClass.MEDIUM, state.request.sizeClass)
        assertEquals(2, state.request.columns)
    }

    // ─────────────────────────── 拒绝分支：两条非负闸 ───────────────────────────

    @Test
    fun `negative safe inset rejected`() {
        val state = rejected(
            ShelfGridInsetFitter.fit(
                request(insets = SafeAreaInsets(left = -4.0, right = 0.0, 0.0, 0.0)),
            ),
            ShelfGridInsetRejectReason.NEGATIVE_SAFE_AREA_INSET,
        )
        assertEquals(-4.0, state.request.insets.left, 1e-9)
    }

    @Test
    fun `negative base margin rejected`() {
        val state = rejected(
            ShelfGridInsetFitter.fit(request(baseMargin = -2.0)),
            ShelfGridInsetRejectReason.NEGATIVE_BASE_MARGIN,
        )
        assertEquals(-2.0, state.request.baseMargin, 1e-9)
    }

    // ─────────────────────────── 输入留痕 / 事件归约 ───────────────────────────

    @Test
    fun `rejected state carries original request unchanged`() {
        val req = request(screenWidth = 360.0, columns = 0)
        val state = rejected(
            ShelfGridInsetFitter.fit(req),
            ShelfGridInsetRejectReason.COLUMN_COUNT_INVALID,
        )
        assertEquals(req, state.request)
    }

    @Test
    fun `empty event sequence returns null and last event wins`() {
        assertNull(ShelfGridInsetFitter.fitAll(emptyList()))

        val first = request(screenWidth = 300.0)
        val second = request(
            screenWidth = 480.0,
            sizeClass = SizeClass.MEDIUM,
            columns = 4,
        )
        val outcome = ShelfGridInsetFitter.fitAll(
            listOf(ShelfGridInsetEvent.Fit(first), ShelfGridInsetEvent.Fit(second)),
        )

        val state = fitted(outcome!!)
        assertEquals(4, state.columns)
        assertEquals(second, state.request)
    }
}
