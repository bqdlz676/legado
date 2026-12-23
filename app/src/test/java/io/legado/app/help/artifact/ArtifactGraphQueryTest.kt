package io.legado.app.help.artifact

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 名物图谱「已推断边上的路径查询与邻居聚合」纯 JVM 验收（只用 org.junit + 标准库）。
 * 覆盖单 / 两 / 三跳最短路、成句、并列最短路取前三条、邻居分组、环路截断、孤立、
 * 起止未登记、边表空、未知节点、类型未登记、深图触顶、确定性、逆向句式。既有契约只读引用。
 */
class ArtifactGraphQueryTest {

    /**
     * JUnit 4.13.2 的 [org.junit.Assert] 未提供 assertInstanceOf；本私有封装保持「类型断言 + 回传实例」
     * 语义，等价 JUnit5 `Assertions.assertInstanceOf`；调用点签名与原写法一致。
     */
    private fun <T> assertInstanceOf(expected: Class<T>, actual: Any?): T {
        org.junit.Assert.assertTrue(expected.isInstance(actual))
        @Suppress("UNCHECKED_CAST")
        return actual as T
    }

    private fun edge(
        from: String,
        to: String,
        relation: String,
        direction: RelationDirection = RelationDirection.A_TO_B,
    ) = ArtifactGraphEdge(from, to, relation, direction)

    private fun path(result: ArtifactGraphQueryResult) = result as ArtifactGraphQueryResult.Path
    private fun paths(result: ArtifactGraphQueryResult) = result as ArtifactGraphQueryResult.Paths
    private fun insufficient(result: ArtifactGraphQueryResult) = result as ArtifactGraphQueryResult.InsufficientData

    @Test
    fun `单跳直边返回Path且成句为持`() {
        val nodes = listOf("曹操", "青釭剑")
        val edges = listOf(edge("曹操", "青釭剑", "HELD"))

        val result = ArtifactGraphQuery.findPath(nodes, edges, "曹操", "青釭剑")

        assertInstanceOf(ArtifactGraphQueryResult.Path::class.java, result)
        val path = path(result)
        assertEquals(1, path.steps.size)
        assertEquals("曹操 持 青釭剑", path.sentence)
    }

    @Test
    fun `两跳路径串成两步句`() {
        val nodes = listOf("湛卢", "欧冶子", "楚王")
        val edges = listOf(
            edge("湛卢", "欧冶子", "VESSEL"),
            edge("欧冶子", "楚王", "CITED"),
        )

        val result = ArtifactGraphQuery.findPath(nodes, edges, "湛卢", "楚王")

        assertInstanceOf(ArtifactGraphQueryResult.Path::class.java, result)
        val path = path(result)
        assertEquals(2, path.steps.size)
        assertTrue(path.sentence.contains("为 欧冶子 之器"))
        assertTrue(path.sentence.contains("引证 楚王"))
    }

    @Test
    fun `三跳路径长度为三`() {
        val nodes = listOf("甲", "乙", "丙", "丁")
        val edges = listOf(
            edge("甲", "乙", "HELD"),
            edge("乙", "丙", "CO_OCCUR"),
            edge("丙", "丁", "CITED"),
        )

        val result = ArtifactGraphQuery.findPath(nodes, edges, "甲", "丁")

        assertInstanceOf(ArtifactGraphQueryResult.Path::class.java, result)
        assertEquals(3, path(result).steps.size)
    }

    @Test
    fun `唯一最短路整句逐字回读两端名物`() {
        val nodes = listOf("嵇康", "广陵散")
        val edges = listOf(edge("嵇康", "广陵散", "CITED"))

        val result = ArtifactGraphQuery.findPath(nodes, edges, "嵇康", "广陵散")

        assertInstanceOf(ArtifactGraphQueryResult.Path::class.java, result)
        assertEquals("嵇康 引证 广陵散", path(result).sentence)
    }

    @Test
    fun `三条并列最短路取前三条并逐条标长度`() {
        val nodes = listOf("A", "B", "C", "D", "G")
        val edges = listOf(
            edge("A", "B", "HELD"), edge("B", "D", "HELD"), edge("A", "C", "HELD"),
            edge("C", "D", "HELD"), edge("A", "G", "HELD"), edge("G", "D", "HELD"),
        )

        val result = ArtifactGraphQuery.findPath(nodes, edges, "A", "D")

        assertInstanceOf(ArtifactGraphQueryResult.Paths::class.java, result)
        val candidates = paths(result).candidates
        assertEquals(3, candidates.size)
        candidates.forEach { assertEquals(2, it.length) }
        assertEquals(candidates.size, candidates.distinctBy { it.sentence }.size)
    }

    @Test
    fun `两跳邻居按关系类型分桶并带回跳数`() {
        val nodes = listOf("A", "B", "C", "D")
        val edges = listOf(
            edge("A", "B", "HELD"),
            edge("A", "C", "HELD"),
            edge("A", "D", "CITED"),
        )

        val result = ArtifactGraphQuery.neighbors(nodes, edges, "A")

        assertInstanceOf(ArtifactNeighborResult.Grouped::class.java, result)
        val grouped = result as ArtifactNeighborResult.Grouped
        assertEquals(3, grouped.totalReached)
        val heldBucket = grouped.groups.first { it.relation == "HELD" }
        val citedBucket = grouped.groups.first { it.relation == "CITED" }
        assertEquals(listOf("B", "C"), heldBucket.neighbors.map { it.name })
        assertEquals(listOf("D"), citedBucket.neighbors.map { it.name })
        heldBucket.neighbors.forEach { assertEquals(1, it.hops) }
    }

