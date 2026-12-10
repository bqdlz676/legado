package io.legado.app.core.host.cloudloop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 云头排布单测：正例（单云未逾半宽）/ 边界（两云恰抵半宽、余数摊隙、单云归零宽）/
 * 非法（云头为零、本宽为零、负值）三类齐，断言均为具体值。
 */
class CloudLoopHostTest {

    private fun host() = CloudLoopHost()

    private fun model(headCount: Int, boardWidth: Int) =
        CloudLoopModel(headCount, boardWidth, 1700000000000L)

    @Test
    fun `ready keeps four heads evenly split`() {
        val state = host().resolve(model(4, 100))
        assertTrue(state is CloudLoopState.Ready)
        val stats = (state as CloudLoopState.Ready).stats
        assertFalse(stats.needsShrink)
        assertEquals(25, stats.singleCloudWidth)
        assertEquals(0, stats.gap)
        assertEquals(25, stats.suggestedCloudWidth)
    }

    @Test
    fun `ready three heads leave remainder below one gap`() {
        val state = host().resolve(model(3, 100))
        val stats = (state as CloudLoopState.Ready).stats
        assertFalse(stats.needsShrink)
        assertEquals(33, stats.singleCloudWidth)
        assertEquals(0, stats.gap)
        assertEquals(33, stats.suggestedCloudWidth)
    }

    @Test
    fun `ready two heads land exactly on half width`() {
        val state = host().resolve(model(2, 100))
        val stats = (state as CloudLoopState.Ready).stats
        assertFalse(stats.needsShrink)
        assertEquals(50, stats.singleCloudWidth)
        assertEquals(0, stats.gap)
        assertEquals(50, stats.suggestedCloudWidth)
    }

    @Test
    fun `degraded single head overfills the board`() {
        val state = host().resolve(model(1, 100))
        assertTrue(state is CloudLoopState.Degraded)
        val stats = (state as CloudLoopState.Degraded).stats
        assertTrue(stats.needsShrink)
        assertEquals(100, stats.singleCloudWidth)
        assertEquals(0, stats.gap)
        assertEquals(50, stats.suggestedCloudWidth)
    }

    @Test
    fun `boundary two heads on narrow board`() {
        val state = host().resolve(model(2, 50))
        val stats = (state as CloudLoopState.Ready).stats
        assertFalse(stats.needsShrink)
        assertEquals(25, stats.singleCloudWidth)
        assertEquals(0, stats.gap)
        assertEquals(25, stats.suggestedCloudWidth)
    }

    @Test
    fun `remainder splits into one gap among three heads`() {
        val state = host().resolve(model(3, 101))
        val stats = (state as CloudLoopState.Ready).stats
        assertFalse(stats.needsShrink)
        assertEquals(33, stats.singleCloudWidth)
        assertEquals(1, stats.gap)
        assertEquals(33, stats.suggestedCloudWidth)
    }

    @Test
    fun `empty when head count is zero`() {
        val state = host().resolve(model(0, 50))
        assertTrue(state is CloudLoopState.Empty)
    }

    @Test
    fun `empty when board width is zero`() {
        val state = host().resolve(model(4, 0))
        assertTrue(state is CloudLoopState.Empty)
    }

    @Test
    fun `failed when head count is negative`() {
        val state = host().resolve(model(-1, 50))
        assertTrue(state is CloudLoopState.Failed)
    }

    @Test
    fun `failed when board width is negative`() {
        val state = host().resolve(model(4, -5))
        assertTrue(state is CloudLoopState.Failed)
    }

    @Test
    fun `negative head count beats zero board width to failed`() {
        val state = host().resolve(model(-1, 0))
        assertTrue(state is CloudLoopState.Failed)
    }

    @Test
    fun `boundary two heads on odd width`() {
        val state = host().resolve(model(2, 51))
        val stats = (state as CloudLoopState.Ready).stats
        assertFalse(stats.needsShrink)
        assertEquals(25, stats.singleCloudWidth)
        // 宽 51 两头余 1，间隙=余数/(头数-1)=1（CloudLoopHost:42-44）
        assertEquals(1, stats.gap)
        assertEquals(25, stats.suggestedCloudWidth)
    }

