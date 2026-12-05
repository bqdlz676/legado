package io.legado.app.core.a2.inlinefmt2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * inlinefmt2 三件（InlineFmt2 / InlineMarker2 / InlineFmtStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：粗 / 斜 / 码 / 删成对配对；内层递归；行内码逐字保留；
 * 未闭合留痕；交叉嵌套标 INVALID；深度越界降级；统计分项对账。
 */
class InlineFmt2Test {

    /** 正常：粗体成对配对，文本与下标精确。 */
    @Test
    fun plainBold() {
        val doc = InlineFmt2.parse("**粗体**")
        assertEquals(1, doc.nodes.size)
        val node = doc.nodes[0]
        assertEquals(InlineKind2.BOLD, node.kind)
        assertEquals("粗体", node.text)
        assertEquals(0, node.start)
        assertEquals(4, node.end)
        assertEquals(InlineMark2.PLAIN, node.mark)
        assertEquals(InlineMark2.PLAIN, doc.mark)
    }

    /** 正常：斜体成对配对。 */
    @Test
    fun plainItalic() {
        val doc = InlineFmt2.parse("*斜*")
        assertEquals(1, doc.nodes.size)
        assertEquals(InlineKind2.ITALIC, doc.nodes[0].kind)
        assertEquals("斜", doc.nodes[0].text)
        assertEquals(0, doc.nodes[0].start)
        assertEquals(2, doc.nodes[0].end)
    }

    /** 正常：行内码成对配对。 */
    @Test
    fun plainCode() {
        val doc = InlineFmt2.parse("`码`")
        assertEquals(1, doc.nodes.size)
        assertEquals(InlineKind2.CODE, doc.nodes[0].kind)
        assertEquals("码", doc.nodes[0].text)
    }

    /** 正常：删除线成对配对。 */
    @Test
    fun plainDel() {
        val doc = InlineFmt2.parse("~~删~~")
        assertEquals(1, doc.nodes.size)
        assertEquals(InlineKind2.DEL, doc.nodes[0].kind)
        assertEquals("删", doc.nodes[0].text)
    }

    /** 正常：标记与普通段混排，节点种类与文本序列精确。 */
    @Test
    fun plainMixedSequence() {
        val doc = InlineFmt2.parse("a **b** c")
        assertEquals(3, doc.nodes.size)
        assertEquals(InlineKind2.PLAIN, doc.nodes[0].kind)
        assertEquals("a ", doc.nodes[0].text)
        assertEquals(InlineKind2.BOLD, doc.nodes[1].kind)
        assertEquals("b", doc.nodes[1].text)
        assertEquals(InlineKind2.PLAIN, doc.nodes[2].kind)
        assertEquals(" c", doc.nodes[2].text)
    }

    /** 正常：粗体内嵌斜体，子节点序列与外层文本精确。 */
    @Test
    fun nestedInsideBold() {
        val doc = InlineFmt2.parse("**a *b* c**")
        assertEquals(1, doc.nodes.size)
        val bold = doc.nodes[0]
        assertEquals(InlineKind2.BOLD, bold.kind)
        assertEquals("a *b* c", bold.text)
        assertEquals(3, bold.children.size)
        assertEquals(InlineKind2.PLAIN, bold.children[0].kind)
        assertEquals("a ", bold.children[0].text)
        assertEquals(InlineKind2.ITALIC, bold.children[1].kind)
        assertEquals("b", bold.children[1].text)
        assertEquals(InlineKind2.PLAIN, bold.children[2].kind)
        assertEquals(" c", bold.children[2].text)
    }

    /** 边界：行内码内星号不配对，逐字保留，无斜体子节点。 */
    @Test
    fun codeKeepsAsteriskPlain() {
        val doc = InlineFmt2.parse("`*not*`")
        assertEquals(1, doc.nodes.size)
        val code = doc.nodes[0]
        assertEquals(InlineKind2.CODE, code.kind)
        assertEquals("*not*", code.text)
        assertTrue(code.children.isEmpty())
    }

    /** 非法：粗体未闭合，文本保留到段尾，原因留痕，文档 INVALID。 */
    @Test
    fun unclosedBold() {
        val doc = InlineFmt2.parse("**abc")
        assertEquals(1, doc.unclosedCount)
        assertEquals(1, doc.nodes.size)
        val node = doc.nodes[0]
        assertEquals(InlineKind2.BOLD, node.kind)
        assertEquals("abc", node.text)
        assertEquals(InlineMark2.INVALID, node.mark)
        assertEquals("unclosed-**", node.reason)
        assertEquals(InlineMark2.INVALID, doc.mark)
    }

