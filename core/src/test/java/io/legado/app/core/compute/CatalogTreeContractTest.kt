package io.legado.app.core.compute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [CatalogTreeContract] 目录树层级归一、补虚、重名加序、折叠可见行、过滤祖先链与分页窗口单测
 * （纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：标准三层归树、跳级补虚、同级重名加序、指定节点折叠、仅展开一层、
 * 过滤保留祖先链、悬空倒退不可解、空目录数据不足、首行层级从 2 起补根链、三连重名、分页切片、
 * 确定性、全收起仅根可见、过滤无命中、负层级不可解、空白标题不可解；每条用例标注「改坏哪条
 * 规则会让它红」。
 */
class CatalogTreeContractTest {

    /** 造一条目录扁平行：层级与下标显式传入，标题不做归一化（归一归内核）。 */
    private fun row(title: String, level: Int, offset: Int): CatalogTreeContract.CatalogRow =
        CatalogTreeContract.CatalogRow(title = title, level = level, sourceOffset = offset)

    /** 取 Built 分支结果；非 Built 态直接红，避免空断言。 */
    private fun asBuilt(result: CatalogTreeContract.CatalogTreeResult): CatalogTreeContract.CatalogTreeResult.Built {
        assertTrue(result is CatalogTreeContract.CatalogTreeResult.Built)
        return result as CatalogTreeContract.CatalogTreeResult.Built
    }

    /** 取 Repaired 分支结果；非 Repaired 态直接红，避免空断言。 */
    private fun asRepaired(result: CatalogTreeContract.CatalogTreeResult): CatalogTreeContract.CatalogTreeResult.Repaired {
        assertTrue(result is CatalogTreeContract.CatalogTreeResult.Repaired)
        return result as CatalogTreeContract.CatalogTreeResult.Repaired
    }

    /** 取 Unresolvable 分支结果；非该态直接红。 */
    private fun asUnresolvable(result: CatalogTreeContract.CatalogTreeResult): CatalogTreeContract.CatalogTreeResult.Unresolvable {
        assertTrue(result is CatalogTreeContract.CatalogTreeResult.Unresolvable)
        return result as CatalogTreeContract.CatalogTreeResult.Unresolvable
    }

    /** 递归收集树内全部节点标题（前序），供确定性对照。 */
    private fun allTitles(nodes: List<CatalogTreeContract.TreeNode>): List<String> =
        nodes.flatMap { listOf(it.title) + allTitles(it.children) }

    @Test
    fun `标准三层目录归一成父子孙树`() {
        // 红点：层级挂错父级 / 子级顺序颠倒，树深度或标题断言红。
        val rows = listOf(
            row("卷一", 0, 0),
            row("篇一", 1, 1),
            row("第一章", 2, 2),
        )
        val built = asBuilt(CatalogTreeContract.build(rows))
        assertEquals(1, built.tree.roots.size)
        val root = built.tree.roots.first()
        assertEquals("卷一", root.title)
        assertEquals(1, root.children.size)
        val middle = root.children.first()
        assertEquals("篇一", middle.title)
        assertEquals(1, middle.children.size)
        assertEquals("第一章", middle.children.first().title)
        assertEquals(listOf("卷一", "篇一", "第一章"), built.visible.map { it.title })
    }

    @Test
    fun `层级跳级补出中间骨架虚节点`() {
        // 红点：跳级缺层被静默挂到错误父级，或补虚记录缺失，虚节点层级 / 标记断言红。
        val rows = listOf(
            row("卷一", 0, 0),
            row("第一章", 2, 1),
        )
        val repaired = asRepaired(CatalogTreeContract.build(rows))
        assertEquals(1, repaired.repairs.count { it.kind == CatalogTreeContract.RepairKind.FilledGap })
        val middle = repaired.tree.roots.first().children.first()
        assertTrue(middle.isVirtual)
        assertEquals(1, middle.level)
        assertEquals("第一章", middle.children.first().title)
        assertTrue(repaired.visible.any { it.isVirtual })
    }

