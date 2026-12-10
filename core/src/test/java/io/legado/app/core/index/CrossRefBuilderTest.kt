package io.legado.app.core.index

import io.legado.app.core.index.CrossRefState.CrossRef
import io.legado.app.core.index.CrossRefState.CrossRefResult
import io.legado.app.core.index.CrossRefState.RejectReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [CrossRefBuilder] 交叉引用与反向链接纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：单边建图、多边计数、悬空清单不丢边、自引环、两节点环、
 * 三节点环带路径、反向链接按目标聚合与章节升序、边上限截断、空源 / 空目标拒绝、幂等、
 * 无序输入结果一致、孤立条目计数、大小写与空白归一匹配、无引用空入参、环上边保留、
 * 反向链接重复出处去重。
 */
class CrossRefBuilderTest {

    private fun ref(source: String, target: String, chapter: Int) =
        CrossRef(source = source, target = target, chapterIndex = chapter)

    private fun builtOf(result: CrossRefResult) = when (result) {
        is CrossRefResult.Built -> result
        else -> error("预期 Built，实际 $result")
    }

    private fun danglingOf(result: CrossRefResult) = when (result) {
        is CrossRefResult.Dangling -> result
        else -> error("预期 Dangling，实际 $result")
    }

    private fun cyclicOf(result: CrossRefResult) = when (result) {
        is CrossRefResult.Cyclic -> result
        else -> error("预期 Cyclic，实际 $result")
    }

    private fun cappedOf(result: CrossRefResult) = when (result) {
        is CrossRefResult.Capped -> result
        else -> error("预期 Capped，实际 $result")
    }

    private fun rejectedOf(result: CrossRefResult) = when (result) {
        is CrossRefResult.Rejected -> result
        else -> error("预期 Rejected，实际 $result")
    }

    private fun noRefOf(result: CrossRefResult) = when (result) {
        is CrossRefResult.NoReferences -> result
        else -> error("预期 NoReferences，实际 $result")
    }

    @Test
    fun `单边建图_一条解析边_Built边数为一`() {
        val result = builtOf(CrossRefBuilder.build(listOf("甲", "乙"), listOf(ref("甲", "乙", 1))))
        assertEquals(1, result.edgeCount)
        assertEquals(1, result.edges.size)
        assertEquals("甲", result.edges.first().source)
        assertEquals("乙", result.edges.first().target)
    }

    @Test
    fun `多边_两条解析边_边数正确且反向链接归目标`() {
        val result = builtOf(
            CrossRefBuilder.build(
                listOf("甲", "乙", "丙"),
                listOf(ref("甲", "乙", 1), ref("甲", "丙", 2)),
            ),
        )
        assertEquals(2, result.edgeCount)
        assertEquals(2, result.backlinks.size)
        assertTrue(result.backlinks.any { it.target == "乙" })
        assertTrue(result.backlinks.any { it.target == "丙" })
    }

    @Test
    fun `悬空清单_目标查无_进Dangling且解析边保留`() {
        val result = danglingOf(
            CrossRefBuilder.build(
                listOf("甲", "乙"),
                listOf(ref("甲", "乙", 1), ref("甲", "查无此人", 2)),
            ),
        )
        assertEquals(1, result.edges.size)
        assertEquals(1, result.dangling.size)
        val dangling = result.dangling.first()
        assertEquals("甲", dangling.source)
        assertEquals("查无此人", dangling.target)
        assertEquals(2, dangling.chapterIndex)
    }

    @Test
    fun `自引环_A指向A_Cyclic环路径首尾同名`() {
        val result = cyclicOf(CrossRefBuilder.build(listOf("A"), listOf(ref("A", "A", 1))))
        assertEquals(1, result.cycles.size)
        val path = result.cycles.first().nodes
        assertEquals("A", path.first())
        assertEquals("A", path.last())
        assertEquals(2, path.size)
    }

    @Test
    fun `两节点环_A到B到A_环路径含两节点`() {
        val result = cyclicOf(
            CrossRefBuilder.build(
                listOf("A", "B"),
                listOf(ref("A", "B", 1), ref("B", "A", 2)),
            ),
        )
        val path = result.cycles.first().nodes
        assertTrue(path.contains("A"))
        assertTrue(path.contains("B"))
        assertEquals(path.first(), path.last())
    }

    @Test
    fun `三节点环带路径_A到B到C到A_路径含全部节点`() {
        val result = cyclicOf(
            CrossRefBuilder.build(
                listOf("A", "B", "C"),
                listOf(ref("A", "B", 1), ref("B", "C", 2), ref("C", "A", 3)),
            ),
        )
        assertEquals(1, result.cycles.size)
        val path = result.cycles.first().nodes
        assertTrue(path.contains("A"))
        assertTrue(path.contains("B"))
        assertTrue(path.contains("C"))
        assertEquals("A", path.first())
        assertEquals("A", path.last())
    }

    @Test
    fun `反向链接聚合序_同目标多出处按章节升序`() {
        val result = builtOf(
            CrossRefBuilder.build(
                listOf("甲", "乙", "丙"),
                listOf(ref("甲", "乙", 3), ref("丙", "乙", 1), ref("甲", "乙", 2)),
            ),
        )
        val backlink = result.backlinks.first { it.target == "乙" }
        val chapters = backlink.occurrences.map { it.chapterIndex }
        assertEquals(listOf(1, 2, 3), chapters)
        assertEquals("丙", backlink.occurrences.first().source)
    }

