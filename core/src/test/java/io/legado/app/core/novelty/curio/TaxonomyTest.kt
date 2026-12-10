package io.legado.app.core.novelty.curio.taxonomy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TaxonomyTree] / [TaxonomyQuery] 分类树规则单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：闸序 非法 → 重复 → 父缺失 → 超深 → 插入；根深 0；同层排序
 * rank → 标签 → id；祖先链 / 后代数只读派生；空查询返空不抛异常。每条用例标注
 * 「改坏哪条生产规则会让它红」。
 */
class TaxonomyTestLegacy {

    @Test
    fun `根节点插入深度为零`() {
        // 红点：根深度口径漂移成 1 或 -1，深度断言会红。
        val tree = TaxonomyTree()
        val result = tree.insert("weapon", "兵器", null)
        assertEquals(true, result is TaxonomyInsertResult.Inserted)
        assertEquals(0, (result as TaxonomyInsertResult.Inserted).node.depth)
    }

    @Test
    fun `子节点插入深度为父深度加一`() {
        // 红点：深度未按父级递增，子节点深度断言会红。
        val tree = TaxonomyTree()
        tree.insert("weapon", "兵器", null)
        val child = tree.insert("sword", "剑", "weapon")
        assertEquals(true, child is TaxonomyInsertResult.Inserted)
        assertEquals(1, (child as TaxonomyInsertResult.Inserted).node.depth)
    }

    @Test
    fun `重复id插入走去重分支不覆盖既有节点`() {
        // 红点：重复 id 被覆盖或二次插入成功，Duplicate 断言会红。
        val tree = TaxonomyTree()
        tree.insert("weapon", "兵器", null)
        val again = tree.insert("weapon", "改名兵器", null)
        assertEquals(true, again is TaxonomyInsertResult.Duplicate)
        assertEquals("weapon", (again as TaxonomyInsertResult.Duplicate).existingId)
        assertEquals("兵器", tree.node("weapon")?.label)
    }

    @Test
    fun `父节点缺失拒插防悬空引用`() {
        // 红点：缺父节点被兜底挂到根，MissingParent 断言会红。
        val tree = TaxonomyTree()
        val orphan = tree.insert("orphan", "孤节点", "ghost")
        assertEquals(true, orphan is TaxonomyInsertResult.MissingParent)
        assertEquals("ghost", (orphan as TaxonomyInsertResult.MissingParent).parentId)
    }

    @Test
    fun `超出深度上限拒插并回传深度与上限`() {
        // 红点：超深仍入树，或上限被抬高，DepthOverflow 与字段断言会红。
        val tree = TaxonomyTree(maxDepth = 1)
        tree.insert("root", "大类", null)
        tree.insert("mid", "子类", "root")
        val deep = tree.insert("leaf", "器物", "mid")
        assertEquals(true, deep is TaxonomyInsertResult.DepthOverflow)
        val overflow = deep as TaxonomyInsertResult.DepthOverflow
        assertEquals(2, overflow.depth)
        assertEquals(1, overflow.maxDepth)
    }

    @Test
    fun `空白id落非法节点态`() {
        // 红点：空白 id 节点被造出入库，IllegalNode 断言会红。
        val tree = TaxonomyTree()
        val bad = tree.insert("   ", "无标识节点", null)
        assertEquals(true, bad is TaxonomyInsertResult.IllegalNode)
        assertTrue((bad as TaxonomyInsertResult.IllegalNode).reason.isNotEmpty())
    }

    @Test
    fun `空白标签落非法节点态`() {
        // 红点：空白标签节点被造出入库，IllegalNode 断言会红。
        val tree = TaxonomyTree()
        val bad = tree.insert("bare", "  ", null)
        assertEquals(true, bad is TaxonomyInsertResult.IllegalNode)
    }

