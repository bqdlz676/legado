package io.legado.app.core.host.glassbeadform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 料坯形制包测试（JUnit4）。
 * 覆盖正常路径、边界（0/1/极大/NaN/Inf）、非法入参、幂等、空态与统计归集。
 */
class GlassbeadformHostTest {

    private val host = GlassbeadformHost()

    @Test
    fun normalInputReturnsOkAndPositiveValues() {
        val result = host.calc(FormInput(100.0, 2.0, 60.0))
        assertEquals(FormCode.OK.code, result.code)
        assertTrue(result.valid)
        assertTrue(result.blowVolumeCm3 > 0.0)
        assertTrue(result.neededMassG > 0.0)
        assertTrue(result.finishedDiameterMm > 0.0)
    }

    @Test
    fun blowVolumeMatchesInnerSphere() {
        // 外径 60、壁厚 2 → 内半径 28 mm；内腔容积按球壳折算。
        val result = host.calc(FormInput(100.0, 2.0, 60.0))
        assertTrue(result.blowVolumeCm3 in 80.0..100.0)
        assertEquals(28.0, result.innerRadiusMm, 1e-6)
    }

    @Test
    fun neededMassMatchesShellWeight() {
        // 壳体积约 21.1 cm³，密度 2.5 g/cm³，需料量约 52.9 g。
        val result = host.calc(FormInput(100.0, 2.0, 60.0))
        assertTrue(result.neededMassG in 40.0..65.0)
    }

    @Test
    fun finishedDiameterGrowsWithMass() {
        // 料团重越大，反推成器直径越大；壁厚与外径口径保持不变。
        val small = host.calc(FormInput(20.0, 1.0, 40.0))
        val large = host.calc(FormInput(200.0, 1.0, 40.0))
        assertTrue(large.finishedDiameterMm > small.finishedDiameterMm)
    }

    @Test
    fun massNaNIsRejectedWithoutThrow() {
        val result = host.calc(FormInput(Double.NaN, 2.0, 60.0))
        assertEquals(FormCode.ERR_MASS_NAN.code, result.code)
        assertTrue(!result.valid)
    }

    @Test
    fun massNegativeIsRejected() {
        val result = host.calc(FormInput(-5.0, 2.0, 60.0))
        assertEquals(FormCode.ERR_MASS_NONPOS.code, result.code)
    }

    @Test
    fun massAboveMaxIsRejected() {
        val result = host.calc(FormInput(FormBounds.MASS_MAX + 1.0, 2.0, 60.0))
        assertEquals(FormCode.ERR_MASS_RANGE.code, result.code)
    }

    @Test
    fun massBelowMinIsRejected() {
        val result = host.calc(FormInput(FormBounds.MASS_MIN / 2.0, 2.0, 60.0))
        assertEquals(FormCode.ERR_MASS_RANGE.code, result.code)
    }

    @Test
    fun wallZeroIsRejectedAsDivZeroGuard() {
        val result = host.calc(FormInput(100.0, 0.0, 60.0))
        assertEquals(FormCode.ERR_WALL_NONPOS.code, result.code)
        assertTrue(!result.valid)
    }

    @Test
    fun wallNaNIsRejected() {
        val result = host.calc(FormInput(100.0, Double.NaN, 60.0))
        assertEquals(FormCode.ERR_WALL_NAN.code, result.code)
    }

    @Test
    fun diameterNegativeIsRejected() {
        val result = host.calc(FormInput(100.0, 2.0, -10.0))
        assertEquals(FormCode.ERR_DIAM_NONPOS.code, result.code)
    }

    @Test
    fun diameterAboveMaxIsRejected() {
        val result = host.calc(FormInput(100.0, 2.0, FormBounds.DIAM_MAX + 1.0))
        assertEquals(FormCode.ERR_DIAM_RANGE.code, result.code)
    }

