package io.legado.app.core.a2.entropy2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * entropy2 三件（Entropy2 / Model / Entropy2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：香农熵 -Σp log_b p；条件熵 H(Y|X)；互信息 H(X)+H(Y)-H(X,Y)；
 * KL D(P‖Q) 单位 nat；零概率按 0·log0=0 跳过；质量和不归一内部归一标 CLAMPED；负概率 INVALID。
 */
class Entropy2Test {

    /** 正例：二值均匀分布熵 1 bit。 */
    @Test
    fun uniformTwoEntropyOneBit() {
        val r = Entropy2.shannonEntropy(listOf(0.5, 0.5))
        assertEquals(1.0, r.entropy, 1e-12)
        assertEquals(2, r.massCount)
        assertEquals(0, r.zeroCount)
    }

    /** 正例：确定型分布熵 0。 */
    @Test
    fun deterministicEntropyZero() {
        val r = Entropy2.shannonEntropy(listOf(1.0))
        assertEquals(0.0, r.entropy, 1e-12)
        assertEquals(EntropyMark2.PLAIN, r.mark)
    }

    /** 正例：四值均匀分布熵 2 bit。 */
    @Test
    fun fourUniformEntropyTwoBits() {
        val r = Entropy2.shannonEntropy(listOf(0.25, 0.25, 0.25, 0.25))
        assertEquals(2.0, r.entropy, 1e-12)
    }

    /** 正例：独立联合表条件熵 = 边缘熵 1 bit。 */
    @Test
    fun conditionalIndependentEntropyOneBit() {
        val joint = listOf(listOf(0.5, 0.5), listOf(0.5, 0.5))
        val r = Entropy2.conditionalEntropy(joint)
        assertEquals(1.0, r.entropy, 1e-12)
    }

    /** 正例：一一对应联合表条件熵 0。 */
    @Test
    fun conditionalDeterministicEntropyZero() {
        val joint = listOf(listOf(0.5, 0.0), listOf(0.0, 0.5))
        val r = Entropy2.conditionalEntropy(joint)
        assertEquals(0.0, r.entropy, 1e-12)
    }

    /** 正例：独立变量互信息 0。 */
    @Test
    fun mutualInformationIndependentZero() {
        val joint = listOf(listOf(0.25, 0.25), listOf(0.25, 0.25))
        val r = Entropy2.mutualInformation(joint)
        assertEquals(0.0, r.mutualInformation, 1e-12)
        assertEquals(1.0, r.hX, 1e-12)
        assertEquals(2.0, r.hXY, 1e-12)
    }

    /** 正例：一一对应变量互信息 1 bit。 */
    @Test
    fun mutualInformationBijectionOneBit() {
        val joint = listOf(listOf(0.5, 0.0), listOf(0.0, 0.5))
        val r = Entropy2.mutualInformation(joint)
        assertEquals(1.0, r.mutualInformation, 1e-12)
        assertEquals(1.0, r.hX, 1e-12)
        assertEquals(1.0, r.hY, 1e-12)
    }

    /** 正例：同分布 KL 散度 0。 */
    @Test
    fun klIdenticalZero() {
        val r = Entropy2.klDivergence(listOf(0.5, 0.5), listOf(0.5, 0.5))
        assertEquals(0.0, r.divergence, 1e-12)
        assertEquals(EntropyMark2.PLAIN, r.mark)
    }

    /** 正例：D(P‖Q)=0.5·ln(4/3) nat。 */
    @Test
    fun klAsymmetricValue() {
        val r = Entropy2.klDivergence(listOf(0.5, 0.5), listOf(0.75, 0.25))
        assertEquals(0.5 * Math.log(4.0 / 3.0), r.divergence, 1e-12)
        assertEquals(2, r.alignCount)
    }

    /** 边界：Q 零概率而 P 正质量，散度 +Inf，标 CLAMPED。 */
    @Test
    fun klZeroInQInfinite() {
        val r = Entropy2.klDivergence(listOf(0.5, 0.5), listOf(1.0, 0.0))
        assertTrue(r.divergence.isInfinite())
        assertEquals(EntropyMark2.CLAMPED, r.mark)
        assertEquals(1, r.zeroInQ)
        assertEquals(0, r.zeroInP)
    }

    /** 边界：空质量表推定熵 0，标 ASSUMED。 */
    @Test
    fun emptyMassAssumed() {
        val r = Entropy2.shannonEntropy(emptyList())
        assertEquals(0.0, r.entropy, 1e-12)
        assertEquals(EntropyMark2.ASSUMED, r.mark)
    }

    /** 边界：零概率项按 0·log0=0 跳过，零计数 1。 */
    @Test
    fun zeroProbabilitySkipped() {
        val r = Entropy2.shannonEntropy(listOf(0.0, 1.0))
        assertEquals(0.0, r.entropy, 1e-12)
        assertEquals(1, r.zeroCount)
    }

    /** 边界：质量和不归一，内部归一后熵 1 bit，标 CLAMPED。 */
    @Test
    fun massRenormalizedClamped() {
        val r = Entropy2.shannonEntropy(listOf(1.0, 1.0))
        assertEquals(1.0, r.entropy, 1e-12)
        assertEquals(EntropyMark2.CLAMPED, r.mark)
    }

    /** 边界：非法对数底夹回 2.0，熵仍按 bit 口径。 */
    @Test
    fun invalidBaseClampedToTwo() {
        val r = Entropy2.shannonEntropy(listOf(0.5, 0.5), base = -3.0)
        assertEquals(2.0, r.base, 1e-12)
        assertEquals(1.0, r.entropy, 1e-12)
        assertEquals(EntropyMark2.CLAMPED, r.mark)
    }

    /** 非法：负概率标 INVALID；统计快照三态分桶对账，Empty 基线全零。 */
    @Test
    fun negativeMassInvalidAndStats() {
        val bad = Entropy2.shannonEntropy(listOf(-0.5, 0.5))
        assertEquals(EntropyMark2.INVALID, bad.mark)
        assertEquals(0.0, bad.entropy, 1e-12)

        val recorder = Entropy2Stats2Recorder()
        recorder.recordEntropy(EntropyMark2.INVALID)
        recorder.recordConditional(EntropyMark2.PLAIN)
        recorder.recordMi(EntropyMark2.PLAIN)
        recorder.recordKl(EntropyMark2.CLAMPED)
        val snap = recorder.snapshot()
        assertEquals(4, snap.rounds)
        assertEquals(1, snap.entropyCount)
        assertEquals(1, snap.conditionalCount)
        assertEquals(1, snap.miCount)
        assertEquals(1, snap.klCount)
        assertEquals(1, snap.invalidCount)
        assertEquals(1, snap.clampedCount)
        assertEquals(0, snap.assumedCount)
        assertEquals(0, Entropy2Stats2.Empty.rounds)
        assertEquals(0, Entropy2Stats2.Empty.clampedCount)
    }
}
