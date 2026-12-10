package io.legado.app.core.host.kilnform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 火候曲线单测：正例（升温多段）/ 边界（单点、零时长、极值温度）/
 * 非法（空、NaN、无穷、倒序时间、越界）/ 幂等四类齐，断言均为具体值。
 */
class KilnFormHostTest {

    private fun host() = KilnFormHost()

    private fun model(vararg samples: KilnFormSample) =
        KilnFormModel(samples = samples.toList(), ambientTemp = 20.0)

    private fun sample(timeMs: Long, temp: Double) = KilnFormSample(timeMs, temp)

    @Test
    fun `ready normal curve keeps sample and valid count`() {
        val state = host().resolve(
            model(sample(0, 20.0), sample(1000, 80.0), sample(2000, 140.0))
        )
        assertTrue(state is KilnFormState.Ready)
        val stats = (state as KilnFormState.Ready).stats
        assertEquals(3, stats.sampleCount)
        assertEquals(3, stats.validCount)
        assertEquals(0, stats.errorCode)
    }

    @Test
    fun `extremes track min max and peak`() {
        val state = host().resolve(
            model(sample(0, 20.0), sample(1000, 80.0), sample(2000, 140.0), sample(3000, 140.0), sample(4000, 200.0))
        )
        val stats = (state as KilnFormState.Ready).stats
        assertEquals(20.0, stats.minTemp, 1e-9)
        assertEquals(200.0, stats.maxTemp, 1e-9)
        assertEquals(200.0, stats.peakTemp, 1e-9)
        assertEquals(20.0, stats.firstTemp, 1e-9)
        assertEquals(200.0, stats.lastTemp, 1e-9)
    }

    @Test
    fun `average temp divides sum by count`() {
        val state = host().resolve(
            model(sample(0, 20.0), sample(1000, 80.0), sample(2000, 140.0), sample(3000, 140.0), sample(4000, 200.0))
        )
        val stats = (state as KilnFormState.Ready).stats
        assertEquals(116.0, stats.averageTemp, 1e-9)
    }

    @Test
    fun `mean rise rate averages positive slopes only`() {
        val state = host().resolve(
            model(sample(0, 20.0), sample(1000, 80.0), sample(2000, 140.0), sample(3000, 140.0), sample(4000, 200.0))
        )
        val stats = (state as KilnFormState.Ready).stats
        assertEquals(60.0, stats.meanRiseRatePerSec, 1e-9)
    }

    @Test
    fun `steepest rise keeps largest positive slope`() {
        val state = host().resolve(
            model(sample(0, 20.0), sample(1000, 80.0), sample(2000, 140.0), sample(3000, 140.0), sample(4000, 200.0))
        )
        val stats = (state as KilnFormState.Ready).stats
        assertEquals(60.0, stats.steepestRisePerSec, 1e-9)
    }

    @Test
    fun `segment counts split rising cooling and flat`() {
        val state = host().resolve(
            model(sample(0, 20.0), sample(1000, 80.0), sample(2000, 140.0), sample(3000, 140.0), sample(4000, 200.0))
        )
        val stats = (state as KilnFormState.Ready).stats
        assertEquals(3, stats.risingSegmentCount)
        assertEquals(0, stats.coolingSegmentCount)
    }

    @Test
    fun `plateau count counts one constant run`() {
        val state = host().resolve(
            model(sample(0, 20.0), sample(1000, 80.0), sample(2000, 140.0), sample(3000, 140.0), sample(4000, 200.0))
        )
        val stats = (state as KilnFormState.Ready).stats
        assertEquals(1, stats.plateauCount)
    }

    @Test
    fun `peak offset and time span from first sample`() {
        val state = host().resolve(
            model(sample(0, 20.0), sample(1000, 80.0), sample(2000, 140.0), sample(3000, 140.0), sample(4000, 200.0))
        )
        val stats = (state as KilnFormState.Ready).stats
        assertEquals(4000L, stats.peakTimeOffsetMs)
        assertEquals(4000L, stats.timeSpanMs)
    }

