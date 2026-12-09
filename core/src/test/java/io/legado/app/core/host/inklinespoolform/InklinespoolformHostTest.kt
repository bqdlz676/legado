package io.legado.app.core.host.inklinespoolform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 斗身形制测算测试：覆盖正常折算、四档非法入参、上下限边界、NaN、幂等与汇总空态。
 * 口径：断言只对照本包 Model/Host/Stats 的公开口径，不依赖外部包。
 */
class InklinespoolformHostTest {

    private val host = InklinespoolformHost()
    private val stats = InklinespoolformStats()

    @Test
    fun 合规形制测算为正常且三项量纲非负() {
        val result = host.compute(120.0, 80.0, 12.0, 6.0)
        assertTrue(result.ok)
        assertEquals(InklinespoolformCode.OK, result.errorCode)
        assertTrue(result.storedLineLength > 0.0)
        assertTrue(result.inkNeeded > 0.0)
        assertTrue(result.paintableLineLength > 0.0)
    }

    @Test
    fun 可弹线长不超过打折后的储线量() {
        val result = host.compute(120.0, 80.0, 12.0, 6.0)
        assertTrue(result.paintableLineLength <= result.storedLineLength * InklinespoolformConst.UTILIZATION + 1e-9)
    }

    @Test
    fun 需墨量随槽深增大而增大() {
        val shallow = host.compute(120.0, 80.0, 12.0, 2.0)
        val deep = host.compute(120.0, 80.0, 12.0, 8.0)
        assertTrue(deep.inkNeeded > shallow.inkNeeded)
    }

    @Test
    fun 斗身长为零返回长度错误码() {
        val result = host.compute(0.0, 80.0, 12.0, 6.0)
        assertEquals(InklinespoolformCode.BAD_LENGTH, result.errorCode)
        assertEquals(0.0, result.paintableLineLength, 1e-9)
    }

    @Test
    fun 斗身宽为零返回宽度错误码() {
        val result = host.compute(120.0, 0.0, 12.0, 6.0)
        assertEquals(InklinespoolformCode.BAD_WIDTH, result.errorCode)
    }

    @Test
    fun 线轮径为零不抛异常且返回轮径错误码() {
        val result = host.compute(120.0, 80.0, 0.0, 6.0)
        assertEquals(InklinespoolformCode.BAD_REEL, result.errorCode)
        assertTrue(result.note.isNotEmpty())
    }

    @Test
    fun 墨槽深为零返回槽深错误码() {
        val result = host.compute(120.0, 80.0, 12.0, 0.0)
        assertEquals(InklinespoolformCode.BAD_GROOVE, result.errorCode)
    }

    @Test
    fun 负墨槽深按非法槽深处理() {
        val result = host.compute(120.0, 80.0, 12.0, -3.0)
        assertEquals(InklinespoolformCode.BAD_GROOVE, result.errorCode)
    }

    @Test
    fun `全 NaN 入参返回非有限错误码`() {
        val result = host.compute(Double.NaN, Double.NaN, Double.NaN, Double.NaN)
        assertEquals(InklinespoolformCode.NON_FINITE, result.errorCode)
    }

    @Test
    fun `单参数 NaN 同样判非有限`() {
        val result = host.compute(120.0, Double.NaN, 12.0, 6.0)
        assertEquals(InklinespoolformCode.NON_FINITE, result.errorCode)
    }

    @Test
    fun 超过上限返回超巨错误码() {
        val result = host.compute(20000.0, 80.0, 12.0, 6.0)
        assertEquals(InklinespoolformCode.OVER_LIMIT, result.errorCode)
    }

    @Test
    fun 低于下限返回过微错误码() {
        val result = host.compute(1e-9, 80.0, 12.0, 6.0)
        assertEquals(InklinespoolformCode.UNDER_LIMIT, result.errorCode)
    }

    @Test
    fun 同一规格重复测算结果一致() {
        val first = host.compute(120.0, 80.0, 12.0, 6.0)
        val second = host.recompute(InklinespoolformSpec(120.0, 80.0, 12.0, 6.0))
        assertEquals(first.storedLineLength, second.storedLineLength, 1e-9)
        assertEquals(first.inkNeeded, second.inkNeeded, 1e-9)
        assertEquals(first.paintableLineLength, second.paintableLineLength, 1e-9)
        assertEquals(first.errorCode, second.errorCode)
    }

    @Test
    fun 空批次汇总返回零值且不除零() {
        val batch = stats.summarize(emptyList())
        assertEquals(0, batch.total)
        assertEquals(0.0, batch.totalPaintable, 1e-9)
        assertEquals(0.0, stats.passRate(batch), 1e-9)
        assertEquals(0.0, stats.lineEfficiency(batch), 1e-9)
    }

    @Test
    fun 混合批次合格率与错误码分布正确() {
        val ok = host.compute(120.0, 80.0, 12.0, 6.0)
        val bad = host.compute(0.0, 80.0, 12.0, 6.0)
        val batch = stats.summarize(listOf(ok, bad))
        assertEquals(2, batch.total)
        assertEquals(1, batch.okCount)
        assertEquals(1, batch.failCount)
        assertEquals(1, stats.countByCode(batch, InklinespoolformCode.BAD_LENGTH))
        assertTrue(stats.passRate(batch) > 0.49 && stats.passRate(batch) < 0.51)
    }

    @Test
    fun 失败结果的量纲字段均落零且注记非空() {
        val result = host.compute(-1.0, 80.0, 12.0, 6.0)
        assertEquals(0.0, result.storedLineLength, 1e-9)
        assertEquals(0.0, result.inkNeeded, 1e-9)
        assertEquals(0.0, result.paintableLineLength, 1e-9)
        assertTrue(result.note.isNotBlank())
    }

    @Test
    fun 浅槽供墨不足时可弹线长受墨量约束() {
        val result = host.compute(120.0, 80.0, 12.0, 0.5)
        assertTrue(result.ok)
        assertTrue(result.paintableLineLength < result.storedLineLength)
    }
}