    @Test
    fun `环路内查询不无限循环且回读环路依据`() {
        val nodes = listOf("A", "B", "C", "D", "E")
        val edges = listOf(
            edge("A", "B", "HELD"),
            edge("B", "C", "HELD"),
            edge("C", "A", "HELD"),
            edge("D", "E", "CO_OCCUR"),
        )

        val result = ArtifactGraphQuery.findPath(nodes, edges, "A", "D")

        assertInstanceOf(ArtifactGraphQueryResult.Disconnected::class.java, result)
        val disconnected = result as ArtifactGraphQueryResult.Disconnected
        assertTrue(disconnected.reason.contains("环路"))
    }

    @Test
    fun `孤立节点单列Isolated`() {
        val nodes = listOf("孤木", "铜雀台", "曹操")
        val edges = listOf(edge("铜雀台", "曹操", "CO_OCCUR"))

        val result = ArtifactGraphQuery.findPath(nodes, edges, "孤木", "曹操")

        assertInstanceOf(ArtifactGraphQueryResult.Isolated::class.java, result)
        assertEquals("孤木", (result as ArtifactGraphQueryResult.Isolated).node)
    }

    @Test
    fun `起点未登记返回Disconnected并记依据`() {
        val nodes = listOf("曹操", "青釭剑")
        val edges = listOf(edge("曹操", "青釭剑", "HELD"))

        val result = ArtifactGraphQuery.findPath(nodes, edges, "不存在的人", "青釭剑")

        assertInstanceOf(ArtifactGraphQueryResult.Disconnected::class.java, result)
        assertTrue((result as ArtifactGraphQueryResult.Disconnected).reason.contains("起点"))
    }

    @Test
    fun `终点未登记返回Disconnected并记依据`() {
        val nodes = listOf("曹操", "青釭剑")
        val edges = listOf(edge("曹操", "青釭剑", "HELD"))

        val result = ArtifactGraphQuery.findPath(nodes, edges, "曹操", "不存在的剑")

        assertInstanceOf(ArtifactGraphQueryResult.Disconnected::class.java, result)
        assertTrue((result as ArtifactGraphQueryResult.Disconnected).reason.contains("终点"))
    }

    @Test
    fun `边表为空返回InsufficientData`() {
        val result = ArtifactGraphQuery.findPath(listOf("曹操", "青釭剑"), emptyList(), "曹操", "青釭剑")
        assertInstanceOf(ArtifactGraphQueryResult.InsufficientData::class.java, result)
        assertTrue(insufficient(result).reason.contains("边表为空"))
    }

    @Test
    fun `边指向未知节点返回InsufficientData`() {
        val nodes = listOf("曹操", "青釭剑")
        val edges = listOf(edge("曹操", "未登记物", "HELD"))

        val result = ArtifactGraphQuery.findPath(nodes, edges, "曹操", "青釭剑")

        assertInstanceOf(ArtifactGraphQueryResult.InsufficientData::class.java, result)
        assertTrue(insufficient(result).reason.contains("未登记节点"))
    }

    @Test
    fun `关系类型未登记返回InsufficientData`() {
        val nodes = listOf("曹操", "青釭剑")
        val edges = listOf(edge("曹操", "青釭剑", "FLY"))

        val result = ArtifactGraphQuery.findPath(nodes, edges, "曹操", "青釭剑")

        assertInstanceOf(ArtifactGraphQueryResult.InsufficientData::class.java, result)
        assertTrue(insufficient(result).reason.contains("未登记"))
    }

    @Test
    fun `深图超出跳数上限按环路过长截断`() {
        val nodes = (0..9).map { "N$it" }
        val edges = (0..8).map { edge("N$it", "N${it + 1}", "HELD") }

        val result = ArtifactGraphQuery.findPath(nodes, edges, "N0", "N9")

        assertInstanceOf(ArtifactGraphQueryResult.InsufficientData::class.java, result)
        assertTrue(insufficient(result).reason.contains("跳数"))
    }

    @Test
    fun `同输入两次查询结果逐句相同`() {
        val nodes = listOf("A", "B", "C", "D")
        val edges = listOf(
            edge("A", "B", "HELD"), edge("B", "D", "HELD"),
            edge("A", "C", "HELD"), edge("C", "D", "HELD"),
        )
        val first = ArtifactGraphQuery.findPath(nodes, edges, "A", "D")
        val second = ArtifactGraphQuery.findPath(nodes, edges, "A", "D")

        assertEquals(first::class, second::class)
        assertEquals(
            paths(first).candidates.map { it.sentence },
            paths(second).candidates.map { it.sentence },
        )
    }

    @Test
    fun `逆向行走句式取reverse模板成句持于`() {
        val nodes = listOf("青釭剑", "曹操")
        val edges = listOf(edge("曹操", "青釭剑", "HELD", RelationDirection.MUTUAL))

        val result = ArtifactGraphQuery.findPath(nodes, edges, "青釭剑", "曹操")

        assertInstanceOf(ArtifactGraphQueryResult.Path::class.java, result)
        assertEquals("青釭剑 持于 曹操", path(result).sentence)
    }

    @Test
    fun `邻居锚点孤立返回Isolated`() {
        val nodes = listOf("孤木", "铜雀台", "曹操")
        val edges = listOf(edge("铜雀台", "曹操", "CO_OCCUR"))

        val result = ArtifactGraphQuery.neighbors(nodes, edges, "孤木")

        assertInstanceOf(ArtifactNeighborResult.Isolated::class.java, result)
        assertEquals("孤木", (result as ArtifactNeighborResult.Isolated).node)
    }
}