    @Test
    fun `degraded single head on one pixel board clamps suggestion`() {
        val state = host().resolve(model(1, 1))
        val stats = (state as CloudLoopState.Degraded).stats
        assertTrue(stats.needsShrink)
        assertEquals(1, stats.singleCloudWidth)
        assertEquals(0, stats.gap)
        assertEquals(1, stats.suggestedCloudWidth)
    }

    @Test
    fun `large values split without overflow`() {
        val state = host().resolve(model(1000, 100000))
        val stats = (state as CloudLoopState.Ready).stats
        assertFalse(stats.needsShrink)
        assertEquals(100, stats.singleCloudWidth)
        assertEquals(0, stats.gap)
        assertEquals(100, stats.suggestedCloudWidth)
    }

    @Test
    fun `degraded single wide head suggests half board`() {
        val state = host().resolve(model(1, 60))
        val stats = (state as CloudLoopState.Degraded).stats
        assertTrue(stats.needsShrink)
        assertEquals(60, stats.singleCloudWidth)
        assertEquals(30, stats.suggestedCloudWidth)
    }

    @Test
    fun `remainder splits one gap among four heads`() {
        val state = host().resolve(model(4, 103))
        val stats = (state as CloudLoopState.Ready).stats
        assertFalse(stats.needsShrink)
        assertEquals(25, stats.singleCloudWidth)
        assertEquals(1, stats.gap)
        assertEquals(25, stats.suggestedCloudWidth)
    }

    @Test
    fun `five heads divide evenly with zero gap`() {
        val state = host().resolve(model(5, 100))
        val stats = (state as CloudLoopState.Ready).stats
        assertFalse(stats.needsShrink)
        assertEquals(20, stats.singleCloudWidth)
        assertEquals(0, stats.gap)
        assertEquals(20, stats.suggestedCloudWidth)
    }

    @Test
    fun `degraded single head forty board suggests twenty`() {
        val state = host().resolve(model(1, 40))
        val stats = (state as CloudLoopState.Degraded).stats
        assertTrue(stats.needsShrink)
        assertEquals(40, stats.singleCloudWidth)
        assertEquals(0, stats.gap)
        assertEquals(20, stats.suggestedCloudWidth)
    }

    @Test
    fun `remainder one leaves zero gap among five heads`() {
        val state = host().resolve(model(5, 101))
        val stats = (state as CloudLoopState.Ready).stats
        assertFalse(stats.needsShrink)
        assertEquals(20, stats.singleCloudWidth)
        assertEquals(0, stats.gap)
        assertEquals(20, stats.suggestedCloudWidth)
    }

    @Test
    fun `three heads on wide board stay ready`() {
        val state = host().resolve(model(3, 201))
        val stats = (state as CloudLoopState.Ready).stats
        assertFalse(stats.needsShrink)
        assertEquals(67, stats.singleCloudWidth)
        assertEquals(0, stats.gap)
        assertEquals(67, stats.suggestedCloudWidth)
    }

    @Test
    fun `six heads on narrow board stay ready`() {
        val state = host().resolve(model(6, 60))
        val stats = (state as CloudLoopState.Ready).stats
        assertFalse(stats.needsShrink)
        assertEquals(10, stats.singleCloudWidth)
        assertEquals(0, stats.gap)
        assertEquals(10, stats.suggestedCloudWidth)
    }

    @Test
    fun `eight heads suggestion follows single width`() {
        val state = host().resolve(model(8, 160))
        val stats = (state as CloudLoopState.Ready).stats
        assertFalse(stats.needsShrink)
        assertEquals(20, stats.singleCloudWidth)
        assertEquals(0, stats.gap)
        assertEquals(20, stats.suggestedCloudWidth)
    }

    @Test
    fun `remainder four splits one gap among five heads`() {
        val state = host().resolve(model(5, 104))
        val stats = (state as CloudLoopState.Ready).stats
        assertFalse(stats.needsShrink)
        assertEquals(20, stats.singleCloudWidth)
        assertEquals(1, stats.gap)
        assertEquals(20, stats.suggestedCloudWidth)
    }

    @Test
    fun `degraded single head eighty board suggests forty`() {
        val state = host().resolve(model(1, 80))
        val stats = (state as CloudLoopState.Degraded).stats
        assertTrue(stats.needsShrink)
        assertEquals(80, stats.singleCloudWidth)
        assertEquals(0, stats.gap)
        assertEquals(40, stats.suggestedCloudWidth)
    }
}
