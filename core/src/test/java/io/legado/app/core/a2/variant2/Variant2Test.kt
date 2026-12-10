package io.legado.app.core.a2.variant2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * variant2 三件（Model / VariantClosure2 / VariantStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：一对多登记、双向边 BFS 闭包、冲突不覆写、访问集去环；
 * 非法输入不入索引；统计逐项对账。
 */
class Variant2Test {

    /** 正例：登记成功，正体名下可反查到异体。 */
    @Test
    fun registerOkAndVariantsOf() {
        val reg = VariantClosure2()
        assertEquals(MapVerdict2.OK, reg.register("A", "B"))
        assertEquals(listOf("B"), reg.variantsOf("A"))
    }

    /** 正例：一个正体挂多个异体，按登记序返回。 */
    @Test
    fun oneStandardManyVariants() {
        val reg = VariantClosure2()
        reg.register("A", "B")
        reg.register("A", "C")
        assertEquals(listOf("B", "C"), reg.variantsOf("A"))
        assertEquals(2, reg.variantCount())
        assertEquals(1, reg.standardCount())
    }

    /** 正例：异体反查所属正体。 */
    @Test
    fun reverseStandardLookup() {
        val reg = VariantClosure2()
        reg.register("A", "B")
        assertEquals("A", reg.standardOf("B"))
    }

    /** 正例：闭包直接邻接节点为 DIRECT，深度 1。 */
    @Test
    fun closureDirectMember() {
        val reg = VariantClosure2()
        reg.register("A", "B")
        val result = reg.closureOf("A")
        val node = result.nodes.firstOrNull { it.token == "B" }
        assertEquals(ClosureKind2.DIRECT, node?.kind)
        assertEquals(1, node?.depth)
    }

    /** 正例：经中间节点传递可达者为 TRANSITIVE，深度 2。 */
    @Test
    fun closureTransitiveMember() {
        val reg = VariantClosure2()
        reg.register("A", "B")
        reg.register("B", "C")
        val result = reg.closureOf("A")
        val node = result.nodes.firstOrNull { it.token == "C" }
        assertEquals(ClosureKind2.TRANSITIVE, node?.kind)
        assertEquals(2, node?.depth)
    }

    /** 边界：闭包根节点自身为 SELF，深度 0。 */
    @Test
    fun selfNodeDepthZero() {
        val reg = VariantClosure2()
        reg.register("A", "B")
        val root = reg.closureOf("A").nodes.first()
        assertEquals("A", root.token)
        assertEquals(ClosureKind2.SELF, root.kind)
        assertEquals(0, root.depth)
    }

    /** 非法（冲突）：异体再挂第二正体标 CONFLICT，先登关系保留不覆写。 */
    @Test
    fun conflictKeepsFirstBinding() {
        val reg = VariantClosure2()
        reg.register("A", "X")
        assertEquals(MapVerdict2.CONFLICT, reg.register("B", "X"))
        assertEquals("A", reg.standardOf("X"))
    }

    /** 边界：冲突异体在闭包结果 conflicts 中单列。 */
    @Test
    fun conflictTokenListedInClosure() {
        val reg = VariantClosure2()
        reg.register("A", "X")
        reg.register("B", "X")
        assertTrue("X" in reg.closureOf("A").conflicts)
    }

    /** 边界：同一对重复登记幂等，不重复入账。 */
    @Test
    fun duplicatePairIdempotent() {
        val reg = VariantClosure2()
        assertEquals(MapVerdict2.OK, reg.register("A", "B"))
        assertEquals(MapVerdict2.OK, reg.register("A", "B"))
        assertEquals(1, reg.linkCount)
        assertEquals(1, reg.variantsOf("A").size)
    }

    /** 边界：与本闭包无关的标识不进入展开结果。 */
    @Test
    fun closureExcludesUnrelated() {
        val reg = VariantClosure2()
        reg.register("A", "B")
        val tokens = reg.closureOf("A").nodes.map { it.token }
        assertTrue("Z" !in tokens)
    }

    /** 非法：空白正体判 INVALID，不入索引。 */
    @Test
    fun blankStandardInvalid() {
        val reg = VariantClosure2()
        assertEquals(MapVerdict2.INVALID, reg.register("", "B"))
        assertNull(reg.standardOf("B"))
    }

    /** 非法：空白异体判 INVALID，不入索引。 */
    @Test
    fun blankVariantInvalid() {
        val reg = VariantClosure2()
        assertEquals(MapVerdict2.INVALID, reg.register("A", " "))
        assertTrue(reg.variantsOf("A").isEmpty())
    }

    /** 非法：正体与异体自环判 INVALID。 */
    @Test
    fun selfLoopInvalid() {
        val reg = VariantClosure2()
        assertEquals(MapVerdict2.INVALID, reg.register("A", "A"))
        assertNull(reg.standardOf("A"))
    }

    /** 边界：双向成环时访问集去环，闭包终止且不重复入队。 */
    @Test
    fun cycleClosureTerminates() {
        val reg = VariantClosure2()
        reg.register("A", "B")
        reg.register("B", "A")
        val result = reg.closureOf("A")
        assertEquals(2, result.nodes.size)
        assertEquals(setOf("A", "B"), result.nodes.map { it.token }.toSet())
    }

    /** 对账：登记三态分流，闭包尺寸进最大 / 均值画像；空基线各项归零。 */
    @Test
    fun statsSplitAndEmptyBaseline() {
        val recorder = VariantStats2Recorder()
        recorder.recordLink(VariantLink2("A", "B", MapVerdict2.OK))
        recorder.recordLink(VariantLink2("A", "C", MapVerdict2.OK))
        recorder.recordLink(VariantLink2("B", "X", MapVerdict2.CONFLICT))
        val reg = VariantClosure2()
        reg.register("A", "B")
        reg.register("A", "C")
        recorder.recordClosure(reg.closureOf("A"))
        val stats = recorder.snapshot()
        assertEquals(2L, stats.links)
        assertEquals(1L, stats.conflicts)
        assertEquals(1L, stats.standards)
        assertEquals(2L, stats.variants)
        assertEquals(3, stats.maxClosure)
        assertEquals(3.0, stats.avgClosure, 1e-9)
        assertEquals(VariantStats2.Empty, VariantStats2Recorder().snapshot())
    }
}