    @Test
    fun `边上限截断_两千零一条_Capped保留两千丢弃一条`() {
        val refs = (0..CrossRefState.MAX_EDGES).map { i -> ref("源$i", "乙", i) }
        val result = cappedOf(CrossRefBuilder.build(listOf("乙"), refs))
        assertEquals(CrossRefState.MAX_EDGES, result.edgeCount)
        assertEquals(CrossRefState.MAX_EDGES, result.edges.size)
        assertEquals(1, result.dropped)
    }

    @Test
    fun `空源拒绝_纯空白源_原因码EMPTY_SOURCE`() {
        val result = rejectedOf(CrossRefBuilder.build(listOf("乙"), listOf(ref("   ", "乙", 1))))
        assertEquals(RejectReason.EMPTY_SOURCE, result.reason)
        assertEquals(1, result.rejectedRefs.size)
    }

    @Test
    fun `空目标拒绝_空目标串_原因码EMPTY_TARGET`() {
        val result = rejectedOf(CrossRefBuilder.build(listOf("甲"), listOf(ref("甲", "", 1))))
        assertEquals(RejectReason.EMPTY_TARGET, result.reason)
        assertEquals(1, result.rejectedRefs.size)
    }

    @Test
    fun `幂等_两次构建结果逐字段一致`() {
        val known = listOf("甲", "乙", "丙")
        val refs = listOf(ref("甲", "乙", 2), ref("丙", "乙", 1), ref("甲", "丙", 3))
        val first = CrossRefBuilder.build(known, refs)
        val second = CrossRefBuilder.build(known, refs)
        assertEquals(first, second)
    }

    @Test
    fun `无序输入结果一致_打乱边序_边清单与反向链接相同`() {
        val known = listOf("甲", "乙", "丙")
        val orderA = listOf(ref("甲", "乙", 1), ref("丙", "乙", 2))
        val orderB = listOf(ref("丙", "乙", 2), ref("甲", "乙", 1))
        val resultA = builtOf(CrossRefBuilder.build(known, orderA))
        val resultB = builtOf(CrossRefBuilder.build(known, orderB))
        assertEquals(resultA.edges, resultB.edges)
        assertEquals(resultA.backlinks, resultB.backlinks)
    }

    @Test
    fun `孤立条目计数_未出边未入边条目计入孤立`() {
        val result = builtOf(
            CrossRefBuilder.build(
                listOf("甲", "乙", "丙", "典韦"),
                listOf(ref("甲", "乙", 1)),
            ),
        )
        assertEquals(2, result.orphanCount)
    }

    @Test
    fun `大小写归一匹配_大写目标命中已知条目`() {
        val result = builtOf(
            CrossRefBuilder.build(listOf("ZhuGe"), listOf(ref("某人", "ZHUGE", 1))),
        )
        assertEquals(1, result.edgeCount)
        assertEquals("ZhuGe", result.edges.first().target)
    }

    @Test
    fun `空白归一匹配_首尾空白与连续空白命中同一条目`() {
        val result = builtOf(
            CrossRefBuilder.build(listOf("诸葛 孔明"), listOf(ref("某人", "  诸葛   孔明  ", 1))),
        )
        assertEquals(1, result.edgeCount)
        assertEquals("诸葛 孔明", result.edges.first().target)
    }

    @Test
    fun `无引用_空入参_NoReferences无边无悬空`() {
        val result = noRefOf(CrossRefBuilder.build(listOf("甲", "乙"), emptyList()))
        assertTrue(result.events.isEmpty())
    }

    @Test
    fun `环上边保留_Cyclic仍带出全部解析边`() {
        val result = cyclicOf(
            CrossRefBuilder.build(
                listOf("A", "B", "典韦"),
                listOf(ref("A", "B", 1), ref("B", "A", 2), ref("典韦", "A", 3)),
            ),
        )
        assertEquals(3, result.edges.size)
        assertTrue(result.edges.any { it.source == "典韦" })
    }

    @Test
    fun `悬空与环共存_Cyclic携带悬空清单不丢信息`() {
        val result = cyclicOf(
            CrossRefBuilder.build(
                listOf("A", "B"),
                listOf(ref("A", "B", 1), ref("B", "A", 2), ref("A", "查无", 3)),
            ),
        )
        assertEquals(1, result.cycles.size)
        assertEquals(1, result.dangling.size)
        assertEquals("查无", result.dangling.first().target)
    }

    @Test
    fun `反向链接重复出处去重_同源同章节只留一条`() {
        val result = builtOf(
            CrossRefBuilder.build(
                listOf("甲", "乙"),
                listOf(ref("甲", "乙", 1), ref("甲", "乙", 1)),
            ),
        )
        val backlink = result.backlinks.first { it.target == "乙" }
        assertEquals(1, backlink.occurrences.size)
    }

    @Test
    fun `事件留痕_悬空与环各发对应事件`() {
        val result = cyclicOf(
            CrossRefBuilder.build(
                listOf("A", "B"),
                listOf(ref("A", "B", 1), ref("B", "A", 2), ref("A", "查无", 3)),
            ),
        )
        assertTrue(result.events.any { it is CrossRefState.CrossRefEvent.CycleFound })
        assertTrue(result.events.any { it is CrossRefState.CrossRefEvent.DanglingDetected })
    }

    @Test
    fun `全悬空无解析边_Dangling保留悬空清单`() {
        val result = danglingOf(
            CrossRefBuilder.build(
                listOf("甲"),
                listOf(ref("甲", "路人甲", 1), ref("甲", "路人乙", 2)),
            ),
        )
        assertTrue(result.edges.isEmpty())
        assertEquals(2, result.dangling.size)
        assertFalse(result.dangling.any { it.target == "甲" })
    }
}
