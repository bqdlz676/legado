package io.legado.app.core.host.socketblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底测试。
 * 覆盖：六类工厂、resolve 分流、无 null 无异常、幂等、空态汇总、计数与恢复率、缺省一致性。
 */
class SocketblankHostTest {

    private val host = SocketblankHost()
    private val stats = SocketblankStats()

    @Test
    fun `空烛台工厂回落缺省尺寸`() {
        val r = host.empty()
        assertEquals(BlankKind.EMPTY, r.kind)
        assertTrue(r.recovered)
        assertEquals(BlankDefault.BASE, r.baseD, 1.0e-6)
        assertEquals(BlankDefault.SHAFT, r.shaftH, 1.0e-6)
        assertEquals(BlankDefault.SOCKET, r.socketD, 1.0e-6)
    }

    @Test
    fun `零座盘径工厂兜底确定`() {
        val r = host.zeroBase()
        assertEquals(BlankKind.ZERO_BASE, r.kind)
        assertTrue(r.recovered)
        assertTrue(r.raw.isNotEmpty())
    }

    @Test
    fun `负立杆高工厂兜底确定`() {
        val r = host.negativeShaft()
        assertEquals(BlankKind.NEGATIVE_SHAFT, r.kind)
        assertTrue(r.recovered)
    }

    @Test
    fun `全 NaN 工厂兜底确定`() {
        val r = host.allNan()
        assertEquals(BlankKind.ALL_NAN, r.kind)
        assertTrue(r.recovered)
    }

    @Test
    fun `极巨工厂兜底确定`() {
        val r = host.huge()
        assertEquals(BlankKind.HUGE, r.kind)
        assertTrue(r.recovered)
    }

    @Test
    fun `极微工厂兜底确定`() {
        val r = host.tiny()
        assertEquals(BlankKind.TINY, r.kind)
        assertTrue(r.recovered)
    }

    @Test
    fun `resolve 全 NaN 归全 NaN 兜底`() {
        val r = host.resolve(Double.NaN, Double.NaN, Double.NaN)
        assertEquals(BlankKind.ALL_NAN, r.kind)
        assertTrue(r.recovered)
    }

    @Test
    fun `resolve 零底盘归零座盘径`() {
        val r = host.resolve(0.0, 120.0, 12.0)
        assertEquals(BlankKind.ZERO_BASE, r.kind)
    }

    @Test
    fun `resolve 负杆高归负立杆高`() {
        val r = host.resolve(40.0, -6.0, 12.0)
        assertEquals(BlankKind.NEGATIVE_SHAFT, r.kind)
    }

    @Test
    fun `resolve 超上限归极巨`() {
        val r = host.resolve(600.0, 120.0, 12.0)
        assertEquals(BlankKind.HUGE, r.kind)
    }

    @Test
    fun `resolve 低于下限归极微`() {
        val r = host.resolve(0.0001, 120.0, 12.0)
        assertEquals(BlankKind.TINY, r.kind)
    }

    @Test
    fun `resolve 正常尺寸标记未兜底`() {
        val r = host.resolve(40.0, 120.0, 12.0)
        assertEquals(BlankKind.NORMAL, r.kind)
        assertTrue(!r.recovered)
    }

    @Test
    fun `六类工厂返回对象字段齐全无空引用`() {
        val all = listOf(host.empty(), host.zeroBase(), host.negativeShaft(), host.allNan(), host.huge(), host.tiny())
        for (item in all) {
            assertTrue(item.message.isNotEmpty())
            assertTrue(item.baseD > 0.0)
            assertTrue(item.shaftH > 0.0)
            assertTrue(item.socketD > 0.0)
        }
    }

    @Test
    fun `同工厂两次产出一致幂等`() {
        assertEquals(host.empty(), host.empty())
        assertEquals(host.huge(), host.huge())
    }

    @Test
    fun `空列表汇总返回全零确定对象`() {
        val s = stats.summarize(emptyList())
        assertEquals(0, s.total)
        assertEquals(0, s.recoveredCount)
        assertEquals(0.0, s.recoveryRate, 1.0e-6)
        assertTrue(s.defaultsConsistent)
    }

    @Test
    fun `汇总按情形分别计数`() {
        val items = listOf(host.empty(), host.zeroBase(), host.normalSample())
        val s = stats.summarize(items)
        assertEquals(3, s.total)
        assertEquals(2, s.recoveredCount)
        assertEquals(1, s.normalCount)
        assertEquals(1, s.byKind[BlankKind.EMPTY])
        assertEquals(1, s.byKind[BlankKind.ZERO_BASE])
    }

    @Test
    fun `恢复率等于兜底条数除以总数`() {
        val items = listOf(host.allNan(), host.allNan(), host.normalSample())
        val s = stats.summarize(items)
        assertEquals(2.0 / 3.0, s.recoveryRate, 1.0e-6)
    }

    @Test
    fun `兜底对象缺省尺寸全部一致`() {
        val items = listOf(host.empty(), host.tiny(), host.huge())
        val s = stats.summarize(items)
        assertTrue(s.defaultsConsistent)
    }

    @Test
    fun `resolve 单字段 NaN 仍归全 NaN 兜底`() {
        val r = host.resolve(40.0, Double.NaN, 12.0)
        assertEquals(BlankKind.ALL_NAN, r.kind)
    }

    @Test
    fun `极巨判定覆盖杆高与插座径`() {
        val byShaft = host.resolve(40.0, 900.0, 12.0)
        val bySocket = host.resolve(40.0, 120.0, 160.0)
        assertEquals(BlankKind.HUGE, byShaft.kind)
        assertEquals(BlankKind.HUGE, bySocket.kind)
    }

    /** 辅助：构造一条正常尺寸对象，供汇总计数对照。 */
    private fun normalSample(): BlankFallback {
        return host.resolve(40.0, 120.0, 12.0)
    }
}
