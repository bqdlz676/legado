package io.legado.app.core.a2.tree2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * tree2 三件（Tree2 / Tree2Order / Tree2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：扁平路径挂树；自动补挂中间目录；同层字典序 / 目录优先；
 * 深度上限截断；重复路径标注；空白段与 NUL 非法；空列表推定；混合计数对账。
 */
class Tree2Test {

    /** 取根节点名清单，便于断言节点序。 */
    private fun rootNames(result: Tree2Result): List<String> =
        result.roots.map { it.name }

    /** 正例：两层路径挂成父子树，子节点按字典序排列。 */
    @Test
    fun twoLevelAssemble() {
        val r = Tree2.build(listOf("a/x", "a/y"))
        assertEquals(listOf("a"), rootNames(r))
        assertEquals(listOf("x", "y"), r.roots[0].children.map { it.name })
        assertEquals(3, r.nodeCount)
        assertEquals(Tree2Mark.PLAIN, r.mark)
    }

    /** 正例：多条根路径按字典序升序排列。 */
    @Test
    fun multipleRootsSorted() {
        val r = Tree2.build(listOf("b", "a"))
        assertEquals(listOf("a", "b"), rootNames(r))
    }

    /** 正例：只给深层叶路径时，中间目录自动补挂，叶节点深度与完整路径正确。 */
    @Test
    fun autoIntermediateDirs() {
        val r = Tree2.build(listOf("a/b/c"))
        val leaf = r.roots[0].children[0].children[0]
        assertEquals("c", leaf.name)
        assertEquals("a/b/c", leaf.path)
        assertEquals(3, leaf.depth)
        assertEquals(3, r.nodeCount)
    }

    /** 正例：同层纯字典序排序，与输入次序无关。 */
    @Test
    fun sameLevelLexicographic() {
        val r = Tree2.build(listOf("b", "a", "c"))
        assertEquals(listOf("a", "b", "c"), rootNames(r))
    }

    /** 边界：目录优先开关下，含子节点的目录排到叶节点之前；关闭时纯字典序。 */
    @Test
    fun dirFirstSort() {
        val ordered = Tree2.build(listOf("a", "b/c"), dirFirst = true)
        assertEquals(listOf("b", "a"), rootNames(ordered))
        val plain = Tree2.build(listOf("a", "b/c"), dirFirst = false)
        assertEquals(listOf("a", "b"), rootNames(plain))
    }

    /** 正例：深度上限内路径完整挂入，无截断。 */
    @Test
    fun withinDepthComplete() {
        val r = Tree2.build(listOf("a/b/c"), maxDepth = 3)
        assertEquals(0, r.truncatedCount)
        assertEquals(3, r.nodeCount)
        assertEquals(Tree2Mark.PLAIN, r.mark)
    }

    /** 正例：叶节点保留完整拼接路径。 */
    @Test
    fun leafPathFull() {
        val r = Tree2.build(listOf("a/b/c"))
        val leaf = r.roots[0].children[0].children[0]
        assertEquals("a/b/c", leaf.path)
    }

    /** 边界：空列表推定态，回执空树基线。 */
    @Test
    fun emptyListAssumed() {
        val r = Tree2.build(emptyList())
        assertTrue(r.roots.isEmpty())
        assertEquals(0, r.nodeCount)
        assertEquals(Tree2Mark.ASSUMED, r.mark)
    }

    /** 边界：深度上限截断，超出段不入树，按条计截断数并标 CLAMPED。 */
    @Test
    fun depthLimitTruncate() {
        val r = Tree2.build(listOf("a/b/c"), maxDepth = 1)
        assertEquals(listOf("a"), rootNames(r))
        assertTrue(r.roots[0].children.isEmpty())
        assertEquals(1, r.nodeCount)
        assertEquals(1, r.truncatedCount)
        assertEquals(Tree2Mark.CLAMPED, r.mark)
    }

    /** 边界：同一路径重复出现，节点补标 duplicate 并按条计数。 */
    @Test
    fun duplicatePathMarked() {
        val r = Tree2.build(listOf("a/b", "a/b"))
        assertEquals(1, r.duplicateCount)
        val leaf = r.roots[0].children[0]
        assertTrue(leaf.duplicate)
        assertEquals(2, r.nodeCount)
    }

    /** 非法：段名为空白（含空段）的整条路径不入树，invalid 计数并标 INVALID。 */
    @Test
    fun blankSegmentInvalid() {
        val r = Tree2.build(listOf("a/ /b"))
        assertEquals(1, r.invalidCount)
        assertTrue(r.roots.isEmpty())
        assertEquals(Tree2Mark.INVALID, r.mark)
    }

    /** 边界：自动补挂的中间目录深度逐级递增。 */
    @Test
    fun autoDirDepth() {
        val r = Tree2.build(listOf("a/b/c"))
        val a = r.roots[0]
        val b = a.children[0]
        val c = b.children[0]
        assertEquals(1, a.depth)
        assertEquals(2, b.depth)
        assertEquals(3, c.depth)
    }

    /** 边界：同一名既作为叶路径出现，又作为父目录挂接子节点，共存不冲突。 */
    @Test
    fun parentChildSameName() {
        val r = Tree2.build(listOf("a", "a/b"))
        assertEquals(listOf("a"), rootNames(r))
        assertEquals(listOf("b"), r.roots[0].children.map { it.name })
        assertEquals(2, r.nodeCount)
    }

    /** 非法：含 NUL 控制符的路径整条不入树，invalid 计数。 */
    @Test
    fun nulPathInvalid() {
        val r = Tree2.build(listOf("a\u0000/b"))
        assertEquals(1, r.invalidCount)
        assertTrue(r.roots.isEmpty())
        assertEquals(Tree2Mark.INVALID, r.mark)
    }

    /** 边界：重复与截断混合，两类计数分别对账，回执 CLAMPED。 */
    @Test
    fun mixedDuplicateTruncate() {
        val r = Tree2.build(listOf("a/b", "a/b", "x/y/z"), maxDepth = 2)
        assertEquals(1, r.duplicateCount)
        assertEquals(1, r.truncatedCount)
        assertEquals(0, r.invalidCount)
        assertEquals(listOf("a", "x"), rootNames(r))
        assertEquals(Tree2Mark.CLAMPED, r.mark)
    }
}
