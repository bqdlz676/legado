package io.legado.app.core.campaign

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 粮道补给线连通性与断点判定单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 锁定口径：单链贯通 → Supplied；双源冗余 → Supplied；承载瓶颈 → Shortage（缺口 = 需求 − 送达）；
 * 命门边摘除即断供 → cuts 收录；无路连通 → Cut（孤岛在册）；空表 / 端点缺失 / 容量 ≤ 0 /
 * 自环 / 源空 / 需求负 → InsufficientData，不兜底成通畅。两次求值结果一致（确定性）。
 */
class SupplyLineConnectivityTest {

    private fun node(
        id: String,
        demand: Double = 0.0,
        kind: SupplyLineConnectivity.NodeKind = SupplyLineConnectivity.NodeKind.CITY,
    ) = SupplyLineConnectivity.SupplyNode(id = id, kind = kind, demand = demand)

    private fun edge(
        from: String,
        to: String,
        capacity: Double,
        severable: Boolean = false,
        kind: SupplyLineConnectivity.EdgeKind = SupplyLineConnectivity.EdgeKind.ROAD,
    ) = SupplyLineConnectivity.SupplyEdge(
        from = from,
        to = to,
        capacity = capacity,
        severable = severable,
        kind = kind,
    )

    private fun topology(
        nodes: List<SupplyLineConnectivity.SupplyNode>,
        edges: List<SupplyLineConnectivity.SupplyEdge>,
        sources: List<String>,
    ) = SupplyLineConnectivity.SupplyTopology(nodes = nodes, edges = edges, sources = sources)

    @Test
    fun `single chain connected delivers enough to frontline`() {
        // 主路径·单链：仓—城一条路，承载高于需求，最大流满足需求 → Supplied。
        val outcome = SupplyLineConnectivity.Contract.evaluate(
            topology(
                nodes = listOf(
                    node("depot-1", kind = SupplyLineConnectivity.NodeKind.DEPOT),
                    node("fort-1", demand = 20.0),
                ),
                edges = listOf(edge("depot-1", "fort-1", capacity = 50.0)),
                sources = listOf("depot-1"),
            ),
        )
        assertTrue("单链贯通应判供足", outcome is SupplyLineConnectivity.SupplyConnectivity.Supplied)
        val supplied = outcome as SupplyLineConnectivity.SupplyConnectivity.Supplied
        assertEquals("送达量收口于需求 20", 20.0, supplied.flow, 1e-9)
        assertTrue("前线节点在册", supplied.nodes.contains("fort-1"))
    }

    @Test
    fun `two sources feeding one frontline supplied redundantly`() {
        // 主路径·双源一前：两座仓各自通路接济同一城，合计运力高于需求 → Supplied；
        // 任一路摘除仍有另一路，故无割边。
        val outcome = SupplyLineConnectivity.Contract.evaluate(
            topology(
                nodes = listOf(
                    node("depot-a", kind = SupplyLineConnectivity.NodeKind.DEPOT),
                    node("depot-b", kind = SupplyLineConnectivity.NodeKind.DEPOT),
                    node("fort-1", demand = 40.0),
                ),
                edges = listOf(
                    edge("depot-a", "fort-1", capacity = 30.0),
                    edge("depot-b", "fort-1", capacity = 30.0),
                ),
                sources = listOf("depot-a", "depot-b"),
            ),
        )
        assertTrue("双源接济应判供足", outcome is SupplyLineConnectivity.SupplyConnectivity.Supplied)
        val supplied = outcome as SupplyLineConnectivity.SupplyConnectivity.Supplied
        assertEquals("最大流收口于需求 40", 40.0, supplied.flow, 1e-9)
        assertTrue("双源冗余下不应有割边", supplied.cuts.isEmpty())
    }

