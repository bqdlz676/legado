package io.legado.app.ui.map.sandbox.atlas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 高度图分块网格单测（纯 JVM）。
 *
 * 分块口径最容易在边界归属上出歧义：这里固定半开区间，逐条断言坐标换算往返、
 * 边界点归相邻块、可见块越界裁剪与排序去重、LOD 档位递进与封顶。
 */
class HeightChunkGridTest {

    private fun grid(): HeightChunkGrid {
        val bounds = WorldBounds(0.0, 0.0, 100.0, 100.0)
        return HeightChunkGrid(
            bounds = bounds,
            chunkCellsX = 10,
            chunkCellsY = 10,
            cellWorldWidth = 1.0,
            cellWorldHeight = 1.0,
        )
    }

    @Test
    fun `世界坐标与块索引双向换算往返一致`() {
        val grid = grid()
        val coord = grid.worldToChunk(23.0, 47.0)

        assertEquals(ChunkCoord(col = 2, row = 4), coord)
        assertTrue(grid.inRange(coord))

        val bounds = grid.chunkBounds(coord)
        assertTrue(23.0 >= bounds.minX && 23.0 < bounds.maxX)
        assertTrue(47.0 >= bounds.minY && 47.0 < bounds.maxY)
    }

    @Test
    fun `边界点归属相邻块（半开区间）`() {
        val grid = grid()

        assertEquals(0, grid.chunkColAt(0.0))
        assertEquals(1, grid.chunkColAt(10.0))
        assertEquals(0, grid.chunkRowAt(0.0))
        assertEquals(1, grid.chunkRowAt(10.0))
    }

    @Test
    fun `可见块裁剪越界矩形并按行优先去重`() {
        val grid = grid()

        val inner = grid.visibleChunks(WorldBounds(15.0, 15.0, 25.0, 25.0))
        assertEquals(4, inner.size)
        assertEquals(ChunkCoord(1, 1), inner.first())
        assertEquals(ChunkCoord(2, 2), inner.last())

        val overflow = grid.visibleChunks(WorldBounds(-5.0, -5.0, 105.0, 105.0))
        assertEquals(100, overflow.size)
        assertEquals(ChunkCoord(0, 0), overflow.first())
        assertEquals(ChunkCoord(9, 9), overflow.last())

        // 去重：同一集合内不出现重复块号。
        assertEquals(overflow.size, overflow.toSet().size)
    }

    @Test
    fun `LOD 近景 0 远景升档且封顶`() {
        val grid = grid()
        val levels = 4

        assertEquals(0, grid.lodLevel(1.0, levels, referenceUnitsPerPixel = 1.0))
        assertEquals(1, grid.lodLevel(2.0, levels, referenceUnitsPerPixel = 1.0))
        assertEquals(2, grid.lodLevel(4.0, levels, referenceUnitsPerPixel = 1.0))
        assertEquals(3, grid.lodLevel(100.0, levels, referenceUnitsPerPixel = 1.0))
    }

    @Test
    fun `越界块号判定不在网格内`() {
        val grid = grid()

        assertTrue(!grid.inRange(ChunkCoord(-1, 0)))
        assertTrue(!grid.inRange(ChunkCoord(10, 0)))
        assertTrue(!grid.inRange(ChunkCoord(0, 10)))
    }

    @Test
    fun `块单元数或单元尺寸非正数构造即抛异常`() {
        val bounds = WorldBounds(0.0, 0.0, 100.0, 100.0)

        var thrownOnCellsX = false
        try {
            HeightChunkGrid(
                bounds = bounds,
                chunkCellsX = 0,
                chunkCellsY = 10,
                cellWorldWidth = 1.0,
                cellWorldHeight = 1.0,
            )
        } catch (e: IllegalArgumentException) {
            thrownOnCellsX = true
        }
        assertTrue(thrownOnCellsX)

        var thrownOnCellWidth = false
        try {
            HeightChunkGrid(
                bounds = bounds,
                chunkCellsX = 10,
                chunkCellsY = 10,
                cellWorldWidth = 0.0,
                cellWorldHeight = 1.0,
            )
        } catch (e: IllegalArgumentException) {
            thrownOnCellWidth = true
        }
        assertTrue(thrownOnCellWidth)
    }
}
