package io.legado.app.core.a2.batch2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * batch2 三包件（BatchPlanner / DependencyOrderer / SchedulingStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：按影响面分批、批内上限夹取；空批/超批/非法显式出口；
 * 拓扑排序依赖在前、环路拆环兜底；两路计数互不串账。
 */
class Batch2Test {

    private fun planner(batchSize: Int = 3, maxBatches: Int = 4) =
        BatchPlanner(maxBatchSize = batchSize, maxBatches = maxBatches)

    private fun entry(key: String, impact: Int, deps: List<String> = emptyList()) =
        ChangeEntry(key = key, impact = impact, dependsOn = deps)

    /** 正常：条目按单批上限切块，全部排入，出口 SCHEDULED。 */
    @Test
    fun scheduledNormalBatches() {
        val entries = (1..9).map { entry("e$it", impact = it) }
        val bundle = planner(batchSize = 3, maxBatches = 4).plan(entries)
        assertEquals(BatchExit.SCHEDULED, bundle.exit)
        assertEquals(3, bundle.batches.size)
        assertEquals(3, bundle.batches[0].size)
        assertTrue(bundle.dropped.isEmpty())
    }

    /** 正常：同批内按影响面降序落位，高权重条目占首批首位。 */
    @Test
    fun orderedByImpactDesc() {
        val bundle = planner().plan(
            listOf(entry("low", 1), entry("high", 5), entry("mid", 3)),
        )
        assertEquals("high", bundle.batches.first().first().key)
        assertEquals(5, bundle.batches.first().first().impact)
    }

    /** 边界：空入集走 EMPTY 显式出口，不出空批次列表。 */
    @Test
    fun emptyEntryListExitEmpty() {
        val bundle = planner().plan(emptyList())
        assertEquals(BatchExit.EMPTY, bundle.exit)
        assertTrue(bundle.batches.isEmpty())
        assertTrue(bundle.dropped.isEmpty())
    }

    /** 超批：所需批数越过批次上限，尾部条目截出到 dropped，出口 OVER_CAPPED。 */
    @Test
    fun overCappedDropsTail() {
        val entries = (1..9).map { entry("e$it", impact = it) }
        val bundle = planner(batchSize = 3, maxBatches = 2).plan(entries)
        assertEquals(BatchExit.OVER_CAPPED, bundle.exit)
        assertEquals(2, bundle.batches.size)
        assertEquals(3, bundle.dropped.size)
    }

    /** 非法：键为空判 Invalid，断言不抛异常并带原因。 */
    @Test
    fun blankKeyInvalid() {
        val bundle = planner().plan(listOf(entry("  ", impact = 2)))
        assertEquals(BatchExit.INVALID, bundle.exit)
        assertTrue(!bundle.invalidReason.isNullOrEmpty())
    }

    /** 非法：影响面为负判 Invalid，不把负权重带进排序。 */
    @Test
    fun negativeImpactInvalid() {
        val bundle = planner().plan(listOf(entry("x", impact = -1)))
        assertEquals(BatchExit.INVALID, bundle.exit)
    }

    /** 非法：依赖清单含空键判 Invalid，脏依赖不进拓扑支路。 */
    @Test
    fun blankDependencyInvalid() {
        val bundle = planner().plan(listOf(entry("x", 2, deps = listOf("  "))))
        assertEquals(BatchExit.INVALID, bundle.exit)
    }

    /** 统计：调度内核快照记录批次数与排入条目数，截尾计数归超批支路。 */
    @Test
    fun plannerStatsCountPlaced() {
        val p = planner(batchSize = 3, maxBatches = 4)
        p.plan((1..9).map { entry("e$it", it) })
        val stats = p.snapshot()
        assertEquals(9L, stats.placed)
        assertEquals(3L, stats.batches)
        assertEquals(0L, stats.dropped)
    }

    /** 正常：拓扑排序把被依赖条目排在依赖者之前。 */
    @Test
    fun dependencyOrderPutsDepFirst() {
        val orderer = DependencyOrderer()
        val result = orderer.order(
            listOf(entry("a", 3, deps = listOf("b")), entry("b", 2)),
        )
        assertEquals("b", result.ordered.first().key)
        assertEquals("a", result.ordered.last().key)
        assertEquals(0, result.cycles)
    }

    /** 边界：依赖指向未入集键，计未解析依赖但本轮按软依赖放过。 */
    @Test
    fun missingDependencyCountedUnresolved() {
        val orderer = DependencyOrderer()
        val result = orderer.order(listOf(entry("a", 3, deps = listOf("ghost"))))
        assertEquals(1, result.unresolvedDeps)
        assertEquals("a", result.ordered.first().key)
    }

    /** 环路：互依赖条目拆环补齐，环路条数计入，回执条目不丢。 */
    @Test
    fun cycleBrokenByFallback() {
        val orderer = DependencyOrderer()
        val result = orderer.order(
            listOf(entry("a", 3, deps = listOf("b")), entry("b", 2, deps = listOf("a"))),
        )
        assertEquals(2, result.cycles)
        assertEquals(2, result.ordered.size)
    }

    /** 统计：排序支路快照记录环路与未解析计数，分批计数归内核侧。 */
    @Test
    fun ordererStatsKeepTopologyAccounts() {
        val orderer = DependencyOrderer()
        orderer.order(
            listOf(
                entry("a", 3, deps = listOf("b", "ghost")),
                entry("b", 2, deps = listOf("a")),
            ),
        )
        val stats = orderer.snapshot()
        assertTrue(stats.cycles > 0L)
        assertEquals(1L, stats.unresolved)
        assertEquals(0L, stats.batches)
    }

    /** 边界：同影响面保留入集顺序，不被排序抖动改写。 */
    @Test
    fun equalImpactKeepsInputOrder() {
        val bundle = planner().plan(listOf(entry("x", 4), entry("y", 4), entry("z", 4)))
        val keys = bundle.batches.first().map { it.key }
        assertEquals(listOf("x", "y", "z"), keys)
    }

    /** 对账：超批截尾清单与快照 dropped 计数一致，入集总量守恒。 */
    @Test
    fun droppedListMatchesSnapshot() {
        val p = planner(batchSize = 3, maxBatches = 1)
        val bundle = p.plan((1..5).map { entry("e$it", it) })
        assertEquals(2, bundle.dropped.size)
        val stats = p.snapshot()
        assertEquals(stats.dropped.toInt(), bundle.dropped.size)
        assertEquals(5L, stats.accountedEntries)
    }

    /** 对账：内核快照不含拓扑痕迹，排序快照不含分批计数，两路不串账。 */
    @Test
    fun twoSidesKeepSeparateAccounts() {
        val p = planner(batchSize = 3, maxBatches = 2)
        p.plan((1..6).map { entry("e$it", it) })
        val orderer = DependencyOrderer()
        orderer.order(
            listOf(entry("a", 3, deps = listOf("b")), entry("b", 2, deps = listOf("a"))),
        )
        val plannerStats = p.snapshot()
        val ordererStats = orderer.snapshot()
        assertEquals(0L, plannerStats.cycles)
        assertEquals(0L, plannerStats.unresolved)
        assertEquals(0L, ordererStats.batches)
        assertEquals(0L, ordererStats.placed)
    }
}
