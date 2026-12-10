package io.legado.app.core.host.tunebore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 陶哨分阶模块测试：五阶落档、边界归属、非法入参、幂等、空态。 */
class TuneBoreHostTest {

    private val host = TuneBoreHost()
    private val stats = TuneBoreStats()

    @Test
    fun `厚坯归入制坯`() {
        val result = host.classifyThickness(8.0)
        assertEquals(Stage.BLANK, result.stage)
    }

    @Test
    fun `边界七点零归制坯（厚档）`() {
        val result = host.classifyThickness(BoreBounds.EDGE_BORE)
        assertEquals(Stage.BLANK, result.stage)
    }

    @Test
    fun `六点零归入掏腔`() {
        val result = host.classifyThickness(6.0)
        assertEquals(Stage.BORE, result.stage)
    }

    @Test
    fun `边界五点零归掏腔（厚档）`() {
        val result = host.classifyThickness(BoreBounds.EDGE_MOUTH)
        assertEquals(Stage.BORE, result.stage)
    }

    @Test
    fun `四点零归入挖哨口`() {
        val result = host.classifyThickness(4.0)
        assertEquals(Stage.MOUTH, result.stage)
    }

    @Test
    fun `边界三点五归挖哨口（厚档）`() {
        val result = host.classifyThickness(BoreBounds.EDGE_HOLE)
        assertEquals(Stage.MOUTH, result.stage)
    }

    @Test
    fun `两点七归入开音孔`() {
        val result = host.classifyThickness(2.7)
        assertEquals(Stage.HOLE, result.stage)
    }

    @Test
    fun `边界两点零归开音孔，不归入窑`() {
        val result = host.classifyThickness(BoreBounds.EDGE_FIRING)
        assertEquals(Stage.HOLE, result.stage)
    }

    @Test
    fun `一点零归入入窑`() {
        val result = host.classifyThickness(1.0)
        assertEquals(Stage.FIRING, result.stage)
    }

    @Test
    fun `壁厚 NaN 判 WALL_NAN`() {
        val result = host.classifyThickness(Double.NaN)
        assertEquals(StageCode.WALL_NAN, result.code)
        assertNull(result.stage)
    }

    @Test
    fun `负壁厚判 WALL_NEGATIVE`() {
        val result = host.classifyThickness(-1.0)
        assertEquals(StageCode.WALL_NEGATIVE, result.code)
    }

    @Test
    fun `超厚判 WALL_HIGH`() {
        val result = host.classifyThickness(60.0)
        assertEquals(StageCode.WALL_HIGH, result.code)
    }

    @Test
    fun `工序推进链到入窑后为 null`() {
        var stage: Stage? = Stage.BLANK
        var steps = 0
        while (stage != null && steps < 10) {
            stage = host.advance(stage!!)
            steps += 1
        }
        assertNull(stage)
        assertTrue(steps == 5)
    }

    @Test
    fun `同一厚度两次落阶一致（幂等）`() {
        val first = host.classifyThickness(4.2)
        val second = host.classifyThickness(4.2)
        assertEquals(first.stage, second.stage)
        assertEquals(first.lowerBound, second.lowerBound, 1e-9)
    }

    @Test
    fun `距下一道工序减薄量为正且末道为零`() {
        val bore = host.classifyThickness(6.0)
        val gap = host.reductionToNext(bore.stage!!, 6.0)
        assertTrue(gap > 0.0)
        assertEquals(0.0, host.reductionToNext(Stage.FIRING, 1.0), 1e-9)
    }

    @Test
    fun `工序先后比较正确`() {
        assertEquals(-1, host.order(Stage.BLANK, Stage.BORE))
        assertEquals(1, host.order(Stage.FIRING, Stage.HOLE))
        assertEquals(0, host.order(Stage.MOUTH, Stage.MOUTH))
    }

    @Test
    fun `空批次分布不除零`() {
        val dist = stats.distribute(emptyList())
        assertEquals(0, dist.total)
        assertEquals(0.0, stats.averageThickness(emptyList(), Stage.BORE), 1e-9)
    }

    // 主路径：壁厚恰为绝对上限 50.0 等号，不判超厚，合法落阶。
    @Test
    fun `absolute max equal thickness legal`() {
        val result = host.classifyThickness(BoreBounds.ABSOLUTE_MAX_MM)
        assertEquals(StageCode.OK, result.code)
        assertTrue(result.ok)
    }

    // 边界：成品厚度带 1.5 / 2.5 双等号均落在左闭右闭区间内。
    @Test
    fun `finished band equal edges accepted`() {
        assertTrue(host.finishedBandOk(BoreBounds.FINISHED_MIN_MM))
        assertTrue(host.finishedBandOk(BoreBounds.FINISHED_MAX_MM))
    }
}