    @Test
    fun `peak shift is positive when peak sits late`() {
        val state = host().resolve(
            model(sample(0, 20.0), sample(1000, 80.0), sample(2000, 140.0), sample(3000, 140.0), sample(4000, 200.0))
        )
        val stats = (state as KilnFormState.Ready).stats
        assertEquals(2.0, stats.peakShiftSec, 1e-9)
    }

    @Test
    fun `ambient headroom is peak minus baseline`() {
        val state = host().resolve(
            model(sample(0, 20.0), sample(1000, 80.0), sample(2000, 140.0), sample(3000, 140.0), sample(4000, 200.0))
        )
        val stats = (state as KilnFormState.Ready).stats
        assertEquals(180.0, stats.ambientHeadroom, 1e-9)
    }

    @Test
    fun `empty sequence returns empty state`() {
        val state = host().resolve(model())
        assertTrue(state is KilnFormState.Empty)
    }

    @Test
    fun `single point degrades with single code`() {
        val state = host().resolve(model(sample(500, 90.0)))
        assertTrue(state is KilnFormState.Degraded)
        val stats = (state as KilnFormState.Degraded).stats
        assertEquals(1, stats.validCount)
        assertEquals(KilnFormStats.CODE_SINGLE, stats.errorCode)
        assertEquals(90.0, stats.peakTemp, 1e-9)
        assertEquals(70.0, stats.ambientHeadroom, 1e-9)
    }

    @Test
    fun `nan temperature fails with nonfinite code`() {
        val state = host().resolve(model(sample(0, 20.0), sample(1000, Double.NaN)))
        assertTrue(state is KilnFormState.Failed)
        assertEquals(KilnFormStats.CODE_NONFINITE, (state as KilnFormState.Failed).stats.errorCode)
    }

    @Test
    fun `infinite temperature fails with nonfinite code`() {
        val state = host().resolve(model(sample(0, 20.0), sample(1000, Double.POSITIVE_INFINITY)))
        assertTrue(state is KilnFormState.Failed)
        assertEquals(KilnFormStats.CODE_NONFINITE, (state as KilnFormState.Failed).stats.errorCode)
    }

    @Test
    fun `descending timestamp fails monotonic check`() {
        val state = host().resolve(model(sample(2000, 20.0), sample(1000, 80.0)))
        assertTrue(state is KilnFormState.Failed)
        assertEquals(KilnFormStats.CODE_NONMONOTONIC, (state as KilnFormState.Failed).stats.errorCode)
    }

    @Test
    fun `below absolute zero fails out of range`() {
        val state = host().resolve(model(sample(0, -300.0)))
        assertTrue(state is KilnFormState.Failed)
        assertEquals(KilnFormStats.CODE_OUTOFRANGE, (state as KilnFormState.Failed).stats.errorCode)
    }

    @Test
    fun `above kiln ceiling fails out of range`() {
        val state = host().resolve(model(sample(0, 1801.0)))
        assertTrue(state is KilnFormState.Failed)
        assertEquals(KilnFormStats.CODE_OUTOFRANGE, (state as KilnFormState.Failed).stats.errorCode)
    }

    @Test
    fun `resolve twice yields identical snapshot`() {
        val m = model(sample(0, 20.0), sample(1000, 80.0), sample(2000, 140.0))
        val first = (host().resolve(m) as KilnFormState.Ready).stats.snapshot()
        val second = (host().resolve(m) as KilnFormState.Ready).stats.snapshot()
        assertEquals(first, second)
    }

    @Test
    fun `duplicate timestamp pair is skipped without divide by zero`() {
        val state = host().resolve(model(sample(0, 20.0), sample(0, 50.0), sample(1000, 80.0)))
        val stats = (state as KilnFormState.Ready).stats
        assertEquals(30.0, stats.meanRiseRatePerSec, 1e-9)
    }

    @Test
    fun `absolute zero boundary stays ready`() {
        val state = host().resolve(model(sample(0, KilnFormStats.MIN_TEMP), sample(1000, 0.0)))
        assertTrue(state is KilnFormState.Ready)
    }

    @Test
    fun `kiln ceiling boundary stays ready`() {
        val state = host().resolve(model(sample(0, 1700.0), sample(1000, KilnFormStats.MAX_TEMP)))
        assertTrue(state is KilnFormState.Ready)
    }

