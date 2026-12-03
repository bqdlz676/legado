package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [MarginCollapser] 块级垂直外边距合并单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖：单对取大、上大下小、下大上小、三块链式、空块串塌陷、空块串后恢复、浮动块不合并、
 * 贴边块不合并、负边距容差内代数合并、负边距超容差拒绝、空块串超上限拒绝、块为空拒绝、
 * 键重复拒绝、单对间距超上限拒绝、双负取较大、空块串恰满上限放行、幂等、确定序、大样本抽样。
 * 单测只写不跑，留 B 段云端 CI 执行。
 */
class MarginCollapserTest {

    /** 构造块；缺省非空、非贴边、上下外边距为 0。 */
    private fun block(
        key: String,
        marginTop: Float = 0f,
        marginBottom: Float = 0f,
        empty: Boolean = false,
        sideTacked: Boolean = false,
    ) = MarginCollapseBlock(
        key = key,
        marginTop = marginTop,
        marginBottom = marginBottom,
        empty = empty,
        sideTacked = sideTacked,
    )

    /** 取已判决分支；类型不符即失败，等价类型断言。 */
    private fun decided(state: MarginCollapseState): MarginCollapseState.Decided =
        state as MarginCollapseState.Decided

    /** 取拒绝分支；类型不符即失败。 */
    private fun rejected(state: MarginCollapseState): MarginCollapseState.Rejected =
        state as MarginCollapseState.Rejected

    /** 按键取相邻对；找不到即失败。 */
    private fun pair(state: MarginCollapseState, upperKey: String, lowerKey: String) =
        decided(state).pairs.first { it.upperKey == upperKey && it.lowerKey == lowerKey }

    @Test
    fun `单对相邻非空块外边距取大不累加`() {
        val state = MarginCollapser.collapse(
            listOf(
                block("a", marginBottom = 20f),
                block("b", marginTop = 10f),
            ),
        )
        val pair = pair(state, "a", "b")
        assertEquals(20f, pair.collapsedSpacing, 0f)
        assertEquals(MarginCollapseRule.TAKE_MAX, pair.rule)
    }

    @Test
    fun `上块下边距大于下块上边距时取上侧`() {
        val state = MarginCollapser.collapse(
            listOf(
                block("a", marginBottom = 30f),
                block("b", marginTop = 10f),
            ),
        )
        assertEquals(30f, pair(state, "a", "b").collapsedSpacing, 0f)
    }

    @Test
    fun `下块上边距大于上块下边距时取下侧`() {
        val state = MarginCollapser.collapse(
            listOf(
                block("a", marginBottom = 10f),
                block("b", marginTop = 30f),
            ),
        )
        assertEquals(30f, pair(state, "a", "b").collapsedSpacing, 0f)
    }

    @Test
    fun `三块链式逐对独立取大`() {
        val state = MarginCollapser.collapse(
            listOf(
                block("a", marginBottom = 12f),
                block("b", marginTop = 8f, marginBottom = 10f),
                block("c", marginTop = 14f),
            ),
        )
        assertEquals(12f, pair(state, "a", "b").collapsedSpacing, 0f)
        assertEquals(14f, pair(state, "b", "c").collapsedSpacing, 0f)
    }

    @Test
    fun `空块串整串塌陷为串内最大外边距`() {
        val state = MarginCollapser.collapse(
            listOf(
                block("a", marginBottom = 10f),
                block("e", marginTop = 2f, marginBottom = 6f, empty = true),
                block("c", marginTop = 8f),
            ),
        )
        assertEquals(10f, pair(state, "a", "e").collapsedSpacing, 0f)
        assertEquals(10f, pair(state, "e", "c").collapsedSpacing, 0f)
        assertTrue(decided(state).pairs.all { it.rule == MarginCollapseRule.TAKE_MAX })
    }

    @Test
    fun `空块串之后恢复普通块取大判决`() {
        val state = MarginCollapser.collapse(
            listOf(
                block("a", marginBottom = 10f),
                block("e", marginTop = 2f, marginBottom = 6f, empty = true),
                block("c", marginTop = 8f, marginBottom = 10f),
                block("d", marginTop = 14f),
            ),
        )
        assertEquals(10f, pair(state, "a", "e").collapsedSpacing, 0f)
        assertEquals(10f, pair(state, "e", "c").collapsedSpacing, 0f)
        assertEquals(14f, pair(state, "c", "d").collapsedSpacing, 0f)
        assertEquals(MarginCollapseRule.TAKE_MAX, pair(state, "c", "d").rule)
    }

    @Test
    fun `浮动块不参与合并相邻对直加`() {
        val state = MarginCollapser.collapse(
            listOf(
                block("f", marginBottom = 20f, sideTacked = true),
                block("b", marginTop = 10f),
            ),
        )
        val pair = pair(state, "f", "b")
        assertEquals(30f, pair.collapsedSpacing, 0f)
        assertEquals(MarginCollapseRule.NO_MERGE, pair.rule)
    }

    @Test
    fun `贴边块不参与合并相邻对直加`() {
        val state = MarginCollapser.collapse(
            listOf(
                block("a", marginBottom = 15f),
                block("s", marginTop = 12f, sideTacked = true),
            ),
        )
        val pair = pair(state, "a", "s")
        assertEquals(27f, pair.collapsedSpacing, 0f)
        assertEquals(MarginCollapseRule.NO_MERGE, pair.rule)
    }

