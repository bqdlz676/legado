package io.legado.app.core.host.cloudblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态归类单测：正例（参数齐备）/ 边界（半径抵本宽、溢出一档、归类优先级）/
 * 非法（三类空态、负值）齐，断言文案键与建议均为具体值。
 */
class CloudBlankHostTest {

    private fun host() = CloudBlankHost()

    private fun model(headCount: Int, radius: Int, boardWidth: Int) =
        CloudBlankModel(headCount, radius, boardWidth, 1700000000000L)

    @Test
    fun `ready when all parameters are valid`() {
        val state = host().resolve(model(3, 5, 100))
        assertTrue(state is CloudBlankState.Ready)
        val stats = (state as CloudBlankState.Ready).stats
        assertEquals("cloud.blank.none", stats.copyKey)
        assertEquals("参数齐备，可入版排版", stats.suggestion)
    }

    @Test
    fun `empty head zero carries head copy key`() {
        val state = host().resolve(model(0, 5, 100))
        assertTrue(state is CloudBlankState.Empty)
        val stats = (state as CloudBlankState.Empty).stats
        assertEquals("cloud.blank.head_zero", stats.copyKey)
        assertEquals("云头为零：补入云头数再排云纹", stats.suggestion)
    }

    @Test
    fun `empty radius zero carries radius copy key`() {
        val state = host().resolve(model(3, 0, 100))
        assertTrue(state is CloudBlankState.Empty)
        val stats = (state as CloudBlankState.Empty).stats
        assertEquals("cloud.blank.radius_zero", stats.copyKey)
        assertEquals("涡卷半径为零：给定有效半径后再入版", stats.suggestion)
    }

    @Test
    fun `empty width invalid carries width copy key`() {
        val state = host().resolve(model(3, 5, 0))
        assertTrue(state is CloudBlankState.Empty)
        val stats = (state as CloudBlankState.Empty).stats
        assertEquals("cloud.blank.width_invalid", stats.copyKey)
        assertEquals("本宽非法：请先给定有效排版宽", stats.suggestion)
    }

    @Test
    fun `degraded when radius overflows board width`() {
        val state = host().resolve(model(3, 120, 100))
        assertTrue(state is CloudBlankState.Degraded)
        val stats = (state as CloudBlankState.Degraded).stats
        assertEquals("cloud.blank.overflow", stats.copyKey)
        assertEquals("涡卷半径超出本宽：建议收小半径或放宽本宽", stats.suggestion)
    }

    @Test
    fun `failed when head count is negative`() {
        val state = host().resolve(model(-1, 5, 100))
        assertTrue(state is CloudBlankState.Failed)
    }

    @Test
    fun `failed when radius is negative`() {
        val state = host().resolve(model(3, -1, 100))
        assertTrue(state is CloudBlankState.Failed)
    }

    @Test
    fun `failed when board width is negative`() {
        val state = host().resolve(model(3, 5, -1))
        assertTrue(state is CloudBlankState.Failed)
    }

    @Test
    fun `head zero beats radius zero in priority`() {
        val state = host().resolve(model(0, 0, 100))
        assertTrue(state is CloudBlankState.Empty)
        val stats = (state as CloudBlankState.Empty).stats
        assertEquals("cloud.blank.head_zero", stats.copyKey)
    }

    @Test
    fun `radius zero beats width zero in priority`() {
        val state = host().resolve(model(3, 0, 0))
        assertTrue(state is CloudBlankState.Empty)
        val stats = (state as CloudBlankState.Empty).stats
        assertEquals("cloud.blank.radius_zero", stats.copyKey)
    }

    @Test
    fun `ready when radius equals board width`() {
        val state = host().resolve(model(2, 100, 100))
        assertTrue(state is CloudBlankState.Ready)
        val stats = (state as CloudBlankState.Ready).stats
        assertEquals("cloud.blank.none", stats.copyKey)
    }

