package io.legado.app.core.host.framejointblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底主机测试：覆盖六个工厂、resolve 路由、确定性、限内钳制与统计一致性。
 */
class FramejointBlankHostTest {

    private val host = FramejointBlankHost()

    @Test
    fun `空匾面工厂返回确定对象`() {
        val m = host.emptyPlaque()
        assertNotNull(m)
        assertEquals(BlankCase.EMPTY_PLAQUE, m.caseTag)
    }

    @Test
    fun `零匾长工厂安全长为零`() {
        val m = host.zeroLength()
        assertEquals(0.0, m.safeLength, 1e-9)
        assertEquals(BlankCase.ZERO_LENGTH, m.caseTag)
    }

    @Test
    fun `负匾高工厂高度钳到下限`() {
        val m = host.negativeHeight()
        assertEquals(FramejointBlankSpec.MIN_HEIGHT, m.safeHeight, 1e-9)
        assertEquals(BlankCase.NEG_HEIGHT, m.caseTag)
    }

    @Test
    fun `全 NaN 工厂安全值回退默认口径`() {
        val m = host.allNaN()
        assertEquals(FramejointBlankSpec.DEFAULT_LENGTH, m.safeLength, 1e-9)
        assertEquals(FramejointBlankSpec.DEFAULT_HEIGHT, m.safeHeight, 1e-9)
        assertEquals(BlankCase.ALL_NAN, m.caseTag)
    }

    @Test
    fun `极巨工厂长度钳到上限`() {
        val m = host.oversize()
        assertEquals(FramejointBlankSpec.MAX_LENGTH, m.safeLength, 1e-9)
        assertEquals(BlankCase.OVERSIZE, m.caseTag)
    }

    @Test
    fun `极微工厂长宽钳到下限`() {
        val m = host.undersize()
        assertEquals(FramejointBlankSpec.MIN_LENGTH, m.safeLength, 1e-9)
        assertEquals(FramejointBlankSpec.MIN_HEIGHT, m.safeHeight, 1e-9)
        assertEquals(BlankCase.UNDERSIZE, m.caseTag)
    }

    @Test
    fun `六种兜底工厂结果均非空`() {
        assertNotNull(host.emptyPlaque())
        assertNotNull(host.zeroLength())
        assertNotNull(host.negativeHeight())
        assertNotNull(host.allNaN())
        assertNotNull(host.oversize())
        assertNotNull(host.undersize())
    }

    @Test
    fun `正常输入路由为正常态`() {
        val m = host.resolve(120.0, 40.0, 4)
        assertEquals(BlankCase.NORMAL, m.caseTag)
        assertEquals(FramejointBlankSpec.CODE_OK, m.errorCode)
    }

    @Test
    fun `resolve 零长路由到零匾长分支`() {
        val m = host.resolve(0.0, 30.0, 3)
        assertEquals(BlankCase.ZERO_LENGTH, m.caseTag)
    }

    @Test
    fun `resolve 负高路由到负匾高分支`() {
        val m = host.resolve(100.0, -3.0, 3)
        assertEquals(BlankCase.NEG_HEIGHT, m.caseTag)
    }

    @Test
    fun `resolve 非有限值路由到全 NaN 分支`() {
        val m = host.resolve(Double.NaN, 30.0, 3)
        assertEquals(BlankCase.ALL_NAN, m.caseTag)
    }

    @Test
    fun `同一输入两次兜底结果等值确定性`() {
        val first = host.resolve(120.0, 40.0, 4)
        val second = host.resolve(120.0, 40.0, 4)
        assertEquals(first, second)
    }

    @Test
    fun `兜底条目错误码标明对应分支`() {
        val m = host.resolve(0.0, 30.0, 3)
        assertEquals(FramejointBlankSpec.CODE_FALLBACK_ZERO_LENGTH, m.errorCode)
    }

    @Test
    fun `钳制后安全值落在限值以内`() {
        val over = host.oversize()
        assertTrue(over.safeLength <= FramejointBlankSpec.MAX_LENGTH)
        val under = host.undersize()
        assertTrue(under.safeLength >= FramejointBlankSpec.MIN_LENGTH)
        assertTrue(under.safeHeight >= FramejointBlankSpec.MIN_HEIGHT)
    }

    @Test
    fun `兜底对象安全值全部有限`() {
        val all = listOf(host.emptyPlaque(), host.zeroLength(), host.negativeHeight(),
            host.allNaN(), host.oversize(), host.undersize())
        all.forEach { assertTrue(host.safeValuesFinite(it)) }
    }

    @Test
    fun `统计快照情形计数与输入一致`() {
        val rows = listOf(
            host.emptyPlaque(),
            host.zeroLength(),
            host.resolve(120.0, 40.0, 4)
        )
        val snap = FramejointBlankStats().summarize(rows)
        assertEquals(3, snap.total)
        // emptyPlaque、zeroLength 均非 CODE_OK（Stats.kt:28）→ fallback=2；resolve 正常 normal=1
        assertEquals(2, snap.fallbackCount)
        assertEquals(1, snap.normalCount)
        assertTrue(snap.allSafeFinite)
    }

    @Test
    fun `边界含等号合法零字数兜底非有限回默认`() {
        val min = host.resolve(1.0, 1.0, 1)
        assertEquals(BlankCase.NORMAL, min.caseTag)
        val max = host.resolve(600.0, 35.0, 1)
        assertEquals(BlankCase.NORMAL, max.caseTag)
        val noCount = host.resolve(120.0, 40.0, 0)
        assertEquals(BlankCase.UNDERSIZE, noCount.caseTag)

        assertEquals(100.0, host.clampLength(Double.NaN), 1e-9)
        assertEquals(35.0, host.clampHeight(Double.POSITIVE_INFINITY), 1e-9)
    }

    @Test
    fun `混合批次兜底占比情形计数与最大幅度复算`() {
        val rows = listOf(
            host.emptyPlaque(),
            host.zeroLength(),
            host.negativeHeight(),
            host.allNaN(),
            host.oversize(),
            host.undersize(),
            host.resolve(120.0, 40.0, 4)
        )
        val stats = FramejointBlankStats()
        val snap = stats.summarize(rows)
        assertEquals(7, snap.total)
        assertEquals(6, snap.fallbackCount)
        assertEquals(1, snap.normalCount)
        assertEquals(1, stats.countByCase(rows, BlankCase.NORMAL))
        assertEquals(6.0 / 7.0, stats.fallbackRatio(rows), 1e-9)
        assertEquals(1.0 / 7.0, stats.normalRatio(rows), 1e-9)
        assertEquals(500.0, stats.maxDeviation(rows), 1e-9)
    }
}
