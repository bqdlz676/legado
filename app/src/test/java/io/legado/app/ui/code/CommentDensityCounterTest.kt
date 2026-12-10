package io.legado.app.ui.code

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 注释密度统计器单测（纯 JVM，零平台依赖）。
 *
 * 覆盖：全代码零注释、含注释达标、含注释偏低、全注释、全空白拒绝、密度四舍五入、阈值边界
 * 等于、行类型未知拒绝、行集空拒绝、行数超上限拒绝、幂等、单行代码、单行注释、空白不计入
 * 分母、大样本抽样、确定序、块注释跨行、字符串内斜杠不算注释、偏低态携带阈值、拒绝带原因
 * 与细节、状态机事件迁移；断言全部落到具体分支类别 / 计数 / 密度 / 阈值 / 原因细节，
 * 不做非空类假断言。
 */
class CommentDensityCounterTest {
    private fun fail(message: String): Nothing = throw AssertionError(message)

    private fun asMeets(state: CommentDensityState): CommentDensityState.MeetsThreshold =
        when (state) {
            is CommentDensityState.MeetsThreshold -> state
            else -> fail("期望达标态，实际：$state")
        }

    private fun asLow(state: CommentDensityState): CommentDensityState.LowComment =
        when (state) {
            is CommentDensityState.LowComment -> state
            else -> fail("期望偏低态，实际：$state")
        }

    private fun asRejected(state: CommentDensityState): CommentDensityState.Rejected =
        when (state) {
            is CommentDensityState.Rejected -> state
            else -> fail("期望拒绝态，实际：$state")
        }

    // ---------- 主路径：三类计数与档位 ----------

    @Test
    fun `all code zero comment counts low with zero density`() {
        val state = CommentDensityCounter.evaluate(
            listOf("val a = 1", "val b = 2", "fun c() = 3"),
        )
        val low = asLow(state)

        assertEquals(0, low.densityPerMille)
        assertEquals(3, low.stats.codeLines)
        assertEquals(0, low.stats.commentLines)
        assertEquals(0, low.stats.blankLines)
    }

    @Test
    fun `comment enough meets threshold`() {
        val state = CommentDensityCounter.evaluate(
            listOf("val a = 1", "// 甲注释", "val b = 2", "// 乙注释"),
        )
        val meets = asMeets(state)

        assertEquals(500, meets.densityPerMille)
        assertEquals(4, meets.totalLines)
        assertEquals(2, meets.stats.commentLines)
        assertEquals(2, meets.stats.codeLines)
    }

    @Test
    fun `comment below threshold reports low and carries threshold`() {
        val config = CommentDensityConfig.default
        val lines = List(14) { "val x = $it" } + listOf("// 唯一注释")
        val state = CommentDensityCounter.evaluate(lines, config)
        val low = asLow(state)

        assertEquals(67, low.densityPerMille)
        assertEquals(config.thresholdPerMille, low.thresholdPerMille)
        assertEquals(15, low.stats.nonBlankLines)
    }

    @Test
    fun `all comment lines density is full per mille`() {
        val state = CommentDensityCounter.evaluate(
            listOf("// 甲", "// 乙", "/* 丙 */"),
        )
        val meets = asMeets(state)

        assertEquals(1000, meets.densityPerMille)
        assertEquals(3, meets.stats.commentLines)
        assertEquals(0, meets.stats.codeLines)
    }

    @Test
    fun `single code line counted as code`() {
        val state = CommentDensityCounter.evaluate(listOf("fun main() {}"))
        val low = asLow(state)

        assertEquals(1, low.stats.codeLines)
        assertEquals(0, low.stats.commentLines)
    }

    @Test
    fun `single comment line counted as comment`() {
        val state = CommentDensityCounter.evaluate(listOf("// 单行注释"))
        val meets = asMeets(state)

        assertEquals(1, meets.stats.commentLines)
        assertEquals(1000, meets.densityPerMille)
    }

    @Test
    fun `blank lines excluded from denominator`() {
        val state = CommentDensityCounter.evaluate(
            listOf("val a = 1", "   ", "\t", "// 注释"),
        )
        val meets = asMeets(state)

        assertEquals(2, meets.stats.nonBlankLines)
        assertEquals(2, meets.stats.blankLines)
        assertEquals(500, meets.densityPerMille)
    }

    // ---------- 密度口径：四舍五入与阈值边界 ----------

    @Test
    fun `density rounding half up both sides`() {
        val oneThird = asMeets(CommentDensityCounter.evaluate(listOf("val a = 1", "val b = 2", "// 注")))
        assertEquals(333, oneThird.densityPerMille)

        val twoThirds = asMeets(CommentDensityCounter.evaluate(listOf("val a = 1", "// 甲", "// 乙")))
        assertEquals(667, twoThirds.densityPerMille)
    }

    @Test
    fun `density exactly equal threshold meets`() {
        // 1 注释 / 10 非空白 = 100‰，与默认阈值相等，按 ≥ 落达标而非偏低。
        val lines = List(9) { "val x = $it" } + listOf("// 注释")
        val state = CommentDensityCounter.evaluate(lines)
        val meets = asMeets(state)

        assertEquals(100, meets.densityPerMille)
        assertEquals(10, meets.stats.nonBlankLines)
    }

    // ---------- 边界：四类拒绝 ----------

