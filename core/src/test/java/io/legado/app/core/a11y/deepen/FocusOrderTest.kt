package io.legado.app.core.a11y.deepen

import io.legado.app.core.a11y.deepen.focus.FocusChainResult
import io.legado.app.core.a11y.deepen.focus.FocusNode
import io.legado.app.core.a11y.deepen.focus.FocusOrderPlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 焦点顺序规划单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：阅读序档位优先、同层按 x 再 y、不可聚焦跳过、坐标兜底、
 * 首尾成环留痕、并列多重键确定性。每条用例标注「改坏哪条规则会让它红」。
 */
class FocusOrderTest {

    private fun node(
        id: String,
        layer: Int,
        x: Float,
        y: Float,
        focusable: Boolean = true,
        label: String = "",
    ) = FocusNode(id = id, layer = layer, x = x, y = y, focusable = focusable, label = label)

    /** 取就绪分支；非 Ready 直接失败，避免后续断言空指针。 */
    private fun ready(result: FocusChainResult): FocusChainResult.Ready = when (result) {
        is FocusChainResult.Ready -> result
        is FocusChainResult.EmptyChain -> error("期望 Ready，实际 EmptyChain")
    }

    @Test
    fun `空表返回空链态`() {
        // 红点：空表落 Ready 或抛异常，本用例红。
        assertTrue(FocusOrderPlanner.plan(emptyList(), 1L) is FocusChainResult.EmptyChain)
    }

    @Test
    fun `全不可聚焦返回空链态`() {
        // 红点：禁用项被纳入链，本用例红。
        val result = FocusOrderPlanner.plan(
            listOf(node("a", 0, 1f, 1f, focusable = false)),
            2L,
        )
        assertTrue(result is FocusChainResult.EmptyChain)
    }

    @Test
    fun `同层按 x 再 y 确定性排序`() {
        // 红点：同层按 y 优先或顺序随入参漂移，本用例红。
        val result = ready(
            FocusOrderPlanner.plan(
                listOf(
                    node("b", 1, 3f, 2f),
                    node("a", 1, 1f, 5f),
                    node("c", 1, 1f, 2f),
                ),
                3L,
            ),
        )
        assertEquals(listOf("c", "a", "b"), result.entries.map { it.nodeId })
    }

    @Test
    fun `跨层先按阅读序档位再按坐标`() {
        // 红点：坐标压过阅读序档位，标题排到正文之后，本用例红。
        val result = ready(
            FocusOrderPlanner.plan(
                listOf(
                    node("body", 1, 0f, 0f),
                    node("head", 0, 9f, 9f),
                ),
                4L,
            ),
        )
        assertEquals("head", result.entries[0].nodeId)
        assertEquals("body", result.entries[1].nodeId)
    }

    @Test
    fun `不可聚焦项跳过不进链`() {
        // 红点：跳过项残留链内，本用例红。
        val result = ready(
            FocusOrderPlanner.plan(
                listOf(
                    node("keep", 0, 1f, 1f),
                    node("skip", 0, 2f, 2f, focusable = false),
                ),
                5L,
            ),
        )
        assertEquals(1, result.entries.size)
        assertEquals("keep", result.entries.single().nodeId)
    }

    @Test
    fun `空白标签补默认短名`() {
        // 红点：空白标签原样留空字，本用例红。
        val result = ready(
            FocusOrderPlanner.plan(listOf(node("a", 0, 1f, 1f, label = "  ")), 6L),
        )
        assertEquals("焦点1", result.entries.single().label)
    }

    @Test
    fun `NaN 与负坐标兜底为 0`() {
        // 红点：非法坐标参与比较导致顺序不确定或崩溃，本用例红。
        val result = ready(
            FocusOrderPlanner.plan(
                listOf(
                    node("a", 0, Float.NaN, -3f),
                    node("b", 0, 0f, 0f),
                ),
                7L,
            ),
        )
        assertEquals(0f, result.entries[0].x, 1e-6f)
        assertEquals(0f, result.entries[0].y, 1e-6f)
    }

    @Test
    fun `成环锚点留首末节点与回绕标记`() {
        // 红点：锚点首末错位或回绕标记缺失，本用例红。
        val result = ready(
            FocusOrderPlanner.plan(
                listOf(node("a", 0, 1f, 1f), node("b", 0, 2f, 2f)),
                8L,
            ),
        )
        assertEquals("a", result.anchor.firstNodeId)
        assertEquals("b", result.anchor.lastNodeId)
        assertTrue(result.anchor.wrapsToFirst)
    }

    @Test
    fun `单节点链自成环`() {
        // 红点：单节点不闭合或锚点留空，本用例红。
        val result = ready(
            FocusOrderPlanner.plan(listOf(node("only", 0, 1f, 1f)), 9L),
        )
        assertEquals("only", result.anchor.firstNodeId)
        assertEquals("only", result.anchor.lastNodeId)
        assertTrue(result.anchor.wrapsToFirst)
    }

    @Test
    fun `同坐标并列按 id 字典序兜底`() {
        // 红点：坐标相同时次序不确定，本用例红。
        val result = ready(
            FocusOrderPlanner.plan(
                listOf(node("b", 0, 1f, 1f), node("a", 0, 1f, 1f)),
                10L,
            ),
        )
        assertEquals(listOf("a", "b"), result.entries.map { it.nodeId })
    }

    @Test
    fun `链内序号自 0 连续递增`() {
        // 红点：序号跳号 / 重复，本用例红。
        val result = ready(
            FocusOrderPlanner.plan(
                listOf(node("a", 0, 1f, 1f), node("b", 0, 2f, 2f), node("c", 0, 3f, 3f)),
                11L,
            ),
        )
        assertEquals(listOf(0, 1, 2), result.entries.map { it.seq })
    }

    @Test
    fun `两次调用链序逐字一致`() {
        // 红点：同输入两次结果不一致（非纯函数），本用例红。
        val nodes = listOf(node("b", 1, 3f, 2f), node("a", 1, 1f, 5f), node("c", 1, 1f, 2f))
        val first = ready(FocusOrderPlanner.plan(nodes, 12L))
        val second = ready(FocusOrderPlanner.plan(nodes, 12L))
        assertEquals(first.entries.map { it.nodeId }, second.entries.map { it.nodeId })
    }

    @Test
    fun `锚点时刻原样回传`() {
        // 红点：nowMs 被改写或丢弃，本用例红。
        val result = ready(
            FocusOrderPlanner.plan(listOf(node("a", 0, 1f, 1f)), 123_456L),
        )
        assertEquals(123_456L, result.anchor.nowMs)
    }

    @Test
    fun `非空白标签原样保留`() {
        // 红点：合法标签被截断 / 改写，本用例红。
        val result = ready(
            FocusOrderPlanner.plan(listOf(node("a", 0, 1f, 1f, label = "章节标题")), 13L),
        )
        assertEquals("章节标题", result.entries.single().label)
    }

    @Test
    fun `空白标识补默认序号`() {
        // 红点：空标识进链导致回源落空，本用例红。
        val result = ready(
            FocusOrderPlanner.plan(listOf(node("  ", 0, 1f, 1f)), 14L),
        )
        assertEquals("节点1", result.entries.single().nodeId)
    }
}
