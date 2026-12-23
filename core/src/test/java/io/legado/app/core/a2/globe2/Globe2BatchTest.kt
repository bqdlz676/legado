package io.legado.app.core.a2.globe2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * globe2 三件（SphereGridIndexer / HemisphereVisibility / GlobeGridStats）纯 JVM 单测。
 *
 * 口径回源生产件 KDoc：纬度越界夹到极点、经度环绕到 [-180,180)；跨度非正判 Invalid；
 * 半球判定走单位向量点积；非法路径不抛异常、不返回 null，落到显式三态与兜底值。
 */
class Globe2BatchTest {

    /** 正常：合法纬度原值返回，记 Assumed。 */
    @Test
    fun latitudeKeptInRange() {
        val out = SphereGridIndexer.normalizeLatitude(30.0)
        assertEquals(30.0, out.value, 1e-9)
        assertEquals(GeoState.Assumed, out.state)
    }

    /** 边界：纬度 95 度夹到北极 90 度，记 Clamped。 */
    @Test
    fun latitudeBeyondPoleIsClamped() {
        val out = SphereGridIndexer.normalizeLatitude(95.0)
        assertEquals(90.0, out.value, 1e-9)
        assertEquals(GeoState.Clamped, out.state)
    }

    /** 非法：纬度 NaN 判 Invalid，兜底 0，不抛异常。 */
    @Test
    fun nanLatitudeIsInvalid() {
        val out = SphereGridIndexer.normalizeLatitude(Double.NaN)
        assertEquals(0.0, out.value, 1e-9)
        assertEquals(GeoState.Invalid, out.state)
    }

    /** 正常：经度 190 度环绕到 -170 度。 */
    @Test
    fun longitudeWrapsPositive() {
        val out = SphereGridIndexer.normalizeLongitude(190.0)
        assertEquals(-170.0, out.value, 1e-9)
        assertEquals(GeoState.Clamped, out.state)
    }

    /** 正常：经度 -190 度环绕到 170 度。 */
    @Test
    fun longitudeWrapsNegative() {
        val out = SphereGridIndexer.normalizeLongitude(-190.0)
        assertEquals(170.0, out.value, 1e-9)
        assertEquals(GeoState.Clamped, out.state)
    }

    /** 非法：网格跨度 0 判 Invalid，兜底 1 度。 */
    @Test
    fun zeroCellDegreesIsInvalid() {
        val out = SphereGridIndexer.normalizeCellDegrees(0.0)
        assertEquals(1.0, out.value, 1e-9)
        assertEquals(GeoState.Invalid, out.state)
    }

    /** 正常：0,0 点按 30 度跨度编号到固定行列。 */
    @Test
    fun indexCellNormal() {
        val out = SphereGridIndexer.indexCell(0.0, 0.0, 30.0)
        assertEquals(3, out.value.row)
        assertEquals(6, out.value.col)
        assertEquals(GeoState.Assumed, out.state)
    }

    /** 非法：跨度 NaN 编号兜底 (0,0)，记 Invalid，不抛异常。 */
    @Test
    fun indexCellInvalidFallback() {
        val out = SphereGridIndexer.indexCell(0.0, 0.0, Double.NaN)
        assertEquals(0, out.value.row)
        assertEquals(0, out.value.col)
        assertEquals(GeoState.Invalid, out.state)
    }

    /** 正常：盒内点位原值通过边界夹取。 */
    @Test
    fun clampInsideBoundsKept() {
        val out = SphereGridIndexer.clampToBounds(10.0, 20.0, -30.0, 30.0, -40.0, 40.0)
        assertEquals(10.0, out.value.first, 1e-9)
        assertEquals(GeoState.Assumed, out.state)
    }

    /** 边界：盒外点位压到边界上，记 Clamped。 */
    @Test
    fun clampOutsideBoundsClamped() {
        val out = SphereGridIndexer.clampToBounds(50.0, -60.0, -30.0, 30.0, -40.0, 40.0)
        assertEquals(30.0, out.value.first, 1e-9)
        assertEquals(-40.0, out.value.second, 1e-9)
        assertEquals(GeoState.Clamped, out.state)
    }

    /** 非法：边界盒上下限颠倒判 Invalid，兜底角 (0,0)。 */
    @Test
    fun reversedBoundsBoxIsInvalid() {
        val out = SphereGridIndexer.clampToBounds(0.0, 0.0, 30.0, -30.0, -40.0, 40.0)
        assertEquals(GeoState.Invalid, out.state)
        assertEquals(0.0, out.value.first, 1e-9)
    }

    /** 正常：对径目标在对侧半球，判 HIDDEN。 */
    @Test
    fun antipodalTargetIsHidden() {
        val result = HemisphereVisibility.test(0.0, 0.0, 0.0, 180.0)
        assertEquals(FaceVerdict.HIDDEN, result.verdict)
        assertTrue(result.dot < 0.0)
        assertEquals(GeoState.Assumed, result.state)
    }

    /** 正常：同一点位在视点半球内，判 VISIBLE。 */
    @Test
    fun samePointIsVisible() {
        val result = HemisphereVisibility.test(20.0, 30.0, 20.0, 30.0)
        assertEquals(FaceVerdict.VISIBLE, result.verdict)
        assertTrue(result.dot > 0.0)
    }

    /** 第二支路：30 度张角内的同点位判 VISIBLE；非法张角判 Invalid 兜底 HIDDEN。 */
    @Test
    fun coneVisibleAndInvalidAngle() {
        val ok = HemisphereVisibility.inCone(0.0, 0.0, 0.0, 0.0, 30.0)
        assertEquals(FaceVerdict.VISIBLE, ok.verdict)
        val bad = HemisphereVisibility.inCone(0.0, 0.0, 0.0, 0.0, 0.0)
        assertEquals(FaceVerdict.HIDDEN, bad.verdict)
        assertEquals(GeoState.Invalid, bad.state)
    }

    /** 正常：画像累加器归类编号与可见性结果，空基线各字段归零。 */
    @Test
    fun statsRecorderAccumulatesAndEmptyBaseline() {
        val recorder = GlobeGridStatsRecorder()
        recorder.recordCell(SphereGridIndexer.indexCell(0.0, 0.0, 30.0).value)
        recorder.recordResult(HemisphereVisibility.test(0.0, 0.0, 0.0, 180.0))
        recorder.recordResult(HemisphereVisibility.test(20.0, 30.0, 20.0, 30.0))
        val stats = recorder.snapshot()
        assertEquals(3L, stats.indexCount)
        assertTrue(stats.hiddenCount >= 1)
        assertTrue(stats.visibleCount >= 1)
        assertEquals(0L, GlobeGridStats.Empty.invalidCount)
        assertEquals(0L, GlobeGridStats.Empty.visibleCount)
    }
}