    @Test
    fun `degraded radius one above board width`() {
        val state = host().resolve(model(2, 101, 100))
        assertTrue(state is CloudBlankState.Degraded)
        val stats = (state as CloudBlankState.Degraded).stats
        assertEquals("cloud.blank.overflow", stats.copyKey)
    }

    @Test
    fun `empty stats carry raw inputs`() {
        val state = host().resolve(model(0, 7, 50))
        val stats = (state as CloudBlankState.Empty).stats
        assertEquals(0, stats.headCount)
        assertEquals(7, stats.radius)
        assertEquals(50, stats.boardWidth)
    }

    @Test
    fun `ready stats carry raw inputs`() {
        val state = host().resolve(model(4, 6, 80))
        val stats = (state as CloudBlankState.Ready).stats
        assertEquals(4, stats.headCount)
        assertEquals(6, stats.radius)
        assertEquals(80, stats.boardWidth)
    }

    @Test
    fun `failed when all three inputs are negative`() {
        val state = host().resolve(model(-3, -2, -1))
        assertTrue(state is CloudBlankState.Failed)
    }

    @Test
    fun `overflow suggestion mentions shrinking radius`() {
        val state = host().resolve(model(3, 120, 100))
        val stats = (state as CloudBlankState.Degraded).stats
        assertTrue(stats.suggestion.contains("收小半径"))
    }

    @Test
    fun `ready six heads small radius`() {
        val state = host().resolve(model(6, 4, 60))
        val stats = (state as CloudBlankState.Ready).stats
        assertEquals("cloud.blank.none", stats.copyKey)
        assertEquals(6, stats.headCount)
        assertEquals(4, stats.radius)
        assertEquals(60, stats.boardWidth)
    }

    @Test
    fun `empty head zero keeps radius and width`() {
        val state = host().resolve(model(0, 3, 40))
        val stats = (state as CloudBlankState.Empty).stats
        assertEquals("cloud.blank.head_zero", stats.copyKey)
        assertEquals(3, stats.radius)
        assertEquals(40, stats.boardWidth)
    }

    @Test
    fun `degraded large radius small board`() {
        val state = host().resolve(model(2, 50, 20))
        val stats = (state as CloudBlankState.Degraded).stats
        assertEquals("cloud.blank.overflow", stats.copyKey)
        assertEquals(50, stats.radius)
        assertEquals(20, stats.boardWidth)
    }

    @Test
    fun `failed negative head count with valid rest`() {
        val state = host().resolve(model(-4, 2, 30))
        assertTrue(state is CloudBlankState.Failed)
    }

    @Test
    fun `empty radius zero on wide board`() {
        val state = host().resolve(model(5, 0, 90))
        val stats = (state as CloudBlankState.Empty).stats
        assertEquals("cloud.blank.radius_zero", stats.copyKey)
        assertEquals(5, stats.headCount)
        assertEquals(90, stats.boardWidth)
    }

    @Test
    fun `empty width invalid with radius present`() {
        val state = host().resolve(model(5, 9, 0))
        val stats = (state as CloudBlankState.Empty).stats
        assertEquals("cloud.blank.width_invalid", stats.copyKey)
        assertEquals(5, stats.headCount)
        assertEquals(9, stats.radius)
    }

    @Test
    fun `ready radius just under board width`() {
        val state = host().resolve(model(3, 99, 100))
        val stats = (state as CloudBlankState.Ready).stats
        assertEquals("cloud.blank.none", stats.copyKey)
        assertEquals(99, stats.radius)
        assertEquals(100, stats.boardWidth)
    }

    @Test
    fun `degraded radius far over board width`() {
        val state = host().resolve(model(1, 200, 40))
        val stats = (state as CloudBlankState.Degraded).stats
        assertEquals("cloud.blank.overflow", stats.copyKey)
        assertEquals(200, stats.radius)
        assertEquals(40, stats.boardWidth)
    }
}
