package io.legado.app.core.a2.warp2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * warp2 三件（Model / Warp2 / Warp2Stats2）纯 JVM 单测。
 *
 * 口径回源生产件 KDoc：M = L·R 先右后左；逆变换行列式近 0 回单位阵标 singular；
 * WRAP 非负取模、CLAMP 夹回边、CROP 越界 inBounds=false；非法域框 / 空点列 INVALID。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Warp2Test {

    private val bounds = Rect2(0.0, 0.0, 10.0, 10.0)

    /** 正例：纯平移把原点移到 (2,3)。 */
    @Test
    fun translateMovesPoint() {
        val m = Warp2.translate(2.0, 3.0)
        val p = Warp2.apply(m, Pt2(0.0, 0.0))
        assertEquals(2.0, p.x, 1e-9)
        assertEquals(3.0, p.y, 1e-9)
    }

    /** 正例：缩放把 (1,2) 拉到 (2,6)。 */
    @Test
    fun scalePoint() {
        val m = Warp2.scale(2.0, 3.0)
        val p = Warp2.apply(m, Pt2(1.0, 2.0))
        assertEquals(2.0, p.x, 1e-9)
        assertEquals(6.0, p.y, 1e-9)
    }

    /** 正例：逆时针 90° 把 (1,0) 转到 (0,1)。 */
    @Test
    fun rotate90Deg() {
        val m = Warp2.rotate(90.0)
        val p = Warp2.apply(m, Pt2(1.0, 0.0))
        assertEquals(0.0, p.x, 1e-9)
        assertEquals(1.0, p.y, 1e-9)
    }

    /** 正例：先缩放 2 倍再平移 (3,4)，(1,1) 落到 (5,6)。 */
    @Test
    fun composeThenApply() {
        val m = Warp2.compose(Warp2.translate(3.0, 4.0), Warp2.scale(2.0, 2.0))
        val p = Warp2.apply(m, Pt2(1.0, 1.0))
        assertEquals(5.0, p.x, 1e-9)
        assertEquals(6.0, p.y, 1e-9)
    }

    /** 正例：缩放矩阵求逆，轴向因子分别为 0.5 与 0.25。 */
    @Test
    fun inverseOfScale() {
        val inv = Warp2.inverse(Warp2.scale(2.0, 4.0))
        assertEquals(0.5, inv.m00, 1e-9)
        assertEquals(0.25, inv.m11, 1e-9)
        assertEquals(0.0, inv.tx, 1e-9)
        assertFalse(inv.singular)
    }

    /** 正例：旋转加平移后，逆变换把点还原到原值。 */
    @Test
    fun inverseRoundTrip() {
        val m = Warp2.compose(Warp2.translate(1.0, 2.0), Warp2.rotate(90.0))
        val p = Pt2(3.0, 4.0)
        val forward = Warp2.apply(m, p)
        val back = Warp2.apply(Warp2.inverse(m), forward)
        assertEquals(p.x, back.x, 1e-9)
        assertEquals(p.y, back.y, 1e-9)
    }

    /** 正例：回绕策略下 (12, −1) 折回 (2, 9)。 */
    @Test
    fun wrapAround() {
        val r = Warp2.applyBoundary(Warp2.identity(), Pt2(12.0, -1.0), bounds, Boundary2.WRAP)
        assertEquals(2.0, r.point.x, 1e-9)
        assertEquals(9.0, r.point.y, 1e-9)
        assertTrue(r.inBounds)
        assertEquals(Mark2.PLAIN, r.mark)
    }

    /** 正例：边界内的点钳制策略下保持原值，标 PLAIN。 */
    @Test
    fun clampInsideUnchanged() {
        val r = Warp2.applyBoundary(Warp2.identity(), Pt2(3.0, 4.0), bounds, Boundary2.CLAMP)
        assertEquals(3.0, r.point.x, 1e-9)
        assertEquals(4.0, r.point.y, 1e-9)
        assertTrue(r.inBounds)
        assertEquals(Mark2.PLAIN, r.mark)
    }

    /** 边界：钳制策略下越界点夹回 (10, 0)，标 CLAMPED。 */
    @Test
    fun clampOutOfRange() {
        val r = Warp2.applyBoundary(Warp2.identity(), Pt2(12.0, -3.0), bounds, Boundary2.CLAMP)
        assertEquals(10.0, r.point.x, 1e-9)
        assertEquals(0.0, r.point.y, 1e-9)
        assertTrue(r.inBounds)
        assertEquals(Mark2.CLAMPED, r.mark)
    }

    /** 边界：裁剪策略下越界点 inBounds=false，标 INVALID 交上层丢弃。 */
    @Test
    fun cropRejectsOutside() {
        val r = Warp2.applyBoundary(Warp2.identity(), Pt2(20.0, 2.0), bounds, Boundary2.CROP)
        assertFalse(r.inBounds)
        assertEquals(Mark2.INVALID, r.mark)
    }

    /** 边界：裁剪策略下边界内点保留落点，标 PLAIN。 */
    @Test
    fun cropKeepsInside() {
        val r = Warp2.applyBoundary(Warp2.identity(), Pt2(3.0, 4.0), bounds, Boundary2.CROP)
        assertTrue(r.inBounds)
        assertEquals(Mark2.PLAIN, r.mark)
    }

    /** 正常：画像累加器对账轮次 / 点数 / 三态分桶；Empty 基线等值。 */
    @Test
    fun recorderSnapshotCounters() {
        val recorder = Warp2Stats2Recorder()
        recorder.recordPoint(Warp2.applyBoundary(Warp2.identity(), Pt2(3.0, 4.0), bounds, Boundary2.WRAP))
        val field = Warp2.warpField(
            Warp2.identity(),
            listOf(Pt2(1.0, 1.0), Pt2(12.0, -3.0)),
            bounds,
            Boundary2.CLAMP,
        )
        recorder.recordField(field)
        val s = recorder.snapshot()
        assertEquals(2L, s.rounds)
        assertEquals(2L, s.pointCount)
        assertEquals(1L, s.plainCount)
        assertEquals(1L, s.clampedCount)
        assertEquals(0L, s.invalidCount)
        assertEquals(Warp2Stats2.Empty, Warp2Stats2Recorder().snapshot())
    }

    /** 非法：零轴向缩放为奇异阵，求逆回单位阵并标 singular。 */
    @Test
    fun singularScaleZeroInverseFallback() {
        val inv = Warp2.inverse(Warp2.scale(0.0, 1.0))
        assertTrue(inv.singular)
        assertEquals(1.0, inv.m00, 1e-9)
        assertEquals(1.0, inv.m11, 1e-9)
    }

    /** 非法：空点列批量变换返空列表，标 INVALID。 */
    @Test
    fun emptyFieldInvalid() {
        val f = Warp2.warpField(Warp2.identity(), emptyList(), bounds, Boundary2.WRAP)
        assertTrue(f.points.isEmpty())
        assertEquals(Mark2.INVALID, f.mark)
    }

    /** 非法：边界框 min>max，单点与点列均判 INVALID，inBounds=false。 */
    @Test
    fun invalidBoundsRejected() {
        val bad = Rect2(10.0, 0.0, 0.0, 10.0)
        val r = Warp2.applyBoundary(Warp2.identity(), Pt2(3.0, 4.0), bad, Boundary2.CLAMP)
        assertFalse(r.inBounds)
        assertEquals(Mark2.INVALID, r.mark)
        val f = Warp2.warpField(Warp2.identity(), listOf(Pt2(1.0, 1.0)), bad, Boundary2.CROP)
        assertTrue(f.points.isEmpty())
        assertEquals(Mark2.INVALID, f.mark)
    }
}
