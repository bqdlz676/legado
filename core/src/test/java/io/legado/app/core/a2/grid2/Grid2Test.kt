package io.legado.app.core.a2.grid2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * grid2 三件（Grid2 / Grid2Adjacency2 / Grid2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：行优先序号正反差；四 / 八邻接仅收内格；边界裁剪与
 * 环形环绕；退化网格三态收口 INVALID；越界起点邻居列举为空；统计三态分桶对账。
 */
class Grid2Test {

    private val grid = Grid2(width = 3, height = 3)

    /** 正常：行优先序号正反差一致，(1, 1) 序号 4，反解回原坐标。 */
    @Test
    fun indexRoundTrip() {
        assertEquals(4, grid.indexOf(1, 1))
        assertEquals(Grid2Point2(1, 1), grid.coordsOf(4))
    }

    /** 正常：内部格四邻接恰为上下左右四格，方向顺序 N/E/S/W。 */
    @Test
    fun neighborsFourInteriorCountAndCells() {
        val neighbors = Grid2Adjacency2.neighbors4(grid, 1, 1)
        assertEquals(4, neighbors.size)
        assertEquals(
            listOf(
                Grid2Point2(1, 0),
                Grid2Point2(2, 1),
                Grid2Point2(1, 2),
                Grid2Point2(0, 1),
            ),
            neighbors,
        )
    }

    /** 正常：内部格八邻接含对角，恰为八格。 */
    @Test
    fun neighborsEightInteriorCount() {
        val neighbors = Grid2Adjacency2.neighbors8(grid, 1, 1)
        assertEquals(8, neighbors.size)
        assertEquals(
            listOf(
                Grid2Point2(1, 0),
                Grid2Point2(2, 0),
                Grid2Point2(2, 1),
                Grid2Point2(2, 2),
                Grid2Point2(1, 2),
                Grid2Point2(0, 2),
                Grid2Point2(0, 1),
                Grid2Point2(0, 0),
            ),
            neighbors,
        )
    }

    /** 正常：环形环绕把越过右 / 下边界的坐标折回对面，负坐标按补数取模。 */
    @Test
    fun wrapAcrossOppositeEdge() {
        assertEquals(Grid2Point2(0, 0), grid.wrap(3, 0))
        assertEquals(Grid2Point2(2, 2), grid.wrap(-1, -1))
    }

    /** 正常：网格内探针标 ASSUMED，落格坐标与序号同时给出。 */
    @Test
    fun probeAssumedInBounds() {
        val outcome = grid.probe(1, 1)
        assertEquals(Grid2Probe2.ASSUMED, outcome.probe)
        assertEquals(Grid2Point2(1, 1), outcome.point)
        assertEquals(4, outcome.index)
    }

    /** 边界：两角坐标在内，角外一格判定在外。 */
    @Test
    fun containsCornersAndOutside() {
        assertTrue(grid.contains(0, 0))
        assertTrue(grid.contains(2, 2))
        assertFalse(grid.contains(3, 3))
        assertFalse(grid.contains(-1, 0))
    }

    /** 边界：越界坐标裁剪到最近边界格，负 x 夹到 0、越界 y 夹到末行。 */
    @Test
    fun clipOutOfBoundsToEdge() {
        assertEquals(Grid2Point2(0, 2), grid.clip(-2, 5))
    }

    /** 边界：左上角四邻接只有右、下两格。 */
    @Test
    fun neighborsFourCornerCount() {
        val neighbors = Grid2Adjacency2.neighbors4(grid, 0, 0)
        assertEquals(2, neighbors.size)
        assertEquals(listOf(Grid2Point2(1, 0), Grid2Point2(0, 1)), neighbors)
    }

    /** 边界：左上角八邻接为右、下、右下三格。 */
    @Test
    fun neighborsEightCornerCount() {
        val neighbors = Grid2Adjacency2.neighbors8(grid, 0, 0)
        assertEquals(3, neighbors.size)
        assertEquals(
            listOf(Grid2Point2(1, 0), Grid2Point2(1, 1), Grid2Point2(0, 1)),
            neighbors,
        )
    }

    /** 边界：负序号与越末序号反解返 null。 */
    @Test
    fun coordsOfOutOfRangeNull() {
        assertNull(grid.coordsOf(-1))
        assertNull(grid.coordsOf(9))
    }

    /** 非法：宽为 0 的退化网格探针 INVALID，裁剪 / 环绕返 null，格点总数记 0。 */
    @Test
    fun degenerateZeroWidthInvalid() {
        val bad = Grid2(width = 0, height = 2)
        assertFalse(bad.isValid)
        assertEquals(0, bad.cellCount)
        assertEquals(Grid2Probe2.INVALID, bad.probe(0, 0).probe)
        assertNull(bad.clip(0, 0))
        assertNull(bad.wrap(0, 0))
    }

    /** 非法：宽为负同样判退化，不产生负序号或负尺寸。 */
    @Test
    fun degenerateNegativeWidthInvalid() {
        val bad = Grid2(width = -3, height = 4)
        assertFalse(bad.isValid)
        assertEquals(0, bad.cellCount)
        assertEquals(Grid2Probe2.INVALID, bad.probe(2, 2).probe)
    }

    /** 非法：起点本身不在网格内，四 / 八邻接都返空，不抛越界。 */
    @Test
    fun neighborsOnOutsideOriginEmpty() {
        assertTrue(Grid2Adjacency2.neighbors4(grid, -1, 5).isEmpty())
        assertTrue(Grid2Adjacency2.neighbors8(grid, 9, 9).isEmpty())
    }

    /** 非法：退化网格上的探针只进 INVALID 桶，ASSUMED / CLAMPED 保持归零。 */
    @Test
    fun recorderCountsInvalidProbeOnly() {
        val recorder = Grid2Stats2Recorder()
        recorder.recordProbe(Grid2(width = 0, height = 2).probe(0, 0))
        val stats = recorder.snapshot()
        assertEquals(1, stats.probeRounds)
        assertEquals(0, stats.assumedCount)
        assertEquals(0, stats.clampedCount)
        assertEquals(1, stats.invalidCount)
    }

    /** 正常：累加器对账探针三态、邻接调用与落格邻居数；Empty 基线全零。 */
    @Test
    fun recorderSnapshotCountersAndEmptyBaseline() {
        val recorder = Grid2Stats2Recorder()
        recorder.recordProbe(grid.probe(1, 1))
        recorder.recordProbe(grid.probe(-1, 0))
        val four = Grid2Adjacency2.neighbors4(grid, 1, 1)
        val eight = Grid2Adjacency2.neighbors8(grid, 1, 1)
        recorder.recordNeighbors(four)
        recorder.recordNeighbors(eight)
        recorder.recordWrap()
        val stats = recorder.snapshot()
        assertEquals(2, stats.probeRounds)
        assertEquals(1, stats.assumedCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(0, stats.invalidCount)
        assertEquals(2, stats.neighborCalls)
        assertEquals(12, stats.neighborCellCount)
        assertEquals(1, stats.wrapCalls)
        assertEquals(0, Grid2Stats2.Empty.probeRounds)
        assertEquals(0, Grid2Stats2.Empty.neighborCellCount)
    }
}
