package io.legado.app.core.host.meshweavestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 编目分阶宿主测试：覆盖五阶、四道边界归属、非法入参与幂等。 */
class MeshWeaveHostTest {

    private val host = MeshWeaveHost()
    private val stats = MeshWeaveStats()

    private fun input(mesh: Double, diameter: Double = 300.0) = MeshWeaveInput(mesh, diameter)

    @Test
    fun `低目数落破篾阶`() {
        val result = host.compute(input(5.0))
        assertEquals(MeshWeaveStage.POMA, result.stage)
    }

    @Test
    fun `边界值 10 归低阶破篾`() {
        val result = host.compute(input(10.0))
        assertEquals(MeshWeaveStage.POMA, result.stage)
        assertTrue(result.onBoundary)
    }

    @Test
    fun `11 目落入起底阶`() {
        val result = host.compute(input(11.0))
        assertEquals(MeshWeaveStage.QIDI, result.stage)
    }

    @Test
    fun `边界值 24 归低阶起底`() {
        val result = host.compute(input(24.0))
        assertEquals(MeshWeaveStage.QIDI, result.stage)
        assertTrue(result.onBoundary)
    }

    @Test
    fun `30 目落入编目阶`() {
        val result = host.compute(input(30.0))
        assertEquals(MeshWeaveStage.BIANMU, result.stage)
    }

    @Test
    fun `边界值 60 归低阶编目`() {
        val result = host.compute(input(60.0))
        assertEquals(MeshWeaveStage.BIANMU, result.stage)
        assertTrue(result.onBoundary)
    }

    @Test
    fun `80 目落入上框阶`() {
        val result = host.compute(input(80.0))
        assertEquals(MeshWeaveStage.SHANGKUANG, result.stage)
    }

    @Test
    fun `边界值 120 归低阶上框`() {
        val result = host.compute(input(120.0))
        assertEquals(MeshWeaveStage.SHANGKUANG, result.stage)
        assertTrue(result.onBoundary)
    }

    @Test
    fun `150 目落入修边阶`() {
        val result = host.compute(input(150.0))
        assertEquals(MeshWeaveStage.XIUBIAN, result.stage)
    }

    @Test
    fun `NaN 目数落错误码且不抛异常`() {
        val result = host.compute(input(Double.NaN))
        assertEquals(MeshWeaveErr.NAN_OR_INFINITE, result.err)
        assertNull(result.stage)
    }

    @Test
    fun `零目数落 MESH_TOO_SMALL 错误码`() {
        val result = host.compute(input(0.0))
        assertEquals(MeshWeaveErr.MESH_TOO_SMALL, result.err)
    }

    @Test
    fun `超巨目数落 MESH_TOO_LARGE 错误码`() {
        val result = host.compute(input(300.0))
        assertEquals(MeshWeaveErr.MESH_TOO_LARGE, result.err)
    }

    @Test
    fun `直径非法落 DIAMETER_INVALID 错误码`() {
        val result = host.compute(input(24.0, 10.0))
        assertEquals(MeshWeaveErr.DIAMETER_INVALID, result.err)
    }

    @Test
    fun `工序前后向衔接正确`() {
        assertEquals(MeshWeaveStage.QIDI, host.nextStage(MeshWeaveStage.POMA))
        assertEquals(MeshWeaveStage.POMA, host.prevStage(MeshWeaveStage.QIDI))
        assertNull(host.nextStage(MeshWeaveStage.XIUBIAN))
    }

    @Test
    fun `同一入参连算两次结果等值即幂等`() {
        val inputs = listOf(input(12.0), input(60.0), input(150.0))
        assertTrue(stats.isIdempotent(host, inputs))
    }

    @Test
    fun `空批次工序链不完整且不抛异常`() {
        assertFalse(host.chainComplete(emptyList()))
        assertEquals(5, host.missingStages(emptyList()).size)
    }

    @Test
    fun `五阶齐全时工序链完整`() {
        val inputs = listOf(5.0, 12.0, 30.0, 80.0, 150.0).map { input(it) }
        val results = host.computeAll(inputs)
        assertTrue(host.chainComplete(results))
        assertTrue(host.missingStages(results).isEmpty())
    }

    @Test
    fun `有效批次用工为正`() {
        val result = host.compute(input(24.0))
        assertTrue(result.laborMinutes > 0.0)
    }

    @Test
    fun `边界归属复核全部成立`() {
        val inputs = listOf(10.0, 24.0, 60.0, 120.0).map { input(it) }
        val results = host.computeAll(inputs)
        assertTrue(stats.boundaryOwnershipOk(results))
        assertEquals(4, stats.boundaryResults(results).size)
    }

    @Test
    fun `统计工序计数按顺序号返回`() {
        val results = host.computeAll(listOf(input(5.0), input(30.0)))
        val counts = stats.stageCounts(results)
        assertEquals(1, counts[1])
        assertEquals(1, counts[3])
        assertEquals(0, counts[5])
    }
}