    @Test
    fun `同级重名第二条追加序号后缀`() {
        // 红点：重名未加序直接并列，或首条被改名，标题序列与改名记录断言红。
        val rows = listOf(
            row("甲", 0, 0),
            row("甲", 0, 1),
        )
        val repaired = asRepaired(CatalogTreeContract.build(rows))
        assertEquals(1, repaired.repairs.count { it.kind == CatalogTreeContract.RepairKind.Renamed })
        assertEquals(listOf("甲", "甲·二"), repaired.visible.map { it.title })
    }

    @Test
    fun `按 id 收起节点其子级整段隐藏`() {
        // 红点：折叠态未参与可见行计算，子级仍出现在可见序列，行数断言红。
        val rows = listOf(
            row("卷一", 0, 0),
            row("篇一", 1, 1),
            row("篇二", 1, 2),
        )
        val built = asBuilt(
            CatalogTreeContract.build(
                rows,
                mode = CatalogTreeContract.ExpandMode.ByIds(setOf("r0")),
            ),
        )
        assertEquals(1, built.visible.size)
        assertEquals("卷一", built.visible.first().title)
        assertTrue(built.visible.first().collapsed)
    }

    @Test
    fun `仅展开一层根与直接子级可见孙级隐藏`() {
        // 红点：一层展开口径退化为全展开或全收起，孙级「第一章」可见 / 子级缺失断言红。
        val rows = listOf(
            row("卷一", 0, 0),
            row("篇一", 1, 1),
            row("第一章", 2, 2),
        )
        val built = asBuilt(
            CatalogTreeContract.build(rows, mode = CatalogTreeContract.ExpandMode.ExpandedFirstLevel),
        )
        assertEquals(listOf("卷一", "篇一"), built.visible.map { it.title })
        assertTrue(built.visible.none { it.title == "第一章" })
    }

    @Test
    fun `过滤命中保留命中节点全部祖先链`() {
        // 红点：过滤只留命中节点丢祖先，或祖先链被截断，可见标题序列断言红。
        val rows = listOf(
            row("卷一", 0, 0),
            row("篇一", 1, 1),
            row("寻章", 2, 2),
        )
        val built = asBuilt(CatalogTreeContract.build(rows, query = "寻"))
        assertEquals(listOf("卷一", "篇一", "寻章"), built.visible.map { it.title })
        assertEquals(1, built.hitCount)
    }

    @Test
    fun `相邻同级并列子级各挂本父级`() {
        // 红点：并列子级挂错父级或次序颠倒，根级数量 / 子级归属断言红。
        val rows = listOf(
            row("甲", 0, 0),
            row("乙", 1, 1),
            row("丙", 0, 2),
            row("丁", 0, 3),
            row("戊", 1, 4),
        )
        val built = asBuilt(CatalogTreeContract.build(rows))
        val roots = built.tree.roots
        assertEquals(listOf("甲", "丙", "丁"), roots.map { it.title })
        assertEquals(listOf("乙"), roots[0].children.map { it.title })
        assertEquals(listOf("戊"), roots[2].children.map { it.title })
    }

    @Test
    fun `空目录返回数据不足分支`() {
        // 红点：空表被压成空树 Built，上层空态分支收不到 InsufficientData，本断言红。
        val result = CatalogTreeContract.build(emptyList())
        assertTrue(result is CatalogTreeContract.CatalogTreeResult.InsufficientData)
        assertTrue((result as CatalogTreeContract.CatalogTreeResult.InsufficientData).reason.contains("空"))
    }

    @Test
    fun `首行层级从2起补根链虚节点`() {
        // 红点：首行高层级被当成顶层挂到 roots，或根链只补一层，虚节点层级链断言红。
        val rows = listOf(row("正文", 2, 0))
        val repaired = asRepaired(CatalogTreeContract.build(rows))
        assertEquals(2, repaired.repairs.count { it.kind == CatalogTreeContract.RepairKind.FilledGap })
        val root = repaired.tree.roots.first()
        assertTrue(root.isVirtual)
        assertEquals(0, root.level)
        val middle = root.children.first()
        assertTrue(middle.isVirtual)
        assertEquals(1, middle.level)
        assertEquals("正文", middle.children.first().title)
    }

    @Test
    fun `三连同级重名逐条加中文序号`() {
        // 红点：第三条未加序 / 序号口径错位，标题序列与改名记录条数断言红。
        val rows = listOf(
            row("章一", 0, 0),
            row("章一", 0, 1),
            row("章一", 0, 2),
        )
        val repaired = asRepaired(CatalogTreeContract.build(rows))
        assertEquals(2, repaired.repairs.count { it.kind == CatalogTreeContract.RepairKind.Renamed })
        assertEquals(listOf("章一", "章一·二", "章一·三"), repaired.visible.map { it.title })
    }

