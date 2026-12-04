package io.legado.app.core.compute.mat2

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * mat2 三件（Dot / Tril / MatStats）纯 JVM 单测。
 *
 * 每条用例标注「正常 / 边界 / 非法」：正常走主路径，边界兜退化输入，
 * 非法校验长度不齐、奇异矩阵等脏输入不抛异常。
 */
class Mat2Test {

    /** 正常：两向量点积逐位相乘求和。 */
    @Test
    fun dotComputesProductSum() {
        assertEquals(32.0, Dot.dot(doubleArrayOf(1.0, 2.0, 3.0), doubleArrayOf(4.0, 5.0, 6.0)), 1.0e-12)
    }

    /** 边界：长度为 0 的向量点积返 0，不抛异常。 */
    @Test
    fun dotEmptyVectorsReturnZero() {
        assertEquals(0.0, Dot.dot(doubleArrayOf(), doubleArrayOf()), 1.0e-12)
    }

    /** 非法：长度不齐按较短者截断对齐，不抛异常。 */
    @Test
    fun dotMismatchedLengthsTruncateToShort() {
        assertEquals(14.0, Dot.dot(doubleArrayOf(1.0, 2.0, 3.0), doubleArrayOf(4.0, 5.0)), 1.0e-12)
    }

    /** 正常：欧氏范数，[3,4] 范数为 5。 */
    @Test
    fun normComputesEuclideanLength() {
        assertEquals(5.0, Dot.norm(doubleArrayOf(3.0, 4.0)), 1.0e-12)
    }

    /** 正常：归一化后方向不变、范数为 1。 */
    @Test
    fun normalizeProducesUnitVector() {
        val out = Dot.normalize(doubleArrayOf(3.0, 4.0))
        assertArrayEquals(doubleArrayOf(0.6, 0.8), out, 1.0e-12)
        assertEquals(1.0, Dot.norm(out), 1.0e-12)
    }

    /** 边界：全零向量归一化返零向量副本，不做除零。 */
    @Test
    fun normalizeZeroVectorStaysZero() {
        val out = Dot.normalize(doubleArrayOf(0.0, 0.0))
        assertArrayEquals(doubleArrayOf(0.0, 0.0), out, 1.0e-12)
    }

    /** 边界：空向量归一化返空数组副本。 */
    @Test
    fun normalizeEmptyVectorStaysEmpty() {
        assertEquals(0, Dot.normalize(doubleArrayOf()).size)
    }

    /** 正常：下三角前代求解 Ly=b。 */
    @Test
    fun trilSolvesLowerTriangular() {
        val lower = arrayOf(
            doubleArrayOf(2.0, 0.0),
            doubleArrayOf(1.0, 3.0),
        )
        val r = Tril.solve(lower, doubleArrayOf(4.0, 9.0))
        assertFalse(r.singular)
        assertArrayEquals(doubleArrayOf(2.0, 7.0 / 3.0), r.solution, 1.0e-12)
    }

    /** 非法：对角元近零判奇异，该行按 0 解兜底，不抛除零。 */
    @Test
    fun trilSingularDiagonalGuarded() {
        val lower = arrayOf(
            doubleArrayOf(0.0, 0.0),
            doubleArrayOf(1.0, 2.0),
        )
        val r = Tril.solve(lower, doubleArrayOf(3.0, 5.0))
        assertTrue(r.singular)
        assertTrue(r.solution.all { it.isFinite() })
    }

    /** 边界：空矩阵返空结果，不抛异常。 */
    @Test
    fun trilEmptyMatrixReturnsEmpty() {
        val r = Tril.solve(arrayOf(), doubleArrayOf())
        assertEquals(0, r.solution.size)
        assertFalse(r.singular)
    }

    /** 非法：右端向量短于行数，缺项按 0 兜底，不抛异常。 */
    @Test
    fun trilShortRhsGuarded() {
        val lower = arrayOf(
            doubleArrayOf(2.0, 0.0),
            doubleArrayOf(1.0, 2.0),
        )
        val r = Tril.solve(lower, doubleArrayOf(4.0))
        assertFalse(r.singular)
        assertTrue(r.solution.all { it.isFinite() })
    }

    /** 边界：统计空基线归零；两次求解后计数与条件数均值可对账。 */
    @Test
    fun recorderSnapshotAndEmptyBaseline() {
        assertEquals(0L, MatStats.Empty.decompositionCount)
        assertEquals(0.0, MatStats.Empty.condEstimate, 1.0e-12)
        val recorder = MatStatsRecorder()
        recorder.record(singular = false, cond = 2.0)
        recorder.record(singular = true, cond = 4.0)
        val s = recorder.snapshot()
        assertEquals(2L, s.decompositionCount)
        assertEquals(1L, s.singularCount)
        assertEquals(3.0, s.condEstimate, 1.0e-12)
    }

    /** 正常：归一化向量再求范数与单位口径一致。 */
    @Test
    fun normalizedVectorUnitNorm() {
        val v = Dot.normalize(doubleArrayOf(6.0, 8.0))
        assertEquals(1.0, Dot.norm(v), 1.0e-12)
    }
}
