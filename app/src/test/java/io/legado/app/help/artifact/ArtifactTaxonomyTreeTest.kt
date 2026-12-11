package io.legado.app.help.artifact

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 名物三级分类树纯 JVM 验收（只用 org.junit + JDK，不依赖 Android / Compose / 资源）。
 *
 * 覆盖：三级归类、跨类多挂保留、前序遍历、直属条目数、子树总数、按路径反查、按条目查路径、
 * 未归类挂待考、父子环拒绝、同名兄弟拒绝、深度超限拒绝、条目空拒绝、路径名空拒绝、
 * 同路径重复挂载拒绝、两次构树确定性。断言均可失败，无 `@Ignore`、无恒真断言、无空断言。
 *
 * 分工口径：本测试只验分类树与归属结构；详情装配（W104）与关系图查询（W77）不在本件范围。
 */
class ArtifactTaxonomyTreeTest {

    /**
     * JUnit 4.13.2 的 [org.junit.Assert] 未提供 assertInstanceOf；本私有封装保持「类型断言 + 回传实例」
     * 语义，等价 JUnit5 `Assertions.assertInstanceOf`；调用点签名与原写法一致。
     */
    private fun <T> assertInstanceOf(expected: Class<T>, actual: Any?): T {
        org.junit.Assert.assertTrue(expected.isInstance(actual))
        @Suppress("UNCHECKED_CAST")
        return actual as T
    }

    /** 便捷构造单条记录：路径以可变参数传入，减少样板。 */
    private fun record(entry: String, vararg paths: List<String>): TaxonomyRecord =
        TaxonomyRecord(entry, paths.toList())

    @Test
    fun `三级归类完整构树走Built且部类属深度正确`() {
        val result = ArtifactTaxonomyTree.build(
            listOf(
                record("爵", listOf("器用", "酒器", "爵")),
                record("角", listOf("器用", "酒器", "角")),
                record("璧", listOf("礼制", "礼器", "璧")),
            ),
        )

        assertInstanceOf(TaxonomyTreeResult.Built::class.java, result)
        val built = result as TaxonomyTreeResult.Built

        assertEquals(0, built.tree.depth)
        assertEquals(listOf("器用", "礼制"), built.tree.children.map { it.label })

        val vessel = built.tree.children.first { it.label == "器用" }
        assertEquals(1, vessel.depth)
        val wine = vessel.children.first()
        assertEquals("酒器", wine.label)
        assertEquals(2, wine.depth)
        assertEquals(listOf("爵", "角"), wine.children.map { it.label })
        assertEquals(3, wine.children.first().depth)

        assertEquals(8, built.stats.nodeCount)
        assertEquals(3, built.stats.entryCount)
    }

    @Test
    fun `同一名物跨类多挂两条路径全部保留不并成一条`() {
        val result = ArtifactTaxonomyTree.build(
            listOf(
                record("爵", listOf("器用", "酒器", "爵"), listOf("礼制", "礼器", "爵")),
            ),
        )

        assertInstanceOf(TaxonomyTreeResult.Built::class.java, result)
        val tree = (result as TaxonomyTreeResult.Built).tree

        val paths = ArtifactTaxonomyTree.pathsOfEntry(tree, "爵")
        assertEquals(2, paths.size)
        assertEquals(listOf("器用", "酒器", "爵"), paths.first())
        assertEquals(listOf("礼制", "礼器", "爵"), paths.last())

        val firstNode = ArtifactTaxonomyTree.findNodeByPath(tree, paths.first())
        val secondNode = ArtifactTaxonomyTree.findNodeByPath(tree, paths.last())
        assertNotNull(firstNode)
        assertNotNull(secondNode)
        assertTrue("爵应同时挂在两个分支节点上", firstNode!!.entries.contains("爵"))
        assertTrue("爵应同时挂在两个分支节点上", secondNode!!.entries.contains("爵"))
    }

    @Test
    fun `前序遍历按根部类属次序展开`() {
        val result = ArtifactTaxonomyTree.build(
            listOf(
                record("爵", listOf("器用", "酒器", "爵")),
                record("璧", listOf("礼制", "礼器", "璧")),
            ),
        )
        val tree = (result as TaxonomyTreeResult.Built).tree

        val labels = ArtifactTaxonomyTree.preorder(tree).map { it.label }
        assertEquals(
            listOf("", "器用", "酒器", "爵", "礼制", "礼器", "璧"),
            labels,
        )
    }