    /** 非法：斜体未闭合，原因 unclosed-*。 */
    @Test
    fun unclosedItalic() {
        val doc = InlineFmt2.parse("*abc")
        assertEquals(1, doc.unclosedCount)
        assertEquals("unclosed-*", doc.nodes[0].reason)
        assertEquals(InlineMark2.INVALID, doc.mark)
    }

    /** 非法：粗体与斜体交叉嵌套，记交叉对，双方标 cross-nested。 */
    @Test
    fun crossNestedDetected() {
        val doc = InlineFmt2.parse("**a *b** c*")
        assertEquals(1, doc.crossNestedCount)
        assertEquals(InlineMark2.INVALID, doc.mark)
        val crossNodes = collectMarked(doc.nodes)
        assertTrue(crossNodes.any { it.kind == InlineKind2.BOLD && it.reason == "cross-nested" })
        assertTrue(crossNodes.any { it.kind == InlineKind2.ITALIC && it.reason == "cross-nested" })
    }

    /** 边界：嵌套深度达到上限后，再遇开标记降级为普通文本，深度降级计数 +1。 */
    @Test
    fun depthClampedAtLimit() {
        val doc = InlineFmt2.parse("**1*2`3~~4`5`*6**")
        assertTrue(doc.depthClampedCount >= 1)
    }

    /** 边界：空文本无节点，文档 PLAIN，计数全零。 */
    @Test
    fun emptyTextPlain() {
        val doc = InlineFmt2.parse("")
        assertTrue(doc.nodes.isEmpty())
        assertEquals(InlineMark2.PLAIN, doc.mark)
        assertEquals(0, doc.unclosedCount)
        assertEquals(0, doc.crossNestedCount)
        assertEquals(0, doc.depthClampedCount)
    }

    /** 正常：无标记文本整段为普通节点。 */
    @Test
    fun plainTextNoMarkers() {
        val doc = InlineFmt2.parse("普通文本")
        assertEquals(1, doc.nodes.size)
        assertEquals(InlineKind2.PLAIN, doc.nodes[0].kind)
        assertEquals("普通文本", doc.nodes[0].text)
    }

    /** 边界：标记贴边时普通段与标记段下标精确衔接。 */
    @Test
    fun markerAdjacentTextIndices() {
        val doc = InlineFmt2.parse("x**y**z")
        assertEquals(3, doc.nodes.size)
        assertEquals(InlineKind2.PLAIN, doc.nodes[0].kind)
        assertEquals("x", doc.nodes[0].text)
        assertEquals(0, doc.nodes[0].start)
        assertEquals(1, doc.nodes[0].end)
        assertEquals(InlineKind2.BOLD, doc.nodes[1].kind)
        assertEquals("y", doc.nodes[1].text)
        assertEquals(1, doc.nodes[1].start)
        assertEquals(4, doc.nodes[1].end)
        assertEquals(InlineKind2.PLAIN, doc.nodes[2].kind)
        assertEquals("z", doc.nodes[2].text)
        assertEquals(6, doc.nodes[2].start)
    }

    /** 正常：累加器对账种类计数、未闭合数与三态分桶；Empty 全零。 */
    @Test
    fun statsRecorderSnapshotAndEmptyBaseline() {
        val good = InlineFmt2.parse("**b**")
        val bad = InlineFmt2.parse("*x")
        val recorder = InlineFmtStats2Recorder()
        recorder.recordDoc(good)
        recorder.recordDoc(bad)
        val stats = recorder.snapshot()
        assertEquals(2, stats.rounds)
        assertEquals(2, stats.nodeCount)
        assertEquals(1, stats.boldCount)
        assertEquals(1, stats.italicCount)
        assertEquals(0, stats.codeCount)
        assertEquals(0, stats.delCount)
        assertEquals(1, stats.unclosedCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(0, stats.assumedCount)
        assertEquals(0, stats.clampedCount)
        assertEquals(InlineFmtStats2.Empty, InlineFmtStats2.snapshot(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0))
    }

    private fun collectMarked(nodes: List<InlineNode2>): List<InlineNode2> {
        val out = mutableListOf<InlineNode2>()
        fun walk(list: List<InlineNode2>) {
            for (n in list) {
                if (n.kind != InlineKind2.PLAIN) out.add(n)
                walk(n.children)
            }
        }
        walk(nodes)
        return out
    }
}