    @Test
    fun `empty line set rejected as empty set`() {
        val state = CommentDensityCounter.evaluate(emptyList())
        val rejected = asRejected(state)

        assertEquals(DensityRejectReason.EMPTY_SET, rejected.reason)
        assertTrue(rejected.detail.contains("0 行"))
    }

    @Test
    fun `all blank rejected as zero non blank`() {
        val state = CommentDensityCounter.evaluate(listOf("", "   ", "\t", "\r"))
        val rejected = asRejected(state)

        assertEquals(DensityRejectReason.ZERO_NON_BLANK, rejected.reason)
        assertEquals(4, rejected.stats?.blankLines)
        assertEquals(0, rejected.stats?.nonBlankLines)
    }

    @Test
    fun `unknown control char rejected with reason and detail`() {
        val state = CommentDensityCounter.evaluate(
            listOf("val a = 1", "val b = \u0001"),
        )
        val rejected = asRejected(state)

        assertEquals(DensityRejectReason.UNKNOWN_LINE_TYPE, rejected.reason)
        assertTrue(rejected.detail.contains("U+0001"))
        assertTrue(rejected.detail.contains("第 2 行"))
        assertEquals(1, rejected.stats?.codeLines)
    }

    @Test
    fun `over limit rejected carrying actual and max`() {
        val config = CommentDensityConfig(thresholdPerMille = 100, maxLines = 3)
        val state = CommentDensityCounter.evaluate(
            List(4) { "val x = $it" },
            config,
        )
        val rejected = asRejected(state)

        assertEquals(DensityRejectReason.OVER_LIMIT, rejected.reason)
        assertTrue(rejected.detail.contains("4"))
        assertTrue(rejected.detail.contains("3"))
    }

    // ---------- 确定性：幂等、确定序、大样本 ----------

    @Test
    fun `evaluate is idempotent on same input`() {
        val lines = List(12) { "val x = $it" } + listOf("// 甲", "// 乙")
        val first = CommentDensityCounter.evaluate(lines)
        val second = CommentDensityCounter.evaluate(lines)

        assertEquals(first, second)
    }

    @Test
    fun `totals independent of line order`() {
        val original = List(10) { "val x = $it" } +
            listOf("// 甲", "// 乙", "   ", "/* 块 */")
        val reversed = original.reversed()

        val left = CommentDensityCounter.evaluate(original)
        val right = CommentDensityCounter.evaluate(reversed)

        assertEquals(left, right)
    }

    @Test
    fun `large sample counts match manual tally`() {
        val code = List(200) { "val x = $it" }
        val comment = List(50) { "// 注释 $it" }
        val blank = List(50) { "" }
        val state = CommentDensityCounter.evaluate(code + comment + blank)
        val meets = asMeets(state)

        assertEquals(200, meets.stats.codeLines)
        assertEquals(50, meets.stats.commentLines)
        assertEquals(50, meets.stats.blankLines)
        assertEquals(250, meets.stats.nonBlankLines)
        assertEquals(200, meets.densityPerMille)
    }

    // ---------- 分类口径：块注释与字符串 ----------

    @Test
    fun `block comment continuation lines counted as comment`() {
        val state = CommentDensityCounter.evaluate(
            listOf("/* 开场", " * 续行", " */ 收尾"),
        )
        val meets = asMeets(state)

        assertEquals(3, meets.stats.commentLines)
        assertEquals(0, meets.stats.codeLines)
    }

    @Test
    fun `slashes inside string literal not treated as comment`() {
        val state = CommentDensityCounter.evaluate(
            listOf("val url = \"//example.com/path\""),
        )
        val low = asLow(state)

        assertEquals(1, low.stats.codeLines)
        assertEquals(0, low.stats.commentLines)
    }

    // ---------- 状态机事件迁移 ----------

    @Test
    fun `reset returns idle and apply config then analyze`() {
        var state: CommentDensityState = CommentDensityCounter.initial()
        assertTrue(state is CommentDensityState.Idle)

        state = CommentDensityCounter.reduce(
            state,
            CommentDensityEvent.ApplyConfig(
                CommentDensityConfig(thresholdPerMille = 500, maxLines = 10),
            ),
        )
        val applied = asApplied(state)
        assertEquals(500, applied.config.thresholdPerMille)

        state = CommentDensityCounter.reduce(
            state,
            CommentDensityEvent.AnalyzeLines(listOf("val a = 1", "// 注释")),
        )
        // 1 注释 / 2 非空白 = 500‰，阈值 500，相等落达标。
        val meets = asMeets(state)
        assertEquals(500, meets.densityPerMille)

        state = CommentDensityCounter.reduce(state, CommentDensityEvent.Reset)
        assertTrue(state is CommentDensityState.Idle)
    }

    @Test
    fun `low state does not silently drop threshold`() {
        val config = CommentDensityConfig(thresholdPerMille = 200, maxLines = 100)
        val state = CommentDensityCounter.evaluate(
            List(9) { "val x = $it" } + listOf("// 注"),
            config,
        )
        val low = asLow(state)

        assertFalse(low.densityPerMille >= low.thresholdPerMille)
        assertEquals(200, low.thresholdPerMille)
    }

    private fun asApplied(state: CommentDensityState): CommentDensityState.ConfigApplied =
        when (state) {
            is CommentDensityState.ConfigApplied -> state
            else -> fail("期望配置已应用态，实际：$state")
        }
}