    @Test
    fun `超长目录按分页窗口切片`() {
        // 红点：分页未切片返回全量，或起止下标错位，窗口口径与首行来源下标断言红。
        val rows = (0 until 25).map { row("第${it}章", 0, it) }
        val built = asBuilt(CatalogTreeContract.build(rows, page = 1, pageSize = 10))
        assertEquals(25, built.window.totalVisible)
        assertEquals(10, built.window.startIndex)
        assertEquals(20, built.window.endIndex)
        assertEquals(10, built.visible.size)
        assertEquals(10, built.visible.first().sourceOffset)
    }

    @Test
    fun `同输入两次构建树与可见序列确定性一致`() {
        // 红点：排序 / id 依赖遍历序或哈希，两次调用顺序或标题不一致，本断言红。
        val rows = listOf(
            row("卷一", 0, 0),
            row("甲", 1, 1),
            row("乙", 1, 2),
            row("卷二", 0, 3),
            row("丙", 2, 4),
        )
        fun snapshot(result: CatalogTreeContract.CatalogTreeResult): Triple<List<String>, List<String>, List<String>> {
            val (tree, visible) = asBuiltOrRepaired(result)
            return Triple(allTitles(tree.roots), visible.map { it.nodeId }, visible.map { it.title })
        }
        val first = snapshot(CatalogTreeContract.build(rows))
        val second = snapshot(CatalogTreeContract.build(rows))
        assertEquals(first.first, second.first)
        assertEquals(first.second, second.second)
        assertEquals(first.third, second.third)
    }

    /** 取 Built / Repaired 任一建成态；两者均带 tree 与 visible 供一致性比对。 */
    private fun asBuiltOrRepaired(
        result: CatalogTreeContract.CatalogTreeResult,
    ): Pair<CatalogTreeContract.CatalogTree, List<CatalogTreeContract.TreeRowView>> {
        return when (result) {
            is CatalogTreeContract.CatalogTreeResult.Built -> result.tree to result.visible
            is CatalogTreeContract.CatalogTreeResult.Repaired -> result.tree to result.visible
            else -> error("应建成树，实得 $result")
        }
    }

    @Test
    fun `全部收起时仅根级节点可见`() {
        // 红点：全收起口径漏隐藏子孙，子级出现在可见序列，行数断言红。
        val rows = listOf(
            row("卷一", 0, 0),
            row("篇一", 1, 1),
            row("第一章", 2, 2),
        )
        val built = asBuilt(CatalogTreeContract.build(rows, mode = CatalogTreeContract.ExpandMode.AllCollapsed))
        assertEquals(1, built.visible.size)
        assertEquals("卷一", built.visible.first().title)
        assertTrue(built.visible.first().collapsed)
    }

    @Test
    fun `过滤无命中返回空可见序列`() {
        // 红点：无命中被降级成全量展示，可见序列非空，本断言红。
        val rows = listOf(
            row("卷一", 0, 0),
            row("篇一", 1, 1),
        )
        val built = asBuilt(CatalogTreeContract.build(rows, query = "不存在的检索词"))
        assertTrue(built.visible.isEmpty())
        assertEquals(0, built.hitCount)
    }

    @Test
    fun `负层级判不可解并报出行下标`() {
        // 红点：负层级被按 0 层级兜底建成树，本断言拿到建成态即红。
        val rows = listOf(row("甲", -1, 0))
        val unresolvable = asUnresolvable(CatalogTreeContract.build(rows))
        assertEquals(0, unresolvable.offset)
        assertTrue(unresolvable.reason.contains("负"))
    }

    @Test
    fun `空白标题行判不可解`() {
        // 红点：空白标题被静默兜底成占位节点入树，本断言拿到建成态即红。
        val rows = listOf(row("   ", 0, 0))
        val unresolvable = asUnresolvable(CatalogTreeContract.build(rows))
        assertEquals(0, unresolvable.offset)
        assertTrue(unresolvable.reason.contains("标题"))
    }
}