    @Test
    fun `bottleneck capacity limits delivered flow and yields shortage`() {
        // 边界·承载上限：路容量 10 低于需求 30，可达但运不上去 → Shortage，缺口 20。
        val outcome = SupplyLineConnectivity.Contract.evaluate(
            topology(
                nodes = listOf(
                    node("depot-1", kind = SupplyLineConnectivity.NodeKind.DEPOT),
                    node("fort-1", demand = 30.0),
                ),
                edges = listOf(edge("depot-1", "fort-1", capacity = 10.0)),
                sources = listOf("depot-1"),
            ),
        )
        assertTrue("运力不敷应判短缺", outcome is SupplyLineConnectivity.SupplyConnectivity.Shortage)
        val shortage = outcome as SupplyLineConnectivity.SupplyConnectivity.Shortage
        assertEquals("缺口节点在册", listOf("fort-1"), shortage.nodes)
        assertEquals("逐节点缺口数 1", 1, shortage.gaps.size)
        val gap = shortage.gaps.first()
        assertEquals("需求 30", 30.0, gap.demand, 1e-9)
        assertEquals("送达 10", 10.0, gap.delivered, 1e-9)
        assertEquals("缺口 = 30 − 10 = 20", 20.0, gap.gap, 1e-9)
    }

    @Test
    fun `critical edge on single chain is recorded as cut edge`() {
        // 割边识别：仓—渡—城两段串联，摘除任一段都会断供，两段都应入 cuts。
        val outcome = SupplyLineConnectivity.Contract.evaluate(
            topology(
                nodes = listOf(
                    node("depot-1", kind = SupplyLineConnectivity.NodeKind.DEPOT),
                    node("ferry-1", kind = SupplyLineConnectivity.NodeKind.FERRY),
                    node("fort-1", demand = 15.0),
                ),
                edges = listOf(
                    edge("depot-1", "ferry-1", capacity = 40.0),
                    edge("ferry-1", "fort-1", capacity = 40.0),
                ),
                sources = listOf("depot-1"),
            ),
        )
        val supplied = outcome as SupplyLineConnectivity.SupplyConnectivity.Supplied
        assertEquals("串联两段均为命门边", 2, supplied.cuts.size)
        assertEquals("割边下标 0", 0, supplied.cuts[0].index)
        assertEquals("割边下标 1", 1, supplied.cuts[1].index)
        assertTrue("割边端点可回源", supplied.cuts.any { it.from == "ferry-1" && it.to == "fort-1" })
    }

    @Test
    fun `isolated node with no reachable source is cut`() {
        // 孤岛识别：一座城与路网无连边，分量内无源 → Cut，孤岛节点在册。
        val outcome = SupplyLineConnectivity.Contract.evaluate(
            topology(
                nodes = listOf(
                    node("depot-1", kind = SupplyLineConnectivity.NodeKind.DEPOT),
                    node("fort-1", demand = 10.0),
                    node("fort-2", demand = 8.0),
                ),
                edges = listOf(edge("depot-1", "fort-1", capacity = 30.0)),
                sources = listOf("depot-1"),
            ),
        )
        assertTrue("存在孤岛应判断供", outcome is SupplyLineConnectivity.SupplyConnectivity.Cut)
        val cut = outcome as SupplyLineConnectivity.SupplyConnectivity.Cut
        assertEquals("孤岛节点在册", listOf("fort-2"), cut.nodes)
    }