    @Test
    fun `容差内负外边距按代数合并不归零`() {
        val state = MarginCollapser.collapse(
            listOf(
                block("a", marginBottom = 20f),
                block("b", marginTop = -2f),
            ),
        )
        val pair = pair(state, "a", "b")
        assertEquals(18f, pair.collapsedSpacing, 0f)
        assertEquals(MarginCollapseRule.ADD_SUM, pair.rule)
    }

    @Test
    fun `负外边距超容差拒绝并带原因`() {
        val state = MarginCollapser.collapse(
            listOf(
                block("a", marginBottom = 20f),
                block("b", marginTop = -5f),
            ),
        )
        val rejected = rejected(state)
        assertEquals(MarginCollapseRejectReason.NEGATIVE_EXCEEDS_TOLERANCE, rejected.reasonCode)
        assertEquals("b", rejected.offendingKey)
        assertTrue(rejected.reason.isNotBlank())
    }

    @Test
    fun `空块串超上限拒绝`() {
        val blocks = listOf(
            block("a"),
            block("e1", empty = true),
            block("e2", empty = true),
            block("e3", empty = true),
            block("e4", empty = true),
            block("z"),
        )
        val state = MarginCollapser.collapse(blocks)
        val rejected = rejected(state)
        assertEquals(MarginCollapseRejectReason.EMPTY_RUN_EXCEEDS_MAX, rejected.reasonCode)
        assertEquals("e1", rejected.offendingKey)
        assertTrue(rejected.reason.isNotBlank())
    }

    @Test
    fun `块列表为空拒绝`() {
        val state = MarginCollapser.collapse(emptyList())
        val rejected = rejected(state)
        assertEquals(MarginCollapseRejectReason.BLOCK_LIST_EMPTY, rejected.reasonCode)
        assertEquals("", rejected.offendingKey)
        assertTrue(rejected.reason.isNotBlank())
    }

    @Test
    fun `块键重复拒绝`() {
        val state = MarginCollapser.collapse(
            listOf(
                block("a"),
                block("a"),
            ),
        )
        val rejected = rejected(state)
        assertEquals(MarginCollapseRejectReason.DUPLICATE_KEY, rejected.reasonCode)
        assertEquals("a", rejected.offendingKey)
        assertTrue(rejected.reason.isNotBlank())
    }

    @Test
    fun `单对间距超上限拒绝`() {
        val state = MarginCollapser.collapse(
            listOf(
                block("a", marginBottom = 60f),
                block("b", marginTop = 60f),
            ),
        )
        val rejected = rejected(state)
        assertEquals(MarginCollapseRejectReason.PAIR_SPACING_EXCEEDS_LIMIT, rejected.reasonCode)
        assertEquals("a", rejected.offendingKey)
        assertTrue(rejected.reason.isNotBlank())
    }

    @Test
    fun `双负外边距取较大一侧`() {
        val state = MarginCollapser.collapse(
            listOf(
                block("a", marginBottom = -2f),
                block("b", marginTop = -1f),
            ),
        )
        val pair = pair(state, "a", "b")
        assertEquals(-1f, pair.collapsedSpacing, 0f)
        assertEquals(MarginCollapseRule.TAKE_MAX, pair.rule)
    }

    @Test
    fun `空块串恰满上限放行`() {
        val state = MarginCollapser.collapse(
            listOf(
                block("a", marginBottom = 6f),
                block("e1", empty = true),
                block("e2", empty = true),
                block("e3", empty = true),
                block("z", marginTop = 4f),
            ),
        )
        val decided = decided(state)
        assertEquals(4, decided.pairs.size)
        assertFalse(decided.pairs.isEmpty())
    }

    @Test
    fun `重复判决幂等结果逐项相等`() {
        val blocks = listOf(
            block("a", marginBottom = 12f),
            block("e", marginTop = 2f, marginBottom = 6f, empty = true),
            block("c", marginTop = 8f, marginBottom = 10f),
            block("d", marginTop = 14f, sideTacked = true),
        )
        val first = decided(MarginCollapser.collapse(blocks))
        val second = decided(MarginCollapser.collapse(blocks))
        assertEquals(first.pairs, second.pairs)
        assertEquals(first.totalStackHeight, second.totalStackHeight, 0f)
    }

    @Test
    fun `输出相邻对按块键稳定序排列`() {
        val state = MarginCollapser.collapse(
            listOf(
                block("c", marginBottom = 8f),
                block("a", marginTop = 5f, marginBottom = 9f),
                block("b", marginTop = 7f),
            ),
        )
        val pairs = decided(state).pairs
        assertEquals(listOf("a" to "b", "c" to "a"), pairs.map { it.upperKey to it.lowerKey })
    }

    @Test
    fun `大样本三十块抽样链式取大`() {
        val blocks = (0 until 30).map { index ->
            block(
                key = "b$index",
                marginTop = if (index == 0) 0f else 4f,
                marginBottom = if (index == 29) 0f else 4f,
            )
        }
        val state = decided(MarginCollapser.collapse(blocks))
        assertEquals(29, state.pairs.size)
        assertTrue(state.pairs.all { it.collapsedSpacing == 4f })
        assertEquals(116f, state.totalStackHeight, 0f)
    }
}
