package io.legado.app.core.host.grainbreakblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底宿主测试：六类非法输入各一条主断言，外加优先级、幂等、空态、不抛异常与复位。
 * 每条断言具体情形码与具体出参，不做占位断言。
 */
class GrainbreakBlankHostTest {

    @Test
    fun `空砻盘归入空盘情形并退零值`() {
        val host = GrainbreakBlankHost()
        val state = host.handle(GrainbreakBlankSpec(0.0, 5.0, 600.0))
        val outcome = (state as GrainbreakBlankState.Degraded).outcome
        assertEquals(GrainbreakBlankCase.EMPTY_DISK.code, outcome.caseCode)
        assertTrue(outcome.handled)
        assertEquals(0.0, outcome.batchKg, 0.0)
    }

    @Test
    fun `零谷层厚归入零层情形`() {
        val host = GrainbreakBlankHost()
        val state = host.handle(GrainbreakBlankSpec(600.0, 0.0, 600.0))
        val outcome = (state as GrainbreakBlankState.Degraded).outcome
        assertEquals(GrainbreakBlankCase.ZERO_LAYER.code, outcome.caseCode)
    }

    @Test
    fun `负转速归入负转速情形`() {
        val host = GrainbreakBlankHost()
        val state = host.handle(GrainbreakBlankSpec(600.0, 5.0, -120.0))
        val outcome = (state as GrainbreakBlankState.Degraded).outcome
        assertEquals(GrainbreakBlankCase.NEGATIVE_RPM.code, outcome.caseCode)
        assertEquals(0.0, outcome.powerKw, 0.0)
    }

    @Test
    fun `三项全 NaN 归入非数值情形`() {
        val host = GrainbreakBlankHost()
        val state = host.handle(GrainbreakBlankSpec(Double.NaN, Double.NaN, Double.NaN))
        val outcome = (state as GrainbreakBlankState.Degraded).outcome
        assertEquals(GrainbreakBlankCase.ALL_NAN.code, outcome.caseCode)
    }

    @Test
    fun `极巨输入归入超上限情形`() {
        val host = GrainbreakBlankHost()
        val state = host.handle(GrainbreakBlankSpec(99999.0, 5.0, 600.0))
        val outcome = (state as GrainbreakBlankState.Degraded).outcome
        assertEquals(GrainbreakBlankCase.OVER_MAX.code, outcome.caseCode)
        assertEquals(REF_BATCH_MAX, outcome.batchKg, 0.0)
        assertEquals(REF_POWER_MAX, outcome.powerKw, 0.0)
    }

    @Test
    fun `极微输入归入低于下限情形`() {
        val host = GrainbreakBlankHost()
        val state = host.handle(GrainbreakBlankSpec(1.0, 5.0, 600.0))
        val outcome = (state as GrainbreakBlankState.Degraded).outcome
        assertEquals(GrainbreakBlankCase.UNDER_MIN.code, outcome.caseCode)
        assertEquals(REF_BATCH_MIN, outcome.batchKg, 0.0)
    }

    @Test
    fun `合法参数进入 Ready 正常态`() {
        val host = GrainbreakBlankHost()
        val state = host.handle(GrainbreakBlankSpec(600.0, 5.0, 600.0))
        assertTrue(state is GrainbreakBlankState.Ready)
        val outcome = (state as GrainbreakBlankState.Ready).outcome
        assertEquals(GrainbreakBlankCase.OK.code, outcome.caseCode)
        assertTrue(outcome.batchKg > 0.0)
    }

    @Test
    fun `兜底出参全部为确定数值非空`() {
        val host = GrainbreakBlankHost()
        host.handle(GrainbreakBlankSpec(0.0, 0.0, -1.0))
        val outcome = host.latest()
        assertTrue(outcome.capacityIndex.isFinite())
        assertTrue(outcome.batchKg.isFinite())
        assertTrue(outcome.powerKw.isFinite())
    }

    @Test
    fun `新宿主为空态基线`() {
        val host = GrainbreakBlankHost()
        val outcome = host.latest()
        assertEquals(false, outcome.handled)
        assertEquals(0, host.stats().samples)
    }