    @Test
    fun `gap split across two frontline nodes by bottleneck`() {
        // 缺口计算：两座前线城分走一条瓶颈路，按需求比例之外逐节点记缺口；本例两路各自受限。
        val outcome = SupplyLineConnectivity.Contract.evaluate(
            topology(
                nodes = listOf(
                    node("depot-1", kind = SupplyLineConnectivity.NodeKind.DEPOT),
                    node("fort-a", demand = 12.0),
                    node("fort-b", demand = 12.0),
                ),
                edges = listOf(
                    edge("depot-1", "fort-a", capacity = 5.0),
                    edge("depot-1", "fort-b", capacity = 7.0),
                ),
                sources = listOf("depot-1"),
            ),
        )
        val shortage = outcome as SupplyLineConnectivity.SupplyConnectivity.Shortage
        assertEquals("两座城均有缺口", listOf("fort-a", "fort-b"), shortage.nodes)
        val byNode = shortage.gaps.associateBy { it.nodeId }
        assertEquals("甲缺口 12 − 5 = 7", 7.0, byNode.getValue("fort-a").gap, 1e-9)
        assertEquals("乙缺口 12 − 7 = 5", 5.0, byNode.getValue("fort-b").gap, 1e-9)
    }

    @Test
    fun `zero demand node supplies with zero flow`() {
        // 需求为零：中转节点无需求，不挂超汇弧，最大流为 0，仍判 Supplied。
        val outcome = SupplyLineConnectivity.Contract.evaluate(
            topology(
                nodes = listOf(
                    node("depot-1", kind = SupplyLineConnectivity.NodeKind.DEPOT),
                    node("ferry-1", kind = SupplyLineConnectivity.NodeKind.FERRY, demand = 0.0),
                ),
                edges = listOf(edge("depot-1", "ferry-1", capacity = 20.0)),
                sources = listOf("depot-1"),
            ),
        )
        assertTrue("零需求应判供足", outcome is SupplyLineConnectivity.SupplyConnectivity.Supplied)
        val supplied = outcome as SupplyLineConnectivity.SupplyConnectivity.Supplied
        assertEquals("无需求节点则流量为 0", 0.0, supplied.flow, 1e-9)
    }

    @Test
    fun `edge endpoint missing from node table is rejected`() {
        // 边界·端点不存在：边指向节点表外的标识 → InsufficientData，不猜节点补全。
        val outcome = SupplyLineConnectivity.Contract.evaluate(
            topology(
                nodes = listOf(
                    node("depot-1", kind = SupplyLineConnectivity.NodeKind.DEPOT),
                    node("fort-1"),
                ),
                edges = listOf(edge("depot-1", "ghost-city", capacity = 20.0)),
                sources = listOf("depot-1"),
            ),
        )
        assertTrue("端点缺失应判数据不足",
            outcome is SupplyLineConnectivity.SupplyConnectivity.InsufficientData)
    }

    @Test
    fun `zero capacity edge is rejected`() {
        // 边界·承载 0：容量非正 → InsufficientData，不夹成极小容量放行。
        val outcome = SupplyLineConnectivity.Contract.evaluate(
            topology(
                nodes = listOf(
                    node("depot-1", kind = SupplyLineConnectivity.NodeKind.DEPOT),
                    node("fort-1", demand = 5.0),
                ),
                edges = listOf(edge("depot-1", "fort-1", capacity = 0.0)),
                sources = listOf("depot-1"),
            ),
        )
        assertTrue("承载 0 应判数据不足",
            outcome is SupplyLineConnectivity.SupplyConnectivity.InsufficientData)
    }

    @Test
    fun `self loop edge is rejected`() {
        // 边界·自环：端点相同 → InsufficientData，自环不参与连通分量计算。
        val outcome = SupplyLineConnectivity.Contract.evaluate(
            topology(
                nodes = listOf(
                    node("depot-1", kind = SupplyLineConnectivity.NodeKind.DEPOT),
                    node("fort-1"),
                ),
                edges = listOf(edge("depot-1", "depot-1", capacity = 20.0)),
                sources = listOf("depot-1"),
            ),
        )
        assertTrue("自环应判数据不足",
            outcome is SupplyLineConnectivity.SupplyConnectivity.InsufficientData)
    }