    @Test
    fun `直属条目数只计本节点不含子孙条目`() {
        val result = ArtifactTaxonomyTree.build(
            listOf(
                record("爵", listOf("器用", "酒器", "爵")),
                record("角", listOf("器用", "酒器", "角")),
            ),
        )
        val tree = (result as TaxonomyTreeResult.Built).tree

        val vessel = ArtifactTaxonomyTree.findNodeByPath(tree, listOf("器用"))!!
        val wine = ArtifactTaxonomyTree.findNodeByPath(tree, listOf("器用", "酒器"))!!
        val jue = ArtifactTaxonomyTree.findNodeByPath(tree, listOf("器用", "酒器", "爵"))!!

        assertEquals(0, vessel.directEntryCount)
        assertEquals(0, wine.directEntryCount)
        assertEquals(1, jue.directEntryCount)
    }

    @Test
    fun `子树总数汇总本节点与全部子孙条目`() {
        val result = ArtifactTaxonomyTree.build(
            listOf(
                record("爵", listOf("器用", "酒器", "爵")),
                record("角", listOf("器用", "酒器", "角")),
                record("璧", listOf("礼制", "礼器", "璧")),
            ),
        )
        val tree = (result as TaxonomyTreeResult.Built).tree

        val vessel = ArtifactTaxonomyTree.findNodeByPath(tree, listOf("器用"))!!
        val wine = ArtifactTaxonomyTree.findNodeByPath(tree, listOf("器用", "酒器"))!!
        val rite = ArtifactTaxonomyTree.findNodeByPath(tree, listOf("礼制"))!!

        assertEquals(2, wine.subtreeEntryCount)
        assertEquals(2, vessel.subtreeEntryCount)
        assertEquals(1, rite.subtreeEntryCount)
        assertEquals(3, tree.subtreeEntryCount)
    }

    @Test
    fun `按路径反查节点命中与未命中显式区分`() {
        val result = ArtifactTaxonomyTree.build(
            listOf(record("爵", listOf("器用", "酒器", "爵"))),
        )
        val tree = (result as TaxonomyTreeResult.Built).tree

        val hit = ArtifactTaxonomyTree.findNodeByPath(tree, listOf("器用", "酒器", "爵"))
        assertNotNull(hit)
        assertEquals("爵", hit!!.label)

        val missingBranch = ArtifactTaxonomyTree.findNodeByPath(tree, listOf("器用", "兵器", "剑"))
        assertNull(missingBranch)

        val blankSegment = ArtifactTaxonomyTree.findNodeByPath(tree, listOf("器用", "  ", "爵"))
        assertNull(blankSegment)
    }

    @Test
    fun `按条目反查路径未登记条目返回空列表不猜归属`() {
        val result = ArtifactTaxonomyTree.build(
            listOf(record("爵", listOf("器用", "酒器", "爵"))),
        )
        val tree = (result as TaxonomyTreeResult.Built).tree

        assertTrue(ArtifactTaxonomyTree.pathsOfEntry(tree, "龙渊剑").isEmpty())
        assertTrue(ArtifactTaxonomyTree.pathsOfEntry(tree, "   ").isEmpty())
    }

    @Test
    fun `未归类条目挂待考节点不丢并进PartialBuilt`() {
        val result = ArtifactTaxonomyTree.build(
            listOf(
                record("爵", listOf("器用", "酒器", "爵")),
                record("佚名", emptyList()),
            ),
        )

        assertInstanceOf(TaxonomyTreeResult.PartialBuilt::class.java, result)
        val partial = result as TaxonomyTreeResult.PartialBuilt
        assertEquals(listOf("佚名"), partial.unmapped)
        assertTrue(partial.reason.isNotBlank())

        val pending = partial.tree.children.firstOrNull { it.label == ArtifactTaxonomyTree.UNCLASSIFIED_LABEL }
        assertNotNull(pending)
        assertEquals(listOf("佚名"), pending!!.entries)
        assertEquals(2, partial.tree.subtreeEntryCount)
    }