    @Test
    fun `同一非法参数重复承接幂等相等`() {
        val host = GrainbreakBlankHost()
        val first = host.handle(GrainbreakBlankSpec(1.0, 5.0, 600.0))
        val second = host.handle(GrainbreakBlankSpec(1.0, 5.0, 600.0))
        assertEquals(
            (first as GrainbreakBlankState.Degraded).outcome.caseCode,
            (second as GrainbreakBlankState.Degraded).outcome.caseCode
        )
    }

    @Test
    fun `空盘输入全程不抛异常`() {
        val host = GrainbreakBlankHost()
        var reached = 0
        try {
            host.handle(GrainbreakBlankSpec(0.0, 5.0, 600.0))
            reached += 1
        } catch (t: Throwable) {
            reached -= 1
        }
        assertEquals(1, reached)
    }

    @Test
    fun `全 NaN 输入全程不抛异常`() {
        val host = GrainbreakBlankHost()
        var reached = 0
        try {
            host.handle(GrainbreakBlankSpec(Double.NaN, Double.NaN, Double.NaN))
            reached += 1
        } catch (t: Throwable) {
            reached -= 1
        }
        assertEquals(1, reached)
    }

    @Test
    fun `极巨输入全程不抛异常`() {
        val host = GrainbreakBlankHost()
        var reached = 0
        try {
            host.handle(GrainbreakBlankSpec(1.0e12, 300.0, 9.0e9))
            reached += 1
        } catch (t: Throwable) {
            reached -= 1
        }
        assertEquals(1, reached)
    }

    @Test
    fun `单项 NaN 同样归入非数值情形`() {
        val host = GrainbreakBlankHost()
        val state = host.handle(GrainbreakBlankSpec(Double.NaN, 5.0, 600.0))
        assertEquals(
            GrainbreakBlankCase.ALL_NAN.code,
            (state as GrainbreakBlankState.Degraded).outcome.caseCode
        )
    }

    @Test
    fun `分类优先级全 NaN 优先于空盘`() {
        val host = GrainbreakBlankHost()
        val state = host.handle(GrainbreakBlankSpec(Double.NaN, Double.NaN, Double.NaN))
        val outcome = (state as GrainbreakBlankState.Degraded).outcome
        assertEquals(GrainbreakBlankCase.ALL_NAN.code, outcome.caseCode)
        assertTrue(outcome.caseCode != GrainbreakBlankCase.EMPTY_DISK.code)
    }

    @Test
    fun `极巨兜底标记为标定上限参考`() {
        val host = GrainbreakBlankHost()
        val outcome = (host.handle(GrainbreakBlankSpec(99999.0, 5.0, 600.0))
            as GrainbreakBlankState.Degraded).outcome
        assertEquals("标定上限参考", outcome.referenceKind)
    }

    @Test
    fun `复位后各情形计数清零`() {
        val host = GrainbreakBlankHost()
        host.handle(GrainbreakBlankSpec(0.0, 5.0, 600.0))
        host.handle(GrainbreakBlankSpec(1.0, 5.0, 600.0))
        host.reset()
        assertEquals(0, host.stats().samples)
        assertEquals(0, host.stats().emptyDisk)
        assertEquals(0, host.stats().underMin)
    }

    // 边界 · 三项同取下限仍属合法正常态。
    @Test
    fun `三项同取下限落入正常态`() {
        val host = GrainbreakBlankHost()
        val state = host.handle(GrainbreakBlankSpec(120.0, 0.5, 30.0))
        assertTrue(state is GrainbreakBlankState.Ready)
        assertEquals(GrainbreakBlankCase.OK.code,
            (state as GrainbreakBlankState.Ready).outcome.caseCode)
    }

    // 对账 · 三类承接分别落情形计数。
    @Test
    fun `空盘极巨正常三类分项计数回查`() {
        val host = GrainbreakBlankHost()
        host.handle(GrainbreakBlankSpec(0.0, 5.0, 600.0))
        host.handle(GrainbreakBlankSpec(99999.0, 5.0, 600.0))
        host.handle(GrainbreakBlankSpec(600.0, 5.0, 600.0))
        val s = host.stats()
        assertEquals(3, s.samples)
        assertEquals(2, s.recoveredSamples)
        assertEquals(1, s.emptyDisk)
        assertEquals(1, s.overMax)
    }
}
