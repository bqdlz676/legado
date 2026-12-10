package io.legado.app.core.a2.rot2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * rot2 三件（Transpose2 列转置 / RowRotate2 行轮转 + Rot2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：3 列网格行写列读固定回文；非整除长度同形还原；
 * 行轮转左右移与多行逐行口径固定；空输入 ASSUMED；列数过大 / 位移未取模标 CLAMPED；
 * 列数非正标 INVALID。固定期望值由手工网格回算。
 */
class Rot2Test {

    // —— 正例：列转置 ——

    /** 正例："abcdef" 3 列，行写列读得 "adbecf"，PLAIN。 */
    @Test
    fun transposeForwardThreeCols() {
        val recorder = Rot2Stats2Recorder()
        val r = Transpose2.forward("abcdef", 3)
        recorder.recordTranspose(r.mark)
        assertEquals(RotMark2.PLAIN, r.mark)
        assertEquals("adbecf", r.text)
        assertEquals(1, recorder.snapshot().transposeOps)
    }

    /** 正例："adbecf" 逆向 3 列还原 "abcdef"，PLAIN。 */
    @Test
    fun transposeInverseRestores() {
        val r = Transpose2.inverse("adbecf", 3)
        assertEquals(RotMark2.PLAIN, r.mark)
        assertEquals("abcdef", r.text)
    }

    /** 正例："abcdef" 正逆回环还原原文，ok=true。 */
    @Test
    fun roundtripRestores() {
        val report = Transpose2.roundtrip("abcdef", 3)
        assertEquals(RotMark2.PLAIN, report.mark)
        assertTrue(report.ok)
    }

    /** 正例：非整除 "abcde" 3 列，列读得 "adbec"。 */
    @Test
    fun transposeForwardNonDivisible() {
        val r = Transpose2.forward("abcde", 3)
        assertEquals(RotMark2.PLAIN, r.mark)
        assertEquals("adbec", r.text)
    }

    /** 正例：非整除 "abcde" 回环还原原文，ok=true。 */
    @Test
    fun roundtripNonDivisibleRestores() {
        val report = Transpose2.roundtrip("abcde", 3)
        assertEquals(RotMark2.PLAIN, report.mark)
        assertTrue(report.ok)
    }

    // —— 正例：行轮转 ——

    /** 正例："abc" 右移 1 位得 "cab"，PLAIN。 */
    @Test
    fun rowRotateRightOne() {
        val recorder = Rot2Stats2Recorder()
        val r = RowRotate2.rotate("abc", 1, RotDir2.RIGHT)
        recorder.recordRotate(r.mark)
        assertEquals(RotMark2.PLAIN, r.mark)
        assertEquals("cab", r.text)
        assertEquals(1, recorder.snapshot().rotateOps)
    }

    /** 正例："abc" 左移 1 位得 "bca"，PLAIN。 */
    @Test
    fun rowRotateLeftOne() {
        val r = RowRotate2.rotate("abc", 1, RotDir2.LEFT)
        assertEquals(RotMark2.PLAIN, r.mark)
        assertEquals("bca", r.text)
    }

    /** 正例：多行逐行右移 1 位，"ab\\ncd" 得 "ba\\ndc"。 */
    @Test
    fun rowRotateMultiLine() {
        val r = RowRotate2.rotate("ab\ncd", 1, RotDir2.RIGHT)
        assertEquals(RotMark2.PLAIN, r.mark)
        assertEquals("ba\ndc", r.text)
    }

    // —— 边界 ——

    /** 边界：列数等于文本长度，单行网格列读仍为原文 "abcd"。 */
    @Test
    fun transposeColsEqualsLength() {
        val r = Transpose2.forward("abcd", 4)
        assertEquals(RotMark2.PLAIN, r.mark)
        assertEquals("abcd", r.text)
    }

    /** 边界：单字符 1 列，转置仍为 "x"。 */
    @Test
    fun transposeSingleChar() {
        val r = Transpose2.forward("x", 1)
        assertEquals(RotMark2.PLAIN, r.mark)
        assertEquals("x", r.text)
    }

    /** 边界：列数 5 大于文本长度 2，钳制为 2 列，结果 "ab" 且标 CLAMPED。 */
    @Test
    fun transposeClampedColsTooLarge() {
        val recorder = Rot2Stats2Recorder()
        val r = Transpose2.forward("ab", 5)
        recorder.recordTranspose(r.mark)
        assertEquals(RotMark2.CLAMPED, r.mark)
        assertEquals("ab", r.text)
        assertEquals(1, recorder.snapshot().clampedCount)
    }

    /** 边界：位移 4 在长度 3 的行上取模为 1，右移得 "cab" 且标 CLAMPED。 */
    @Test
    fun rowRotateShiftClampedModulo() {
        val r = RowRotate2.rotate("abc", 4, RotDir2.RIGHT)
        assertEquals(RotMark2.CLAMPED, r.mark)
        assertEquals("cab", r.text)
    }

    // —— 非法 / 推定 ——

    /** 推定：空串正向转置回执 ""，标 ASSUMED。 */
    @Test
    fun transposeEmptyAssumed() {
        val recorder = Rot2Stats2Recorder()
        val r = Transpose2.forward("", 3)
        recorder.recordTranspose(r.mark)
        assertEquals(RotMark2.ASSUMED, r.mark)
        assertEquals("", r.text)
        assertEquals(1, recorder.snapshot().assumedCount)
    }

    /** 推定：空串回环回执 ok=false，标 ASSUMED；空记录器快照即 Empty 基线。 */
    @Test
    fun roundtripEmptyAssumed() {
        val report = Transpose2.roundtrip("", 3)
        assertEquals(RotMark2.ASSUMED, report.mark)
        assertFalse(report.ok)
        assertEquals(Rot2Stats2.Empty, Rot2Stats2Recorder().snapshot())
    }

    /** 非法：列数 0 回执 ""，标 INVALID，不参与回环。 */
    @Test
    fun transposeInvalidZeroCols() {
        val recorder = Rot2Stats2Recorder()
        val r = Transpose2.forward("abc", 0)
        recorder.recordTranspose(r.mark)
        assertEquals(RotMark2.INVALID, r.mark)
        assertEquals("", r.text)
        assertEquals(1, recorder.snapshot().invalidCount)
    }
}
