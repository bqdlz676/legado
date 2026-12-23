package io.legado.app.core.a2.relativity2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * relativity2（Relativity 洛伦兹/时间膨胀/长度收缩，Gravity 引力红移/双生子，Relativity2Stats 画像）纯 JVM 单测。
 *
 * 口径回源生产件 KDoc：γ = 1/sqrt(1−β²)，β = v/c；固有时 τ = t/γ；收缩长 L = L0/γ；
 * 弱场 z ≈ GM/(rc²)；双生子分段求固有时再相加。每条用例标注改坏哪条规则会红。
 */
class Relativity2Test {

    // ── 洛伦兹因子 ──

    /** 正常：静止速度为 0，γ = 1。 */
    @Test
    fun zeroSpeedGammaIsOne() {
        val r = Lorentz.gamma(0.0)
        assertEquals(1.0, r.gamma, 1e-9)
        assertFalse(r.invalid)
        assertFalse(r.clamped)
    }

    /** 正常：半光速 γ = 1/sqrt(0.75) ≈ 1.1547。 */
    @Test
    fun halfSpeedGammaMatchesValue() {
        val r = Lorentz.gamma(0.5 * SPEED_OF_LIGHT)
        assertEquals(1.154700538, r.gamma, 1e-6)
        assertFalse(r.invalid)
    }

    /** 非法：达到光速 β=1，γ 发散，判 invalid。 */
    @Test
    fun lightSpeedIsInvalid() {
        val r = Lorentz.gamma(SPEED_OF_LIGHT)
        assertTrue(r.invalid)
        assertTrue(r.gamma.isNaN())
    }

    /** 边界：负速度截到 0，γ 取 1 并标 clamped。 */
    @Test
    fun negativeSpeedClampedToZero() {
        val r = Lorentz.gamma(-1000.0)
        assertTrue(r.clamped)
        assertEquals(1.0, r.gamma, 1e-9)
        assertFalse(r.invalid)
    }

    /** 非法：速度 NaN，判 invalid。 */
    @Test
    fun nanSpeedIsInvalid() {
        val r = Lorentz.gamma(Double.NaN)
        assertTrue(r.invalid)
    }

    // ── 时间膨胀 / 长度收缩 ──

    /** 正常：坐标时 10s、半光速，固有时 ≈ 8.66s。 */
    @Test
    fun timeDilationProperIsShorter() {
        val r = TimeDilation.dilate(10.0, 0.5 * SPEED_OF_LIGHT)
        assertEquals(8.660254038, r.properTime, 1e-6)
        assertFalse(r.invalid)
    }

    /** 正常：固有长度 100、半光速，收缩长 ≈ 86.6。 */
    @Test
    fun lengthContractionShorter() {
        val r = LengthContraction.contract(100.0, 0.5 * SPEED_OF_LIGHT)
        assertEquals(86.60254038, r.contractedLength, 1e-6)
        assertFalse(r.invalid)
    }

    /** 非法：固有长度为负，判 invalid。 */
    @Test
    fun negativeProperLengthIsInvalid() {
        val r = LengthContraction.contract(-10.0, 0.0)
        assertTrue(r.invalid)
    }

    // ── 引力红移 ──

    /** 正常：地球质量 / 半径弱场下 z 为小正数，时间因子略小于 1。 */
    @Test
    fun earthWeakFieldRedshiftPositive() {
        val r = GravitationalRedshift.shift(massKg = 5.972e24, radiusM = 6.371e6)
        assertFalse(r.invalid)
        assertTrue(r.z > 0.0)
        assertTrue(r.timeFactor < 1.0)
    }

    /** 非法：半径非正，判 invalid。 */
    @Test
    fun nonPositiveRadiusIsInvalid() {
        val r = GravitationalRedshift.shift(5.972e24, 0.0)
        assertTrue(r.invalid)
    }

    /** 非法：半径压到史瓦西半径内，因子开方无实值，判 invalid。 */
    @Test
    fun blackHoleFieldIsInvalid() {
        val r = GravitationalRedshift.shift(massKg = 1.989e30, radiusM = 1000.0)
        assertTrue(r.invalid)
    }

    // ── 双生子往返 ──

    /** 正常：往返均半光速、地面 10s，飞船固有时 ≈ 8.66s，年龄差 ≈ 1.34s。 */
    @Test
    fun twinTripProperLessThanEarth() {
        val r = TwinParadox.travel(10.0, 0.5 * SPEED_OF_LIGHT, 0.5 * SPEED_OF_LIGHT)
        assertFalse(r.invalid)
        assertEquals(8.660254038, r.totalProper, 1e-6)
        assertEquals(10.0 - r.totalProper, r.ageGap, 1e-6)
    }

    /** 边界：往返均静止，飞船固有时等于地面时长，年龄差 0。 */
    @Test
    fun twinZeroSpeedMatchesEarth() {
        val r = TwinParadox.travel(10.0, 0.0, 0.0)
        assertEquals(10.0, r.totalProper, 1e-9)
        assertEquals(0.0, r.ageGap, 1e-9)
        assertFalse(r.invalid)
    }

    /** 非法：任一段达到光速，整趟往返判 invalid。 */
    @Test
    fun twinLightSpeedLegIsInvalid() {
        val r = TwinParadox.travel(10.0, SPEED_OF_LIGHT, 0.0)
        assertTrue(r.invalid)
        assertTrue(r.totalProper.isNaN())
    }

    /** 画像：洛伦兹 / 时间 / 长度 / 红移 / 双生子并进同一累加器，快照对账；空基线归零。 */
    @Test
    fun statsRecorderAccumulatesMarks() {
        val recorder = Relativity2StatsRecorder()
        recorder.recordLorentz(Lorentz.gamma(0.5 * SPEED_OF_LIGHT))
        recorder.recordTime(TimeDilation.dilate(10.0, 0.5 * SPEED_OF_LIGHT))
        recorder.recordLength(LengthContraction.contract(100.0, 0.5 * SPEED_OF_LIGHT))
        recorder.recordRedshift(GravitationalRedshift.shift(5.972e24, 6.371e6))
        recorder.recordTwin(TwinParadox.travel(10.0, 0.5 * SPEED_OF_LIGHT, 0.5 * SPEED_OF_LIGHT))
        val snapshot = recorder.snapshot()
        assertEquals(5, snapshot.calls)
        assertEquals(1, snapshot.redshiftCount)
        assertTrue(snapshot.averageGamma > 1.0)
        assertEquals(0L, Relativity2Stats.Empty.calls)
    }
}
