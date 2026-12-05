package io.legado.app.core.text.layout.layer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 小字层叠蓝图单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：栈内 depth 升序、同 depth 按 order、同侧重叠外推标 shifted、
 * 外推后区间不重叠、超限裁最低优先级标 dropped、分侧互不影响、校记批语互斥择新、
 * 圈点让着重号、策略可注入覆盖、空栈安全返回、统计与输入一致。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class LayerKernelTest {

    private companion object {
        const val EPS: Float = 1e-4f
    }

    /** 夹具：一条层；kind/side/depth/order/thickness/stamp 均可覆盖。 */
    private fun layer(
        id: String,
        kind: LayerKind = LayerKind.PHONETIC,
        side: LayerSide = LayerSide.BELOW,
        depth: Float = 0f,
        order: Int = 0,
        thickness: Float = 1f,
        stamp: Long = 0L,
    ) = OverlayLayer(id, kind, side, depth, order, thickness, stamp)

    private fun resolve(
        stack: LayerStack,
        charWidthPx: Float = 10f,
        gapPx: Float = 2f,
        maxThicknessPx: Float = 1000f,
        policy: LayerPolicy = DefaultLayerPolicy,
    ) = StackResolver.resolve(stack, charWidthPx, gapPx, maxThicknessPx, policy)

    @Test
    fun `层栈取某侧按 depth 升序`() {
        val stack = LayerStack()
        stack.push(layer("b", depth = 0.8f))
        stack.push(layer("a", depth = 0.2f))
        stack.push(layer("c", depth = 0.5f))

        assertEquals(listOf("a", "c", "b"), stack.layersOn(LayerSide.BELOW).map { it.id })
    }

    @Test
    fun `同 depth 按 order 升序`() {
        val stack = LayerStack()
        stack.push(layer("c", depth = 0.3f, order = 3))
        stack.push(layer("a", depth = 0.3f, order = 1))
        stack.push(layer("b", depth = 0.3f, order = 2))

        assertEquals(listOf("a", "b", "c"), stack.layersOn(LayerSide.BELOW).map { it.id })
    }

    @Test
    fun `同侧重叠后续层按外推落位并标 shifted`() {
        val stack = LayerStack()
        stack.push(layer("a", order = 1))
        stack.push(layer("b", order = 2))

        val result = resolve(stack)
        val a = result.resolved.first { it.layer.id == "a" }
        val b = result.resolved.first { it.layer.id == "b" }

        assertEquals(0f, a.offsetPx, EPS)
        assertFalse(a.shifted)
        assertEquals(12f, b.offsetPx, EPS)
        assertTrue(b.shifted)
    }

    @Test
    fun `外推后同侧区间互不重叠`() {
        val stack = LayerStack()
        repeat(3) { i -> stack.push(layer("l$i", depth = 0f, order = i)) }

        val result = resolve(stack)
        val placed = result.resolved.filter { !it.dropped }.sortedBy { it.offsetPx }

        for (i in 1 until placed.size) {
            val prevEnd = placed[i - 1].offsetPx + placed[i - 1].layer.thickness * 10f
            assertTrue("第 $i 层与上一层重叠", prevEnd <= placed[i].offsetPx + EPS)
        }
    }

    @Test
    fun `厚度超限裁掉最低优先级层并标 dropped`() {
        val stack = LayerStack()
        stack.push(layer("low", order = 1))
        stack.push(layer("mid", order = 2))
        stack.push(layer("top", order = 3))

        val result = resolve(stack, maxThicknessPx = 15f)
        val byId = result.resolved.associateBy { it.layer.id }

        assertFalse(byId.getValue("top").dropped)
        assertEquals(0f, byId.getValue("top").offsetPx, EPS)
        assertTrue(byId.getValue("low").dropped)
        assertTrue(byId.getValue("mid").dropped)
        assertEquals(2, result.resolved.count { it.dropped })
    }

    @Test
    fun `不同侧错开互不影响`() {
        val stack = LayerStack()
        stack.push(layer("u1", side = LayerSide.ABOVE, order = 1))
        stack.push(layer("u2", side = LayerSide.ABOVE, order = 2))
        stack.push(layer("d1", side = LayerSide.BELOW, order = 1))

        val result = resolve(stack)
        val d1 = result.resolved.first { it.layer.id == "d1" }

        assertEquals(0f, d1.offsetPx, EPS)
        assertFalse(d1.shifted)
    }

    @Test
    fun `校记与批语互斥择新留新者`() {
        val stack = LayerStack()
        stack.push(layer("note", kind = LayerKind.COLLATION_NOTE, stamp = 10))
        stack.push(layer("comment", kind = LayerKind.COMMENT, stamp = 20))

        val result = resolve(stack)
        val byId = result.resolved.associateBy { it.layer.id }

        assertFalse(byId.getValue("comment").dropped)
        assertTrue(byId.getValue("note").dropped)
        assertEquals(1, result.mutexResolved)
    }

    @Test
    fun `批语旧校记新时择新留校记`() {
        val stack = LayerStack()
        stack.push(layer("comment", kind = LayerKind.COMMENT, stamp = 10))
        stack.push(layer("note", kind = LayerKind.COLLATION_NOTE, stamp = 20))

        val result = resolve(stack)
        val byId = result.resolved.associateBy { it.layer.id }

        assertFalse(byId.getValue("note").dropped)
        assertTrue(byId.getValue("comment").dropped)
    }

    @Test
    fun `圈点被着重号取代`() {
        val stack = LayerStack()
        stack.push(layer("circle", kind = LayerKind.CIRCLE_MARK))
        stack.push(layer("emph", kind = LayerKind.EMPHASIS))

        val result = resolve(stack)
        val byId = result.resolved.associateBy { it.layer.id }

        assertTrue(byId.getValue("circle").dropped)
        assertFalse(byId.getValue("emph").dropped)
    }

    @Test
    fun `注入策略覆盖默认共存裁决`() {
        val alwaysBoth = LayerPolicy { _, _ -> PolicyDecision.KEEP_BOTH }
        val stack = LayerStack()
        stack.push(layer("note", kind = LayerKind.COLLATION_NOTE))
        stack.push(layer("comment", kind = LayerKind.COMMENT))

        val result = resolve(stack, policy = alwaysBoth)

        assertEquals(2, result.resolved.count { !it.dropped })
        assertEquals(0, result.mutexResolved)
    }

    @Test
    fun `空栈安全返回空解析`() {
        val result = resolve(LayerStack())

        assertTrue(result.resolved.isEmpty())
        assertEquals(0, result.inputCount)
        assertEquals(0, result.mutexResolved)
    }

    @Test
    fun `汇总统计与输入解析一致`() {
        val r1 = CharResolution(
            listOf(
                ResolvedLayer(layer("a"), offsetPx = 0f, shifted = false, dropped = false),
                ResolvedLayer(layer("b"), offsetPx = 12f, shifted = true, dropped = false),
            ),
            mutexResolved = 1,
            inputCount = 3,
        )
        val r2 = CharResolution(
            listOf(ResolvedLayer(layer("c"), offsetPx = 0f, shifted = false, dropped = true)),
            mutexResolved = 0,
            inputCount = 1,
        )

        val stats = LayerStatsFactory.summarize(listOf(r1, r2))

        assertEquals(4, stats.layerCount)
        assertEquals(1, stats.shiftedCount)
        assertEquals(1, stats.droppedCount)
        assertEquals(1, stats.mutexCount)
        assertEquals(3, stats.maxLayersPerChar)

        val empty = LayerStatsFactory.summarize(emptyList())
        assertEquals(0, empty.layerCount)
        assertEquals(0, empty.shiftedCount)
        assertEquals(0, empty.droppedCount)
        assertEquals(0, empty.mutexCount)
        assertEquals(0, empty.maxLayersPerChar)
    }
}
