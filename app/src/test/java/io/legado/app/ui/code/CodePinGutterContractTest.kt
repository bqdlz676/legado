package io.legado.app.ui.code

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 落文 · 行号栏规划器决策表回归 pin（纯 JVM，零平台依赖）。
 *
 * 本批只钉既有行为，不引入新语义（W22）：阈值常量沿用既有实现，不新增口径；与既有
 * [CodeGutterPlannerTest] 的分工：既有件推演标记聚合 / 优先序 / 折行归属主路径行为，本件只钉
 * 配置常量现值、负上限配置拒绝、严格不等号边界、行序闸、位宽地板与位数现状、类型优先序 tuple，
 * 逐条回源 app/src/main/java/io/legado/app/ui/code/CodeGutterPlanner.kt 与 CodeGutterState.kt 行号。
 */
class CodePinGutterContractTest {
    private fun fail(message: String): Nothing = throw AssertionError(message)

    private fun row(line: Int, continuation: Boolean, wrapIndex: Int): GutterRow =
        GutterRow(logicalLine = line, isContinuation = continuation, wrapIndex = wrapIndex)

    private fun marker(line: Int, type: GutterMarkerType): GutterMarker =
        GutterMarker(lineNumber = line, type = type)

    private fun plainRows(totalLines: Int): List<GutterRow> =
        (1..totalLines).map { row(it, false, 0) }

    private fun asLaidOut(state: CodeGutterState): CodeGutterState.LaidOut =
        when (state) {
            is CodeGutterState.LaidOut -> state
            else -> fail("期望已布局，实际：$state")
        }

    private fun asNoMarkers(state: CodeGutterState): CodeGutterState.NoMarkers =
        when (state) {
            is CodeGutterState.NoMarkers -> state
            else -> fail("期望无标记态，实际：$state")
        }

    private fun asRejected(state: CodeGutterState): CodeGutterState.Rejected =
        when (state) {
            is CodeGutterState.Rejected -> state
            else -> fail("期望拒绝，实际：$state")
        }

    // ---------- 阈值常量现状（沿用既有实现，不新增口径） ----------

    @Test
    fun `default config pins three digits floor and one thousand twenty four markers`() {
        // 被 pin：CodeGutterState.kt:29 DEFAULT_MIN_GUTTER_DIGITS = 3（兜底：规格无条目，沿用既有实现，不新增口径）
        assertEquals(3, GutterConfig.DEFAULT_MIN_GUTTER_DIGITS)
        // 被 pin：CodeGutterState.kt:32 DEFAULT_MAX_MARKERS = 1_024（兜底：对齐 EditSafety.kt:9 量级）
        assertEquals(1_024, GutterConfig.DEFAULT_MAX_MARKERS)
        // 被 pin：CodeGutterState.kt:47-50 default 由上述两常量装配
        assertEquals(GutterConfig.DEFAULT_MIN_GUTTER_DIGITS, GutterConfig.default.minGutterDigits)
        assertEquals(GutterConfig.DEFAULT_MAX_MARKERS, GutterConfig.default.maxMarkers)
    }

    // ---------- 配置闸：既有件仅钉位宽 <1，本件钉负上限 ----------

    @Test
    fun `negative marker limit in config is rejected as invalid config`() {
        // 被 pin：CodeGutterPlanner.kt:93-98 maxMarkers < 0 落 INVALID_CONFIG（配置闸先于行数 / 标记校验）
        val badConfig = GutterConfig(minGutterDigits = 3, maxMarkers = -1)
        val state = CodeGutterPlanner.plan(1, plainRows(1), emptyList(), badConfig)

        val rejected = asRejected(state)
        assertEquals(GutterRejectReason.INVALID_CONFIG, rejected.reason)
    }

    // ---------- 严格不等号边界：恰达标记上限放行 ----------

    @Test
    fun `marker count equal to limit is accepted without silent drop`() {
        // 被 pin：CodeGutterPlanner.kt:49 判定为 markers.size > config.maxMarkers（严格大于，等于上限不拒绝）
        val config = GutterConfig(minGutterDigits = 3, maxMarkers = 2)
        val state = CodeGutterPlanner.plan(
            totalLines = 2,
            rows = plainRows(2),
            markers = listOf(
                marker(1, GutterMarkerType.HIT),
                marker(2, GutterMarkerType.BREAKPOINT),
            ),
            config = config,
        )

        val laidOut = asLaidOut(state)
        assertEquals(2, laidOut.markers.size)
    }

    // ---------- 行序闸：既有件未钉未按（行号, 折行序号）升序 ----------

    @Test
    fun `rows out of ascending order are rejected`() {
        // 被 pin：CodeGutterPlanner.kt:170-179 逻辑行号回退落 ILLEGAL_WRAP_INDEX，不静默重排
        val state = CodeGutterPlanner.plan(
            totalLines = 2,
            rows = listOf(row(2, false, 0), row(1, false, 0)),
            markers = emptyList(),
        )

        val rejected = asRejected(state)
        assertEquals(GutterRejectReason.ILLEGAL_WRAP_INDEX, rejected.reason)
        assertEquals(1, rejected.offendingLine)
    }

    // ---------- 位宽地板：minGutterDigits 与行数位数取较大值 ----------

    @Test
    fun `gutter digits floor honors configured minimum when line count is shorter`() {
        // 被 pin：CodeGutterPlanner.kt:249 gutterDigits = maxOf(config.minGutterDigits, lineDigits)
        val config = GutterConfig(minGutterDigits = 5, maxMarkers = 10)
        val state = CodeGutterPlanner.plan(
            totalLines = 3,
            rows = plainRows(3),
            markers = emptyList(),
            config = config,
        )

        val noMarkers = asNoMarkers(state)
        assertEquals(5, noMarkers.gutterDigits)
    }

    @Test
    fun `digits of pins one two two three across digit boundaries`() {
        // 被 pin：CodeGutterPlanner.kt:258-267 digitsOf 正整数十进制位数：1–9 一位、10–99 两位、100–999 三位
        assertEquals(1, CodeGutterPlanner.digitsOf(9))
        assertEquals(2, CodeGutterPlanner.digitsOf(10))
        assertEquals(2, CodeGutterPlanner.digitsOf(99))
        assertEquals(3, CodeGutterPlanner.digitsOf(100))
    }

    // ---------- 标记行号上界：恰等于总行数合法 ----------

    @Test
    fun `marker on last legal line is accepted`() {
        // 被 pin：CodeGutterPlanner.kt:198 判定为 lineNumber < 1 || lineNumber > totalLines（上界等于总行数不拒绝）
        val state = CodeGutterPlanner.plan(
            totalLines = 3,
            rows = plainRows(3),
            markers = listOf(marker(3, GutterMarkerType.BREAKPOINT)),
        )

        val laidOut = asLaidOut(state)
        assertEquals(GutterMarkerType.BREAKPOINT, laidOut.markers[3]?.type)
    }

    // ---------- 标记类型优先序 tuple 现状 ----------

    @Test
    fun `marker type rank pins error zero breakpoint one hit two`() {
        // 被 pin：CodeGutterState.kt:62 ERROR rank=0；:65 BREAKPOINT rank=1；:68 HIT rank=2（rank 越小越优先）
        assertEquals(0, GutterMarkerType.ERROR.rank)
        assertEquals(1, GutterMarkerType.BREAKPOINT.rank)
        assertEquals(2, GutterMarkerType.HIT.rank)
    }
}
