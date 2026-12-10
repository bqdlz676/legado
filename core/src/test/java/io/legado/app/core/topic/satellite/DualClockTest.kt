package io.legado.app.core.topic.satellite

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 双钟面板单测：相对论三分量合成与记录净差自洽、晶振日漂独立成路不混入相对论、
 * 地面参考钟零相对论、分歧落不一致；内联样本 + satellites.json 资产集成测。
 */
class DualClockTest {

    /** GPS：SR −7.2087，GR +45.6608，偏心 0，净 +38.4521（回源 satellites.json）。 */
    private fun gpsClock(phonePpm: Double = 0.0) = DualClock(
        satelliteId = "gps",
        srUsPerDay = -7.2087,
        grUsPerDay = 45.6608,
        eccTermUsPerDay = 0.0,
        recordedNetUsPerDay = 38.4521,
        phonePpm = phonePpm,
    )

    @Test
    fun `gps relativity composition equals recorded net`() {
        val clock = gpsClock()
        assertEquals(38.4521, clock.relativityOnlyUsPerDay(), 1e-9)
        assertEquals(38.4521, clock.netUsPerDay(), 1e-9)
        assertTrue(clock.isRelativitySelfConsistent())
        assertTrue(abs(clock.relativityResidualUsPerDay()) < 1e-6)
    }

    @Test
    fun `phone crystal drift stays separate from relativity numbers`() {
        val withoutPpm = gpsClock(0.0)
        val withPpm = gpsClock(20.0)

        // 晶振频偏不得改动相对论两路读数。
        assertEquals(withoutPpm.netUsPerDay(), withPpm.netUsPerDay(), 1e-9)
        assertEquals(withoutPpm.relativityOnlyUsPerDay(), withPpm.relativityOnlyUsPerDay(), 1e-9)

        // 20 ppm × 86400 s = 1.728e6 μs/日 ≈ 1.728 秒/日（observer_runtime 口径）。
        assertEquals(1_728_000.0, withPpm.phoneCrystalUsPerDay(), 1.0)
        assertEquals(1.728, withPpm.phoneCrystalSecondsPerDay(), 1e-6)
        assertEquals(0.0, withoutPpm.phoneCrystalUsPerDay(), 1e-9)
    }

    @Test
    fun `ground reference clock carries zero relativity and crystal only`() {
        val ground = DualClock.groundReference(20.0)
        assertEquals(0.0, ground.relativityOnlyUsPerDay(), 1e-9)
        assertEquals(0.0, ground.netUsPerDay(), 1e-9)
        assertEquals(1.728, ground.phoneCrystalSecondsPerDay(), 1e-6)
        assertTrue(ground.isRelativitySelfConsistent())
    }

    @Test
    fun `mismatched composition flags inconsistent`() {
        val broken = DualClock(
            satelliteId = "broken",
            srUsPerDay = -7.2,
            grUsPerDay = 45.6,
            eccTermUsPerDay = 0.0,
            recordedNetUsPerDay = 1.0,
            phonePpm = 0.0,
        )
        assertFalse(broken.isRelativitySelfConsistent())
    }

    @Test
    fun `asset satellites json gps net equals inline fixture`() {
        val json = SatelliteTestAssets.readText("satellites.json")
        if (json == null) {
            // 目录不可读：fromCatalog 落 DualClockResult.Missing，reason 点名 satellites.json。
            val result = DualClock.fromCatalog(
                sourceAvailable = false,
                satelliteId = "gps",
                srUsPerDay = null, grUsPerDay = null, eccTermUsPerDay = null,
                recordedNetUsPerDay = null, phonePpm = null,
            )
            assertTrue(result is DualClockResult.Missing)
            assertTrue(
                "缺因应点明目录不可读",
                (result as DualClockResult.Missing).reason.contains("satellites.json 不可读"),
            )
            return
        }

        // 首条是 ISS；GPS 净差需先切到 gps 条目块再取，避免读到首条 -24.7209。
        // 正则带捕获组直接取键后数值；取不到落 net_us_per_day 缺件分支。
        val catalogNet = Regex("\"id\"\\s*:\\s*\"gps\"[\\s\\S]*?\"net_us_per_day\"\\s*:\\s*(-?\\d+(?:\\.\\d+)?)")
            .find(json)?.groupValues?.get(1)?.toDoubleOrNull()
        val result = DualClock.fromCatalog(
            sourceAvailable = true,
            satelliteId = "gps",
            srUsPerDay = null, grUsPerDay = null, eccTermUsPerDay = null,
            recordedNetUsPerDay = catalogNet, phonePpm = null,
        )
        if (result is DualClockResult.Complete) {
            assertEquals(catalogNet!!, gpsClock().netUsPerDay(), 1e-6)
        } else {
            // 记录净差缺失：fromCatalog 落 DualClockResult.Missing，reason 点名 net_us_per_day。
            val missing = result as DualClockResult.Missing
            assertTrue("缺因应点明 net_us_per_day", missing.reason.contains("net_us_per_day"))
        }
    }
}