    @Test
    fun `descending curve has zero rise rate two cooling legs`() {
        val state = host().resolve(model(sample(0, 300.0), sample(1000, 200.0), sample(2000, 100.0)))
        val stats = (state as KilnFormState.Ready).stats
        assertEquals(0.0, stats.meanRiseRatePerSec, 1e-9)
        assertEquals(-1.0, stats.peakShiftSec, 1e-9)
        assertEquals(0, stats.risingSegmentCount)
        assertEquals(2, stats.coolingSegmentCount)
        assertEquals(200.0, stats.averageTemp, 1e-9)
    }

    @Test
    fun `large temperature span keeps slope proportion`() {
        val state = host().resolve(model(sample(0, 20.0), sample(1000, 1700.0)))
        val stats = (state as KilnFormState.Ready).stats
        assertEquals(1680.0, stats.meanRiseRatePerSec, 1e-9)
        assertEquals(1680.0, stats.steepestRisePerSec, 1e-9)
    }

    @Test
    fun `constant curve forms one plateau`() {
        val state = host().resolve(model(sample(0, 120.0), sample(1000, 120.0), sample(2000, 120.0)))
        val stats = (state as KilnFormState.Ready).stats
        assertEquals(1, stats.plateauCount)
        assertEquals(0.0, stats.meanRiseRatePerSec, 1e-9)
        assertEquals(0, stats.risingSegmentCount)
        assertEquals(0, stats.coolingSegmentCount)
        assertEquals(2000L, stats.longestPlateauMs)
        assertEquals(KilnFormStats.BAND_IDLE, stats.rateBand)
    }

    @Test
    fun `fast band terminal peak and rising trend on steep climb`() {
        val state = host().resolve(
            model(sample(0, 20.0), sample(1000, 80.0), sample(2000, 140.0), sample(3000, 140.0), sample(4000, 200.0))
        )
        val stats = (state as KilnFormState.Ready).stats
        assertEquals(KilnFormStats.BAND_FAST, stats.rateBand)
        assertTrue(stats.peakIsTerminal)
        assertEquals(KilnFormTrend.RISING.name, stats.trend)
        assertEquals(1.0, stats.peakRatio, 1e-9)
        assertEquals(180.0, stats.fluctuation, 1e-9)
    }

    @Test
    fun `gentle band under slope limit`() {
        val state = host().resolve(model(sample(0, 20.0), sample(1000, 30.0)))
        val stats = (state as KilnFormState.Ready).stats
        assertEquals(KilnFormStats.BAND_GENTLE, stats.rateBand)
        assertEquals(10.0, stats.meanRiseRatePerSec, 1e-9)
    }

    // 手算：速率档 `meanRise < GENTLE_LIMIT(30.0)` 缓升，分界值本身归快升；
    // 1000ms 内升温 30°C，斜率=30/1.0=30.0，不小于阈值，落 FAST。
    @Test
    fun `均值速率恰为三十归快升档`() {
        val state = host().resolve(model(sample(0, 20.0), sample(1000, 50.0)))
        val stats = (state as KilnFormState.Ready).stats
        assertEquals(30.0, stats.meanRiseRatePerSec, 1e-9)
        assertEquals(KilnFormStats.BAND_FAST, stats.rateBand)
    }

    // 手算：恒温判定 `abs(deltaTemp) <= PLATEAU_TOLERANCE(2.0)`，2.0 含边界并入恒温段；
    // 120→122 温差 2.0 计一段恒温，122→124.01 温差 2.01 紧邻容差之外不计。
    @Test
    fun `恒温容差恰为二摄氏度并入恒温段`() {
        val state = host().resolve(
            model(sample(0, 120.0), sample(1000, 122.0), sample(2000, 124.01))
        )
        val stats = (state as KilnFormState.Ready).stats
        assertEquals(1, stats.plateauCount)
    }

    @Test
    fun `mixed trend when rise and fall both appear`() {
        val state = host().resolve(model(sample(0, 20.0), sample(1000, 80.0), sample(2000, 40.0)))
        val stats = (state as KilnFormState.Ready).stats
        assertEquals(KilnFormTrend.MIXED.name, stats.trend)
        assertEquals(1, stats.risingSegmentCount)
        assertEquals(1, stats.coolingSegmentCount)
    }
}