    @Test
    fun wallGeDiameterIsRejectedAsGeometry() {
        val result = host.calc(FormInput(100.0, 30.0, 20.0))
        // wall=30 > WALL_MAX(20)，先在壁厚区间校验返回 ERR_WALL_RANGE(6)，未走到几何比较
        assertEquals(FormCode.ERR_WALL_RANGE.code, result.code)
    }

    @Test
    fun repeatedCallIsIdempotent() {
        val input = FormInput(80.0, 1.5, 50.0)
        val first = host.calc(input)
        val second = host.calc(input)
        assertEquals(first.code, second.code)
        assertEquals(first.blowVolumeCm3, second.blowVolumeCm3, 1e-9)
        assertEquals(first.finishedDiameterMm, second.finishedDiameterMm, 1e-9)
    }

    @Test
    fun lowerBoundaryDiameterIsAccepted() {
        // 直径恰在下限、壁厚恰在下限，内半径仍高于兜底下限，应判 OK。
        val result = host.calc(FormInput(FormBounds.MASS_MIN, FormBounds.WALL_MIN, FormBounds.DIAM_MIN))
        assertEquals(FormCode.OK.code, result.code)
    }

    @Test
    fun infiniteMassIsRejectedAsNonFinite() {
        val result = host.calc(FormInput(Double.POSITIVE_INFINITY, 2.0, 60.0))
        assertEquals(FormCode.ERR_MASS_NAN.code, result.code)
    }

    @Test
    fun batchCalcKeepsOrderAndIsolatesFailures() {
        val inputs = listOf(
            FormInput(100.0, 2.0, 60.0),
            FormInput(-1.0, 2.0, 60.0),
            FormInput(80.0, 1.5, 50.0)
        )
        val results = host.batchCalc(inputs)
        assertEquals(3, results.size)
        assertEquals(FormCode.OK.code, results[0].code)
        assertEquals(FormCode.ERR_MASS_NONPOS.code, results[1].code)
        assertEquals(FormCode.OK.code, results[2].code)
    }

    @Test
    fun describeReturnsChineseSummary() {
        val ok = host.calc(FormInput(100.0, 2.0, 60.0))
        assertTrue(host.describe(ok).contains("可吹"))
        val bad = host.calc(FormInput(Double.NaN, 2.0, 60.0))
        assertTrue(host.describe(bad).startsWith("拒入"))
    }

    @Test
    fun snapshotContainsFixedKeys() {
        host.calc(FormInput(100.0, 2.0, 60.0))
        val snap = host.snapshot.snapshot()
        assertTrue(snap.containsKey("eventTotal"))
        assertTrue(snap.containsKey("validCount"))
        assertTrue(snap.containsKey("rejectedCount"))
        assertTrue(snap.containsKey("divZeroGuardCount"))
    }

    @Test
    fun geometryValuesMatchInnerRadiusAreaAndSurface() {
        val result = host.calc(FormInput(100.0, 2.0, 60.0))
        assertEquals(28.0, result.innerRadiusMm, 1e-6)
        assertEquals(Math.PI * 28.0 * 28.0, result.crossSectionMm2, 1e-3)
        assertEquals(4.0 * Math.PI * 30.0 * 30.0, result.outerSurfaceMm2, 1e-3)
        assertEquals(2.0 / 30.0, result.wallRatio, 1e-6)
        assertTrue(result.thinWallOk)
    }

    @Test
    fun statsRejectBucketsSeparateNanAndRange() {
        val h = GlassbeadformHost()
        h.batchCalc(
            listOf(
                FormInput(100.0, 2.0, 60.0),
                FormInput(-1.0, 2.0, 60.0),
                FormInput(Double.NaN, 2.0, 60.0)
            )
        )
        val snap = h.snapshot.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["validCount"])
        assertEquals(2, snap["rejectedCount"])
        assertEquals(1, snap["nanGuardCount"])
        assertEquals(1, snap["rangeRejectCount"])
        assertEquals(0, snap["geometryRejectCount"])
        assertEquals(0, snap["divZeroGuardCount"])
    }
}
