package io.legado.app.core.battle.sim

import io.legado.app.core.battle.sim.round.RoundAggregator
import io.legado.app.core.battle.sim.round.RoundNote
import io.legado.app.core.battle.sim.round.RoundReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 一回合战果汇总单测（纯 JVM，只用 org.junit，不引平台类型）。
 *
 * 断言回源生产件口径：多路战果合并、按阵营聚合、留痕计数、空回合显式空态、非法输入阻断不抛；
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class RoundTest {

    /** 战果路径便捷构造。 */
    private fun path(
        aId: String,
        aName: String,
        lossA: Double,
        bId: String,
        bName: String,
        lossB: Double,
    ) = RoundReport.RoundPath(
        factionAId = aId,
        factionAName = aName,
        lossA = lossA,
        factionBId = bId,
        factionBName = bName,
        lossB = lossB,
    )

    /** 汇总便捷入口：时间戳固定入参，避免测试依赖系统钟。 */
    private fun aggregate(
        paths: List<RoundReport.RoundPath>,
        round: Int = 1,
    ) = RoundAggregator.aggregate(round, paths, 12345L)

    /** 空回合给明确空态；改坏会靠空列表让上层猜「是否无战事」。 */
    @Test
    fun emptyPaths_giveExplicitEmptyState() {
        val result = aggregate(emptyList())
        assertTrue("空路径应正常汇总为空态", result is RoundReport.Summarized)
        val summary = result as RoundReport.Summarized
        assertTrue("空态标记为真", summary.empty)
        assertEquals("空回合交手次数为 0", 0, summary.fightCount)
        assertTrue("空回合阵营表为空", summary.factions.isEmpty())
        assertTrue("应记空回合留痕", summary.notes.contains(RoundNote.EmptyRoundState))
    }

    /** 单路路径双方阵营各自入账；改坏聚合会只记一方。 */
    @Test
    fun singlePath_aggregatesBothFactions() {
        val result = aggregate(listOf(path("red", "红军", 10.0, "blue", "蓝军", 5.0)))
        val summary = result as RoundReport.Summarized
        assertEquals("交手次数 = 路径数", 1, summary.fightCount)
        assertEquals("双方各一条汇总", 2, summary.factions.size)
        val red = summary.factions.first { it.factionId == "red" }
        assertEquals("红军折损 10", 10.0, red.losses, 1e-9)
    }

    /** 多路同阵营战果合并：折损累加、交手次数累加；改坏会按路径重复立条目。 */
    @Test
    fun multiplePaths_sameFactionMerged() {
        val result = aggregate(
            listOf(
                path("red", "红军", 10.0, "blue", "蓝军", 5.0),
                path("red", "红军", 20.0, "blue", "蓝军", 15.0),
                path("red", "红军", 8.0, "green", "绿军", 4.0),
            ),
        )
        val summary = result as RoundReport.Summarized
        val red = summary.factions.first { it.factionId == "red" }
        val blue = summary.factions.first { it.factionId == "blue" }
        assertEquals("红军三路折损累加", 38.0, red.losses, 1e-9)
        assertEquals("红军交手次数 = 3", 3, red.fights)
        assertEquals("蓝军两路折损累加", 20.0, blue.losses, 1e-9)
    }

    /** 多于一路才记多路合并留痕；改坏会单路也凑合并留痕。 */
    @Test
    fun multiplePaths_mergeNoteRecorded() {
        val result = aggregate(
            listOf(
                path("red", "红军", 10.0, "blue", "蓝军", 5.0),
                path("red", "红军", 20.0, "blue", "蓝军", 15.0),
            ),
        )
        val summary = result as RoundReport.Summarized
        assertTrue("多路应记合并留痕", summary.notes.contains(RoundNote.MultiplePathsMerged))
    }

    /** 按阵营聚合留痕；改坏会跳过聚合直接平铺路径。 */
    @Test
    fun factionAggregated_noteRecorded() {
        val result = aggregate(listOf(path("red", "红军", 10.0, "blue", "蓝军", 5.0)))
        val summary = result as RoundReport.Summarized
        assertTrue("应记阵营聚合留痕", summary.notes.contains(RoundNote.FactionAggregated))
    }

    /** 留痕计数表逐条记账；改坏会只给列表不给计数。 */
    @Test
    fun traceCountRecorded_noteAndCount() {
        val result = aggregate(listOf(path("red", "红军", 10.0, "blue", "蓝军", 5.0)))
        val summary = result as RoundReport.Summarized
        assertTrue("应记计数留痕", summary.notes.contains(RoundNote.TraceCountRecorded))
        assertEquals("计数表中计数留痕为 1", 1, summary.noteCounts[RoundNote.TraceCountRecorded])
    }

    /** 空白阵营标识阻断；改坏会把无名战果并入汇总表。 */
    @Test
    fun blankFactionId_blocked() {
        val result = aggregate(listOf(path(" ", "无名", 10.0, "blue", "蓝军", 5.0)))
        assertTrue("空白标识应阻断", result is RoundReport.Blocked)
        assertTrue("应记空白标识留痕", (result as RoundReport.Blocked).notes.contains(RoundNote.BlankFactionId))
    }

    /** 负折损阻断；改坏会把凭空增兵当折损入账。 */
    @Test
    fun negativeLoss_blocked() {
        val result = aggregate(listOf(path("red", "红军", -3.0, "blue", "蓝军", 5.0)))
        assertTrue("负折损应阻断", result is RoundReport.Blocked)
        assertTrue("应记负折损留痕", (result as RoundReport.Blocked).notes.contains(RoundNote.NegativeLoss))
    }

    /** 负回合号阻断；改坏会钳到 0 继续汇总。 */
    @Test
    fun negativeRound_blocked() {
        val result = aggregate(
            listOf(path("red", "红军", 10.0, "blue", "蓝军", 5.0)),
            round = -1,
        )
        assertTrue("负回合号应阻断", result is RoundReport.Blocked)
        assertTrue("应记回合号非法留痕", (result as RoundReport.Blocked).notes.contains(RoundNote.InvalidRound))
    }

    /** 交手次数等于路径数；改坏会把同阵营交手次数算进路径总数。 */
    @Test
    fun fightCount_equalsPathCount() {
        val result = aggregate(
            listOf(
                path("red", "红军", 10.0, "blue", "蓝军", 5.0),
                path("red", "红军", 20.0, "green", "绿军", 4.0),
                path("blue", "蓝军", 6.0, "green", "绿军", 2.0),
            ),
        )
        val summary = result as RoundReport.Summarized
        assertEquals("三路路径交手次数 = 3", 3, summary.fightCount)
    }

    /** 空回合留痕同样进计数表；改坏会空态不计账。 */
    @Test
    fun emptyRound_noteCountTallied() {
        val result = aggregate(emptyList())
        val summary = result as RoundReport.Summarized
        assertEquals("空回合留痕计数为 1", 1, summary.noteCounts[RoundNote.EmptyRoundState])
    }

    /** 阵营名取首个非空白登记；改坏会被后到的空名覆盖成无名。 */
    @Test
    fun factionName_firstNonblankKept() {
        val result = aggregate(
            listOf(
                path("red", "红军", 10.0, "blue", "蓝军", 5.0),
                path("red", "", 20.0, "blue", "蓝军", 15.0),
            ),
        )
        val summary = result as RoundReport.Summarized
        val red = summary.factions.first { it.factionId == "red" }
        assertEquals("保留首个非空白阵营名", "红军", red.factionName)
    }
}
