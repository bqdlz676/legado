package io.legado.app.core.host.jacquardbarblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 六种兜底层单测：六类输入各归其位，安全值在界内，全程不抛异常。 */
class JacquardBarBlankHostTest {

    private val host = JacquardBarBlankHost()
    private val stats = JacquardBarBlankStats()

    @Test
    fun `空花板归入空花板类且返回确定对象`() {
        val r = host.analyze(RawBoard(0, 0.0, 0.0))
        assertEquals(BlankCase.EMPTY.code, r.caseCode)
        assertEquals(0, r.safeHoles)
        assertTrue(r.note.isNotBlank())
    }

    @Test
    fun `零孔数归入零孔类`() {
        val r = host.analyze(RawBoard(0, 100.0, 5.0))
        assertEquals(BlankCase.ZERO_HOLES.code, r.caseCode)
    }

    @Test
    fun `负板厚归入负板厚类并钳到下限`() {
        val r = host.analyze(RawBoard(20, 100.0, -3.0))
        assertEquals(BlankCase.NEG_THICKNESS.code, r.caseCode)
        assertEquals(BlankLimits.MIN_THICKNESS, r.safeThickness, 0.0)
    }

    @Test
    fun `全 NaN 归入全 NaN 类并回退默认规格`() {
        val r = host.analyze(RawBoard(20, Double.NaN, Double.NaN))
        assertEquals(BlankCase.ALL_NAN.code, r.caseCode)
        assertEquals(BlankLimits.DEFAULT_LENGTH, r.safeLength, 0.0)
        assertEquals(BlankLimits.DEFAULT_THICKNESS, r.safeThickness, 0.0)
    }

    @Test
    fun `极巨输入归入超限类并钳到上限`() {
        val r = host.analyze(RawBoard(20000, 100.0, 5.0))
        assertEquals(BlankCase.OVERSIZE.code, r.caseCode)
        assertEquals(BlankLimits.MAX_HOLES, r.safeHoles)
    }

    @Test
    fun `极微输入归入极微类并钳到下限`() {
        val r = host.analyze(RawBoard(20, 0.5, 5.0))
        assertEquals(BlankCase.TINY.code, r.caseCode)
        assertEquals(BlankLimits.MIN_LENGTH, r.safeLength, 0.0)
    }

    @Test
    fun `六类分支均返回对象不抛异常`() {
        val boards = listOf(
            RawBoard(0, 0.0, 0.0),
            RawBoard(0, 100.0, 5.0),
            RawBoard(20, 100.0, -3.0),
            RawBoard(20, Double.NaN, Double.NaN),
            RawBoard(20000, 100.0, 5.0),
            RawBoard(20, 0.5, 5.0)
        )
        boards.forEach { assertTrue(host.analyze(it).errorCode >= 0) }
    }

    @Test
    fun `每条结果分类代码与说明非空`() {
        val r = host.analyze(RawBoard(30, 120.0, 6.0))
        assertTrue(r.caseCode.isNotBlank())
        assertTrue(r.caseLabel.isNotBlank())
    }

    @Test
    fun `同一原始板两次兜底结果一致幂等`() {
        val raw = RawBoard(15, 80.0, -1.0)
        assertEquals(host.analyze(raw), host.analyze(raw))
    }

    @Test
    fun `空列表兜底汇总不崩溃`() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.totalCount)
        assertEquals(0.0, summary.avgSafeLength, 0.0)
    }

    @Test
    fun `六类兜底在汇总中分别计数`() {
        val results = listOf(
            host.analyze(RawBoard(0, 0.0, 0.0)),
            host.analyze(RawBoard(0, 100.0, 5.0)),
            host.analyze(RawBoard(20, 100.0, -3.0)),
            host.analyze(RawBoard(20, Double.NaN, Double.NaN)),
            host.analyze(RawBoard(20000, 100.0, 5.0)),
            host.analyze(RawBoard(20, 0.5, 5.0))
        )
        val summary = stats.summarize(results)
        assertEquals(1, summary.emptyCount)
        assertEquals(1, summary.zeroHolesCount)
        assertEquals(1, summary.negThicknessCount)
        assertEquals(1, summary.allNanCount)
        assertEquals(1, summary.oversizeCount)
        assertEquals(1, summary.tinyCount)
    }

    @Test
    fun `钳制后安全值全部落在界内`() {
        val results = listOf(
            host.analyze(RawBoard(20000, 99999.0, 200.0)),
            host.analyze(RawBoard(20, 0.2, 0.05)),
            host.analyze(RawBoard(20, 100.0, -3.0))
        )
        results.forEach {
            assertTrue(it.safeLength in BlankLimits.MIN_LENGTH..BlankLimits.MAX_LENGTH)
            assertTrue(it.safeThickness in BlankLimits.MIN_THICKNESS..BlankLimits.MAX_THICKNESS)
        }
    }

    @Test
    fun `单项板长无穷大归入超限类`() {
        val r = host.analyze(RawBoard(20, Double.POSITIVE_INFINITY, 5.0))
        assertEquals(BlankCase.OVERSIZE.code, r.caseCode)
    }

    @Test
    fun `负板长归入极微类并钳到下限`() {
        val r = host.analyze(RawBoard(20, -2.0, 5.0))
        assertEquals(BlankCase.TINY.code, r.caseCode)
        assertEquals(BlankLimits.MIN_LENGTH, r.safeLength, 0.0)
    }

    @Test
    fun `正常板归入正常类错误码为零`() {
        val r = host.analyze(RawBoard(30, 120.0, 6.0))
        assertEquals(BlankCase.NORMAL.code, r.caseCode)
        assertEquals(0, r.errorCode)
    }

    @Test
    fun `汇总区分正常条目与兜底条目`() {
        val results = listOf(
            host.analyze(RawBoard(30, 120.0, 6.0)),
            host.analyze(RawBoard(0, 100.0, 5.0))
        )
        val summary = stats.summarize(results)
        assertEquals(1, summary.normalCount)
        assertEquals(1, summary.fallbackCount)
    }

    @Test
    fun `负孔数归入零孔类并钳零`() {
        val r = host.analyze(RawBoard(-4, 100.0, 5.0))
        assertEquals(BlankCase.ZERO_HOLES.code, r.caseCode)
        assertEquals(0, r.safeHoles)
    }

    @Test
    fun `single thickness infinite falls into oversize`() {
        val r = host.analyze(RawBoard(20, 100.0, Double.POSITIVE_INFINITY))
        assertEquals(BlankCase.OVERSIZE.code, r.caseCode)
    }

    @Test
    fun `tiny thickness raised to lower bound`() {
        val r = host.analyze(RawBoard(20, 100.0, 0.05))
        assertEquals(BlankCase.TINY.code, r.caseCode)
        assertEquals(BlankLimits.MIN_THICKNESS, r.safeThickness, 0.0)
    }

    @Test
    fun `stats clamp length count and fallback ratio`() {
        val results = listOf(
            host.analyze(RawBoard(20000, 99999.0, 200.0)),
            host.analyze(RawBoard(30, 120.0, 6.0)),
        )
        val summary = stats.summarize(results)
        assertEquals(1, summary.clampLengthCount)
        assertEquals(0.5, summary.fallbackRatio, 0.001)
    }

    @Test
    fun `normal board length margin reads back`() {
        val r = host.analyze(RawBoard(30, 120.0, 6.0))
        assertEquals(BlankLimits.MAX_LENGTH - 120.0, r.lengthMargin, 0.0)
    }
}
