package io.legado.app.core.host.rootpolishstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 凿刻分阶测试：五阶落位、四档边界归高阶、越界错误码、汇总与幂等。
 * 边界用例逐条写死归属，防止后续改表时把边界悄悄挪到低阶。
 */
class RootpolishstepHostTest {

    private val host = RootpolishstepHost()
    private val statsHost = RootpolishstepStatsHost()

    @Test
    fun `小径料落入选根阶`() {
        val r = host.classify(10.0)
        assertEquals(RootpolishstepStage.STAGE_SELECT, r.stageIndex)
        assertEquals("选根", r.stageName)
    }

    @Test
    fun `中小径料落入去皮阶`() {
        val r = host.classify(30.0)
        assertEquals(RootpolishstepStage.STAGE_PEEL, r.stageIndex)
    }

    @Test
    fun `中径料落入定形阶`() {
        val r = host.classify(50.0)
        assertEquals(RootpolishstepStage.STAGE_SHAPE, r.stageIndex)
    }

    @Test
    fun `中大径料落入细凿阶`() {
        val r = host.classify(80.0)
        assertEquals(RootpolishstepStage.STAGE_CHISEL, r.stageIndex)
    }

    @Test
    fun `大径料落入上蜡阶`() {
        val r = host.classify(120.0)
        assertEquals(RootpolishstepStage.STAGE_WAX, r.stageIndex)
    }

    @Test
    fun `边界二十归高阶去皮`() {
        val r = host.classify(20.0)
        assertEquals(RootpolishstepStage.STAGE_PEEL, r.stageIndex)
        assertTrue(r.boundaryHit)
    }

    @Test
    fun `边界四十归高阶定形`() {
        val r = host.classify(40.0)
        assertEquals(RootpolishstepStage.STAGE_SHAPE, r.stageIndex)
        assertTrue(r.boundaryHit)
    }

    @Test
    fun `边界七十归高阶细凿`() {
        val r = host.classify(70.0)
        assertEquals(RootpolishstepStage.STAGE_CHISEL, r.stageIndex)
        assertTrue(r.boundaryHit)
    }

    @Test
    fun `边界一百归高阶上蜡`() {
        val r = host.classify(100.0)
        assertEquals(RootpolishstepStage.STAGE_WAX, r.stageIndex)
        assertTrue(r.boundaryHit)
    }

    @Test
    fun `零根径返回非正错误码`() {
        val r = host.classify(0.0)
        assertEquals(RootpolishstepCode.ERR_NON_POSITIVE, r.code)
        assertEquals(-1, r.stageIndex)
    }

    @Test
    fun `负根径返回非正错误码`() {
        val r = host.classify(-8.0)
        assertEquals(RootpolishstepCode.ERR_NON_POSITIVE, r.code)
    }

    @Test
    fun `NaN 根径返回非有限错误码`() {
        val r = host.classify(Double.NaN)
        assertEquals(RootpolishstepCode.ERR_NON_FINITE, r.code)
    }

    @Test
    fun `无穷根径返回非有限错误码`() {
        val r = host.classify(Double.POSITIVE_INFINITY)
        assertEquals(RootpolishstepCode.ERR_NON_FINITE, r.code)
    }

    @Test
    fun `未命中边界时标记为假`() {
        val r = host.classify(33.0)
        assertFalse(r.boundaryHit)
    }

    @Test
    fun `极巨料打上超大标记仍走上蜡阶`() {
        val r = host.classify(RootpolishstepStage.OVERSIZE_MM + 1.0)
        assertTrue(r.oversized)
        assertEquals(RootpolishstepStage.STAGE_WAX, r.stageIndex)
    }

    @Test
    fun `同一根径两次定级一致幂等`() {
        val first = host.classify(55.0)
        val second = host.classify(55.0)
        assertEquals(first.stageIndex, second.stageIndex)
        assertEquals(first.stageName, second.stageName)
    }

    @Test
    fun `批量定级脏数据不中断其余件`() {
        val results = host.classifyAll(
            listOf(
                RootpolishstepInput(15.0),
                RootpolishstepInput(-3.0),
                RootpolishstepInput(90.0)
            )
        )
        assertEquals(3, results.size)
        assertTrue(results[0].isValid)
        assertFalse(results[1].isValid)
        assertTrue(results[2].isValid)
    }

    @Test
    fun `空批次汇总返回零结构`() {
        val s = statsHost.summarize(emptyList())
        assertEquals(0, s.total)
        assertEquals(0, s.validCount)
        assertEquals(5, s.stageCounts.size)
    }

    @Test
    fun `汇总按五阶计数`() {
        val results = host.classifyAll(
            listOf(
                RootpolishstepInput(10.0),
                RootpolishstepInput(30.0),
                RootpolishstepInput(30.0),
                RootpolishstepInput(120.0)
            )
        )
        val s = statsHost.summarize(results)
        assertEquals(4, s.validCount)
        assertEquals(1, s.stageCounts["选根"])
        assertEquals(2, s.stageCounts["去皮"])
        assertEquals(1, s.stageCounts["上蜡"])
    }

    @Test
    fun `阶名反查未知名返回负一`() {
        assertEquals(RootpolishstepStage.STAGE_PEEL, host.indexOfName("去皮"))
        assertEquals(-1, host.indexOfName("打磨"))
    }
}
