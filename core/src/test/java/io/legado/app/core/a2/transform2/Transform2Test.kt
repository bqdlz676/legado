package io.legado.app.core.a2.transform2

import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * transform2 三件（Affine / Polar / TransformStats）纯 JVM 单测。
 *
 * 口径回源生产件 KDoc：x' = a·x + b·y + e；角度归一 [0,360)；行列式为 0 标 singular
 * 不求逆返单位阵；负极径标 invalid/flipped 取绝对值转 180°；原点标 origin 角度记 0。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Transform2Test {

    /** 正常：单位阵映射点位置不变。 */
    @Test
    fun identityMapsPointUnchanged() {
        val p = AffineTransform.Identity.map(3.0, -2.0)
        assertEquals(3.0, p.first, 1e-9)
        assertEquals(-2.0, p.second, 1e-9)
    }

    /** 正常：纯平移给点坐标加上偏移量。 */
    @Test
    fun translationOffsetsPoint() {
        val t = AffineTransform.translation(4.0, -5.0)
        val p = t.map(1.0, 1.0)
        assertEquals(5.0, p.first, 1e-9)
        assertEquals(-4.0, p.second, 1e-9)
    }

    /** 正常：旋转 90° 把 x 轴单位向量转到 y 轴正方向。 */
    @Test
    fun rotationNinetyMapsUnitAxis() {
        val r = AffineTransform.rotation(90.0)
        assertFalse(r.wrapped)
        val p = r.map(1.0, 0.0)
        assertEquals(0.0, p.first, 1e-9)
        assertEquals(1.0, p.second, 1e-9)
    }

    /** 边界：负角与 ≥360° 的角归一后标 wrapped，矩阵等价于归一后的角。 */
    @Test
    fun rotationOutOfRangeMarksWrapped() {
        val neg = AffineTransform.rotation(-90.0)
        val over = AffineTransform.rotation(450.0)
        assertTrue(neg.wrapped)
        assertTrue(over.wrapped)
        // -90° ≡ 270°，450° ≡ 90°
        assertEquals(-1.0, AffineTransform.rotation(270.0).map(1.0, 0.0).second, 1e-9)
        assertEquals(0.0, over.map(1.0, 0.0).first, 1e-9)
    }

    /** 正常：非均匀缩放分别压两个轴向。 */
    @Test
    fun scaleUniformScalesCoordinates() {
        val s = AffineTransform.scale(2.0, 3.0)
        val p = s.map(1.0, 1.0)
        assertEquals(2.0, p.first, 1e-9)
        assertEquals(3.0, p.second, 1e-9)
        assertFalse(s.singular)
    }

    /** 正常：x 方向错切让点随 y 值横向斜移。 */
    @Test
    fun shearSkewsAlongAxis() {
        val sh = AffineTransform.shear(2.0, 0.0)
        val p = sh.map(1.0, 1.0)
        assertEquals(3.0, p.first, 1e-9)
        assertEquals(1.0, p.second, 1e-9)
    }

    /** 正常：合成先平移后旋转，点 (1,0) 先到 (6,0) 再被转到 (0,6)。 */
    @Test
    fun composeChainsLeftAfterRight() {
        val m = AffineTransform.compose(
            AffineTransform.rotation(90.0),
            AffineTransform.translation(5.0, 0.0),
        )
        val p = m.map(1.0, 0.0)
        assertEquals(0.0, p.first, 1e-9)
        assertEquals(6.0, p.second, 1e-9)
    }

    /** 正常：平移矩阵的逆把点拉回原位置。 */
    @Test
    fun inverseOfTranslationRecoversPoint() {
        val t = AffineTransform.translation(3.0, 4.0)
        val inv = AffineTransform.inverse(t)
        val p = inv.map(t.map(1.0, 1.0).first, t.map(1.0, 1.0).second)
        assertEquals(1.0, p.first, 1e-9)
        assertEquals(1.0, p.second, 1e-9)
    }

    /** 正常：旋转加缩放后求逆，复合映射回到原点。 */
    @Test
    fun inverseRoundTripAfterRotationScale() {
        val m = AffineTransform.compose(
            AffineTransform.rotation(30.0),
            AffineTransform.scale(2.0, 2.0),
        )
        val inv = AffineTransform.inverse(m)
        val forward = m.map(1.5, -2.0)
        val back = inv.map(forward.first, forward.second)
        assertEquals(1.5, back.first, 1e-9)
        assertEquals(-2.0, back.second, 1e-9)
    }

    /** 非法：缩放含 0 行列式退化，求逆不求逆，返单位阵并标 singular。 */
    @Test
    fun singularInverseReturnsIdentity() {
        val degenerate = AffineTransform.scale(0.0, 2.0)
        assertTrue(degenerate.singular)
        val inv = AffineTransform.inverse(degenerate)
        assertTrue(inv.singular)
        assertEquals(1.0, inv.a, 1e-9)
        assertEquals(0.0, inv.e, 1e-9)
        assertEquals(5.0, inv.map(5.0, 6.0).first, 1e-9)
    }

    /** 正常：四正位直角坐标转极坐标，极径 1、角度 0/90/180/270。 */
    @Test
    fun polarConvertsCardinalAxes() {
        assertEquals(0.0, PolarMapper.toPolar(1.0, 0.0).angleDeg, 1e-9)
        assertEquals(90.0, PolarMapper.toPolar(0.0, 1.0).angleDeg, 1e-9)
        assertEquals(180.0, PolarMapper.toPolar(-1.0, 0.0).angleDeg, 1e-9)
        assertEquals(270.0, PolarMapper.toPolar(0.0, -1.0).angleDeg, 1e-9)
    }

    /** 边界：原点转极坐标标 origin，角度记 0，不产生 NaN。 */
    @Test
    fun polarOriginMarked() {
        val p = PolarMapper.toPolar(0.0, 0.0)
        assertTrue(p.origin)
        assertFalse(p.invalid)
        assertEquals(0.0, p.radius, 1e-9)
        assertEquals(0.0, p.angleDeg, 1e-9)
    }

    /** 非法：负极径取绝对值并转 180°，标 flipped/invalid，等价正向极坐标。 */
    @Test
    fun negativeRadiusFlipsDirection() {
        val neg = PolarMapper.toCartesian(-2.0, 0.0)
        assertTrue(neg.invalid)
        assertTrue(neg.flipped)
        val pos = PolarMapper.toCartesian(2.0, 180.0)
        assertEquals(pos.x, neg.x, 1e-9)
        assertEquals(pos.y, neg.y, 1e-9)
        assertEquals(-2.0, neg.x, 1e-9)
        assertEquals(0.0, neg.y, 1e-9)
    }

    /** 正常：画像累计 singular/wrapped/flipped/origin/invalid，缩放比按仿射记录摊。 */
    @Test
    fun statsAccumulatesMarksAndRatio() {
        val recorder = TransformStatsRecorder()
        recorder.recordAffine(AffineTransform.scale(2.0, 3.0))
        recorder.recordAffine(AffineTransform.rotation(-45.0))
        recorder.recordPolar(PolarMapper.toPolar(0.0, 0.0))
        recorder.recordPolar(PolarPoint(1.0, 270.0, flipped = true, origin = false, invalid = true))
        val stats = recorder.snapshot()
        assertEquals(4, stats.transformCount)
        assertEquals(1, stats.wrappedCount)
        assertEquals(1, stats.originCount)
        assertEquals(1, stats.flippedCount)
        assertEquals(1, stats.invalidCount)
        // 缩放行列式 6 开方 ≈ 2.449，旋转行列式 1；两条仿射平均
        assertEquals((sqrt(6.0) + 1.0) / 2.0, stats.avgScaleRatio, 1e-9)
    }

    /** 边界：空基线计数归零、缩放比 0。 */
    @Test
    fun emptyBaselineIsAllZero() {
        val empty = TransformStats.Empty
        assertEquals(0L, empty.transformCount)
        assertEquals(0.0, empty.avgScaleRatio, 1e-9)
        val fresh = TransformStatsRecorder().snapshot()
        assertEquals(0L, fresh.invalidCount)
    }
}
