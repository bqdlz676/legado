package io.legado.app.core.host.heatcell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [HeatCellHost] 与 [HeatCellStats] 单测（纯 JVM，只用 org.junit）。
 * 断言回源：档位阈值 0/500/2000/6000/12000；空白日 words<=0；完成率整除截断；四态不许 null。
 * 每条用例标注改坏哪条规则会让它红。
 */
class HeatCellHostTest {

    private val host = HeatCellHost()

    @Test
    fun `档位 0 边界 0 字落档 0`() {
        assertEquals(0, host.levelOf(0))
    }

    @Test
    fun `档位 0 上界 499 仍落档 0`() {
        assertEquals(0, host.levelOf(499))
    }

    @Test
    fun `档位 1 下界 500 落档 1`() {
        assertEquals(1, host.levelOf(500))
    }

    @Test
    fun `档位 1 上界 1999 落档 1`() {
        assertEquals(1, host.levelOf(1999))
    }

    @Test
    fun `档位 2 下界 2000 落档 2`() {
        assertEquals(2, host.levelOf(2000))
    }

    @Test
    fun `档位 2 上界 5999 落档 2`() {
        assertEquals(2, host.levelOf(5999))
    }

    @Test
    fun `档位 3 下界 6000 落档 3`() {
        assertEquals(3, host.levelOf(6000))
    }

    @Test
    fun `档位 3 上界 11999 落档 3`() {
        assertEquals(3, host.levelOf(11999))
    }

    @Test
    fun `档位 4 下界 12000 落档 4`() {
        assertEquals(4, host.levelOf(12000))
    }

    @Test
    fun `超高字数 30000 落档 4`() {
        assertEquals(4, host.levelOf(30000))
    }

    @Test
    fun `空白日判定 0 与负字数均为空白`() {
        assertTrue(host.isBlank(0))
        assertTrue(host.isBlank(-3))
        assertFalse(host.isBlank(1))
    }

    @Test
    fun `完成率整除截断 1999 比 2000 得 99`() {
        assertEquals(99, host.ratioOf(1999, 2000))
    }

    @Test
    fun `完成率过半 1000 比 2000 得 50`() {
        assertEquals(50, host.ratioOf(1000, 2000))
    }

    @Test
    fun `目标为 0 完成率返回 0 不除零`() {
        assertEquals(0, host.ratioOf(800, 0))
    }

    @Test
    fun `字数为 0 完成率返回 0`() {
        assertEquals(0, host.ratioOf(0, 2000))
    }

    @Test
    fun `负字数解析为 Failed`() {
        val cell = host.resolve(3, -1, 2000, 1000L)
        assertEquals(HeatCellState.Failed, cell.state)
        assertTrue(cell.isBlank)
    }

    @Test
    fun `负目标解析为 Failed`() {
        val cell = host.resolve(3, 800, -1, 1000L)
        assertEquals(HeatCellState.Failed, cell.state)
    }

    @Test
    fun `nowMs 为负解析为 Failed`() {
        val cell = host.resolve(3, 800, 2000, -1L)
        assertEquals(HeatCellState.Failed, cell.state)
    }

    @Test
    fun `目标为 0 记 Empty 档位仍按字数落格`() {
        val cell = host.resolve(3, 2500, 0, 1000L)
        assertEquals(HeatCellState.Empty, cell.state)
        assertEquals(2, cell.level)
        assertEquals(0, cell.ratio)
    }

    @Test
    fun `字数为 0 记 Empty 且为空白日`() {
        val cell = host.resolve(3, 0, 2000, 1000L)
        assertEquals(HeatCellState.Empty, cell.state)
        assertTrue(cell.isBlank)
    }

    @Test
    fun `达标记 Ready 完成率满百`() {
        val cell = host.resolve(3, 2000, 2000, 1000L)
        assertEquals(HeatCellState.Ready, cell.state)
        assertEquals(100, cell.ratio)
    }

    @Test
    fun `完成率九十九差一未达标记 Degraded`() {
        // 达标判定 `ratio >= 100`；手算：words=1999、target=2000，
        // ratio=1999*100/2000=199900/2000=99（整除截断），99 < 100，落 Degraded，不触 Ready。
        val cell = host.resolve(3, 1999, 2000, 1000L)
        assertEquals(HeatCellState.Degraded, cell.state)
        assertEquals(99, cell.ratio)
    }

    @Test
    fun `超额完成仍记 Ready`() {
        val cell = host.resolve(3, 2600, 2000, 1000L)
        assertEquals(HeatCellState.Ready, cell.state)
        assertEquals(130, cell.ratio)
    }

    @Test
    fun `未达标记 Degraded`() {
        val cell = host.resolve(3, 600, 2000, 1000L)
        assertEquals(HeatCellState.Degraded, cell.state)
        assertEquals(30, cell.ratio)
    }

    @Test
    fun `汇总分桶两档两态字数合计与最大`() {
        val cells = listOf(
            host.resolve(1, 2000, 2000, 1L),
            host.resolve(2, 600, 2000, 1L),
            host.resolve(3, 0, 2000, 1L),
        )
        val s = HeatCellStatsSnapshot.summarize(cells)
        assertEquals(3, s.total)
        assertEquals(1, s.readyCount)
        assertEquals(1, s.degradedCount)
        assertEquals(1, s.emptyCount)
        assertEquals(1, s.level2)
        assertEquals(1, s.level1)
        assertEquals(1, s.level0)
        assertEquals(2600, s.totalWords)
        assertEquals(2000, s.maxWords)
    }

    @Test
    fun `汇总均值整除 2600 比 3 得 866`() {
        val cells = listOf(
            host.resolve(1, 2000, 2000, 1L),
            host.resolve(2, 600, 2000, 1L),
            host.resolve(3, 0, 2000, 1L),
        )
        assertEquals(866, HeatCellStatsSnapshot.summarize(cells).avgWords)
    }

    @Test
    fun `空集汇总各项归零不产生 null`() {
        val s = HeatCellStatsSnapshot.summarize(emptyList<HeatCellModel>())
        assertEquals(0, s.total)
        assertEquals(0, s.maxWords)
        assertEquals(0, s.avgWords)
        assertEquals(0, s.totalWords)
    }

    // 边界 · 日序号为负解析为 Failed。
    @Test
    fun `negative day index enters failed`() {
        val cell = host.resolve(-1, 800, 2000, 1000L)
        assertEquals(HeatCellState.Failed, cell.state)
    }

    // 手算：非法判定 `dayIndex < 0`、`nowMs < 0`，0 不小于零，含边界；
    // 日序号 0、时刻 0 均合法，字数=目标 2000，ratio=100 落 Ready。
    @Test
    fun `日序号与时刻恰为零仍判合法达标`() {
        val cell = host.resolve(0, 2000, 2000, 0L)
        assertEquals(HeatCellState.Ready, cell.state)
        assertEquals(100, cell.ratio)
    }

    // 对账 · Failed 独立入失败桶，与 Ready 合计总数守恒。
    @Test
    fun `failed bucket counted separately in summary`() {
        val cells = listOf(
            host.resolve(-1, 800, 2000, 1L),
            host.resolve(1, 2000, 2000, 1L),
        )
        val s = HeatCellStatsSnapshot.summarize(cells)
        assertEquals(1, s.failedCount)
        assertEquals(1, s.readyCount)
        assertEquals(2, s.total)
    }
}