    @Test
    fun `empty source set is rejected`() {
        // 边界·源集合空：无后方来源 → InsufficientData，不把所有节点默认成孤岛。
        val outcome = SupplyLineConnectivity.Contract.evaluate(
            topology(
                nodes = listOf(node("fort-1", demand = 5.0)),
                edges = emptyList(),
                sources = emptyList(),
            ),
        )
        assertTrue("源空应判数据不足",
            outcome is SupplyLineConnectivity.SupplyConnectivity.InsufficientData)
    }

    @Test
    fun `negative demand is rejected`() {
        // 边界·需求为负：脏数据 → InsufficientData，不夹回 0 兜底。
        val outcome = SupplyLineConnectivity.Contract.evaluate(
            topology(
                nodes = listOf(
                    node("depot-1", kind = SupplyLineConnectivity.NodeKind.DEPOT),
                    node("fort-1", demand = -4.0),
                ),
                edges = listOf(edge("depot-1", "fort-1", capacity = 20.0)),
                sources = listOf("depot-1"),
            ),
        )
        assertTrue("需求负应判数据不足",
            outcome is SupplyLineConnectivity.SupplyConnectivity.InsufficientData)
    }

    @Test
    fun `empty node table is rejected`() {
        // 边界·节点表空：无路网可判 → InsufficientData，不默认成「无战事通畅」。
        val outcome = SupplyLineConnectivity.Contract.evaluate(
            topology(nodes = emptyList(), edges = emptyList(), sources = emptyList()),
        )
        assertTrue("节点表空应判数据不足",
            outcome is SupplyLineConnectivity.SupplyConnectivity.InsufficientData)
    }

    @Test
    fun `repeated evaluation yields identical verdict deterministically`() {
        // 确定性：同一快照两次求值，流量、缺口、割边下标必须一致；函数不依赖遍历顺序以外的隐状态。
        val snapshot = topology(
            nodes = listOf(
                node("depot-1", kind = SupplyLineConnectivity.NodeKind.DEPOT),
                node("ferry-1", kind = SupplyLineConnectivity.NodeKind.FERRY),
                node("fort-1", demand = 18.0),
            ),
            edges = listOf(
                edge("depot-1", "ferry-1", capacity = 25.0),
                edge("ferry-1", "fort-1", capacity = 12.0, severable = true),
            ),
            sources = listOf("depot-1"),
        )
        val first = SupplyLineConnectivity.Contract.evaluate(snapshot)
        val second = SupplyLineConnectivity.Contract.evaluate(snapshot)
        val firstShort = first as SupplyLineConnectivity.SupplyConnectivity.Shortage
        val secondShort = second as SupplyLineConnectivity.SupplyConnectivity.Shortage
        assertEquals("两次送达缺口一致", firstShort.gaps, secondShort.gaps)
        assertEquals("两次割边下标一致",
            firstShort.cuts.map { it.index }, secondShort.cuts.map { it.index })
        assertEquals("瓶颈送达 12", 12.0, firstShort.gaps.first().delivered, 1e-9)
    }

    @Test
    fun `severable flag is preserved on recorded critical edge`() {
        // 可截断标记随割边回源：险道 / 渡口的 severable 原值带到结论里，供上层标命门。
        val outcome = SupplyLineConnectivity.Contract.evaluate(
            topology(
                nodes = listOf(
                    node("depot-1", kind = SupplyLineConnectivity.NodeKind.DEPOT),
                    node("fort-1", demand = 10.0),
                ),
                edges = listOf(
                    edge("depot-1", "fort-1", capacity = 30.0, severable = true,
                        kind = SupplyLineConnectivity.EdgeKind.WATERWAY),
                ),
                sources = listOf("depot-1"),
            ),
        )
        val supplied = outcome as SupplyLineConnectivity.SupplyConnectivity.Supplied
        assertEquals("命门水路在册", 1, supplied.cuts.size)
        assertTrue("可截断标记保留", supplied.cuts.first().severable)
        assertEquals("边类别回源为水路",
            SupplyLineConnectivity.EdgeKind.WATERWAY, supplied.cuts.first().kind)
    }
}