    @Test
    fun `父子成环走Cycled带回环标签链不构完整树`() {
        val result = ArtifactTaxonomyTree.build(
            listOf(
                record("爵", listOf("器用", "酒器")),
                record("角", listOf("酒器", "器用")),
            ),
        )

        assertInstanceOf(TaxonomyTreeResult.Cycled::class.java, result)
        val cycled = result as TaxonomyTreeResult.Cycled
        assertTrue(cycled.cycle.contains("器用"))
        assertTrue(cycled.cycle.contains("酒器"))
        assertTrue(cycled.reason.isNotBlank())
        assertNotNull(cycled.tree)
    }

    @Test
    fun `同父同名兄弟分支歧义走InsufficientData拒绝`() {
        val result = ArtifactTaxonomyTree.build(
            listOf(
                record("木杯", listOf("器用", "杯", "木杯")),
                record("金杯", listOf("器用", "杯", "金杯")),
            ),
        )

        assertInstanceOf(TaxonomyTreeResult.InsufficientData::class.java, result)
        val bad = result as TaxonomyTreeResult.InsufficientData
        assertTrue(bad.reason.contains("同名兄弟"))
        assertTrue(bad.reason.contains("杯"))
    }

    @Test
    fun `路径深度超三级上限走InsufficientData拒绝不截断`() {
        val result = ArtifactTaxonomyTree.build(
            listOf(record("越王句践剑", listOf("兵器", "长兵", "剑", "越王句践剑"))),
        )

        assertInstanceOf(TaxonomyTreeResult.InsufficientData::class.java, result)
        assertTrue((result as TaxonomyTreeResult.InsufficientData).reason.contains("深度超限"))
    }

    @Test
    fun `条目清单为空走InsufficientData拒绝`() {
        val result = ArtifactTaxonomyTree.build(emptyList())

        assertInstanceOf(TaxonomyTreeResult.InsufficientData::class.java, result)
        assertTrue((result as TaxonomyTreeResult.InsufficientData).reason.contains("条目为空"))
    }

    @Test
    fun `条目正名空白走InsufficientData拒绝`() {
        val result = ArtifactTaxonomyTree.build(
            listOf(TaxonomyRecord("   ", listOf(listOf("器用", "酒器", "爵")))),
        )

        assertInstanceOf(TaxonomyTreeResult.InsufficientData::class.java, result)
        assertTrue((result as TaxonomyTreeResult.InsufficientData).reason.contains("条目名为空"))
    }

    @Test
    fun `路径段空白走InsufficientData拒绝`() {
        val result = ArtifactTaxonomyTree.build(
            listOf(record("爵", listOf("器用", "  ", "爵"))),
        )

        assertInstanceOf(TaxonomyTreeResult.InsufficientData::class.java, result)
        assertTrue((result as TaxonomyTreeResult.InsufficientData).reason.contains("路径名为空"))
    }

    @Test
    fun `同一路径重复挂载走InsufficientData拒绝`() {
        val result = ArtifactTaxonomyTree.build(
            listOf(
                record("爵", listOf("器用", "酒器", "爵"), listOf("器用", "酒器", "爵")),
            ),
        )

        assertInstanceOf(TaxonomyTreeResult.InsufficientData::class.java, result)
        assertTrue((result as TaxonomyTreeResult.InsufficientData).reason.contains("重复挂载"))
    }

    @Test
    fun `同一份输入两次构树遍历序与归属确定性一致`() {
        val records = listOf(
            record("爵", listOf("器用", "酒器", "爵"), listOf("礼制", "礼器", "爵")),
            record("角", listOf("器用", "酒器", "角")),
            record("佚名", emptyList()),
        )

        val first = ArtifactTaxonomyTree.build(records)
        val second = ArtifactTaxonomyTree.build(records)

        assertInstanceOf(TaxonomyTreeResult.PartialBuilt::class.java, first)
        assertInstanceOf(TaxonomyTreeResult.PartialBuilt::class.java, second)
        val firstTree = (first as TaxonomyTreeResult.PartialBuilt).tree
        val secondTree = (second as TaxonomyTreeResult.PartialBuilt).tree

        assertEquals(
            ArtifactTaxonomyTree.preorder(firstTree).map { it.path },
            ArtifactTaxonomyTree.preorder(secondTree).map { it.path },
        )
        assertEquals(
            ArtifactTaxonomyTree.pathsOfEntry(firstTree, "爵"),
            ArtifactTaxonomyTree.pathsOfEntry(secondTree, "爵"),
        )
        assertFalse(firstTree.children.isEmpty())
    }
}
