package io.legado.app.core.text.layout.outline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 建树规则单测：孤儿提升根整枝不丢、同父输入顺序稳定、成环断环提升根、空输入标 empty。
 */
class OutlineBuildTest {

    @Test
    fun `parentId 不存在标 orphanNode 提升为根整枝不丢`() {
        val build = OutlineBuild.build(
            listOf(
                OutlineInput("v1", null, 0, "卷一", 0),
                OutlineInput("c1", "ghost", 1, "孤儿章", 1),
                OutlineInput("g1", "c1", 2, "孤儿节", 2),
            ),
        )

        // 改坏：孤儿整枝丢失 → c1/g1 不在树；或 c1 未提升根 → roots 不含 c1，红。
        val orphan = build.byId.getValue("c1")
        assertTrue(OutlineFlag.ORPHAN_NODE in orphan.flags)
        assertEquals(null, orphan.parentId)
        assertTrue(build.roots.any { it.nodeId == "c1" })
        val grandchild = build.byId.getValue("g1")
        assertEquals("c1", grandchild.parentId)
        assertNotNull(orphan.children.find { it.nodeId == "g1" })
    }

    @Test
    fun `同父下子节点按输入顺序稳定`() {
        val build = OutlineBuild.build(
            listOf(
                OutlineInput("p", null, 0, "篇", 0),
                OutlineInput("a", "p", 1, "章甲", 1),
                OutlineInput("b", "p", 1, "章乙", 2),
                OutlineInput("c", "p", 1, "章丙", 3),
            ),
        )

        // 改坏：子序被排序/字典序重排 → children id 链与到达顺序不一致，红。
        val parent = build.byId.getValue("p")
        assertEquals(listOf("a", "b", "c"), parent.children.map { it.nodeId })
    }

    @Test
    fun `父子成环断开标 cycleBroken 双方提升为根`() {
        val build = OutlineBuild.build(
            listOf(
                OutlineInput("A", "B", 1, "甲", 1),
                OutlineInput("B", "A", 1, "乙", 2),
            ),
        )

        // 改坏：不断环 → 装配递归回绕；或未标 cycleBroken / 未提升根，红。
        val a = build.byId.getValue("A")
        val b = build.byId.getValue("B")
        assertTrue(OutlineFlag.CYCLE_BROKEN in a.flags)
        assertTrue(OutlineFlag.CYCLE_BROKEN in b.flags)
        assertEquals(null, a.parentId)
        assertEquals(null, b.parentId)
        assertEquals(2, build.roots.size)
    }

    @Test
    fun `节点数 0 标 empty 结果全空`() {
        val build = OutlineBuild.build(emptyList())

        // 改坏：空输入不标 empty 或仍挂空根 → 断言红。
        assertTrue(OutlineFlag.EMPTY in build.flags)
        assertTrue(build.roots.isEmpty())
        assertTrue(build.byId.isEmpty())
        assertTrue(build.rejected.isEmpty())
    }
}