    @Test
    fun `同层子节点按rank升序`() {
        // 红点：排序权重未参与比较，子节点次序断言会红。
        val tree = TaxonomyTree()
        tree.insert("root", "大类", null)
        tree.insert("c-low", "次器", "root", rank = 5)
        tree.insert("c-high", "首器", "root", rank = 1)
        val children = TaxonomyQuery.childrenOf(tree.snapshot().associateBy { it.id }, "root")
        assertEquals("c-high", children[0].id)
        assertEquals("c-low", children[1].id)
    }

    @Test
    fun `rank持平按标签字典序`() {
        // 红点：第二把排序尺子丢失，次序断言会红。
        val tree = TaxonomyTree()
        tree.insert("root", "大类", null)
        tree.insert("b", "乙器", "root", rank = 0)
        tree.insert("a", "甲器", "root", rank = 0)
        val children = TaxonomyQuery.childrenOf(tree.snapshot().associateBy { it.id }, "root")
        assertEquals("a", children[0].id)
        assertEquals("b", children[1].id)
    }

    @Test
    fun `标签持平按id字典序`() {
        // 红点：第三把排序尺子丢失，次序断言会红。
        val tree = TaxonomyTree()
        tree.insert("root", "大类", null)
        tree.insert("id-b", "同名", "root", rank = 0)
        tree.insert("id-a", "同名", "root", rank = 0)
        val children = TaxonomyQuery.childrenOf(tree.snapshot().associateBy { it.id }, "root")
        assertEquals("id-a", children[0].id)
        assertEquals("id-b", children[1].id)
    }

    @Test
    fun `祖先链逐级上溯到根`() {
        // 红点：祖先链只返最近父节点或断链，链路断言会红。
        val tree = TaxonomyTree()
        tree.insert("root", "大类", null)
        tree.insert("mid", "子类", "root")
        tree.insert("leaf", "器物", "mid")
        val ancestors = TaxonomyQuery.ancestorsOf(tree.snapshot().associateBy { it.id }, "leaf")
        assertEquals(listOf("mid", "root"), ancestors)
    }

    @Test
    fun `后代总数含各级子孙不含自身`() {
        // 红点：后代计数漏层 / 含自身，计数断言会红。
        val tree = TaxonomyTree()
        tree.insert("root", "大类", null)
        tree.insert("mid", "子类", "root")
        tree.insert("leaf", "器物", "mid")
        val nodes = tree.snapshot().associateBy { it.id }
        assertEquals(2, TaxonomyQuery.descendantsCount(nodes, "root"))
        assertEquals(1, TaxonomyQuery.descendantsCount(nodes, "mid"))
        assertEquals(0, TaxonomyQuery.descendantsCount(nodes, "leaf"))
    }

    @Test
    fun `根节点表只收顶层节点`() {
        // 红点：根表混入子节点，根表断言会红。
        val tree = TaxonomyTree()
        tree.insert("root", "大类", null)
        tree.insert("mid", "子类", "root")
        val roots = tree.roots()
        assertEquals(1, roots.size)
        assertEquals("root", roots[0].id)
    }

    @Test
    fun `节点反查存在与不存在分支`() {
        // 红点：查询件对未知 id 抛异常或返错节点，非空 / 空值断言会红。
        val tree = TaxonomyTree()
        tree.insert("root", "大类", null)
        assertEquals("大类", tree.node("root")?.label)
        assertNull(tree.node("ghost"))
    }

    @Test
    fun `全库快照按确定性口径排序`() {
        // 红点：快照次序依赖插入哈希序，快照断言会红。
        val tree = TaxonomyTree()
        tree.insert("z", "丙", null, rank = 2)
        tree.insert("a", "甲", null, rank = 0)
        tree.insert("m", "乙", null, rank = 1)
        val snapshot = tree.snapshot()
        assertEquals("a", snapshot[0].id)
        assertEquals("m", snapshot[1].id)
        assertEquals("z", snapshot[2].id)
        assertEquals(3, tree.size())
    }
}
