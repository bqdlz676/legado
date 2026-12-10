package io.legado.app.core.a2.bloom2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * bloom2 三件（BloomConfig2 / BloomFilter2 / BloomStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：m = ceil(-n·ln p / (ln2)²)，k = ceil(m/n·ln2) 且 ≥1；
 * 入账词必 PROBABLE，未入账词在低负载下 ABSENT；重复添加幂等置位、调用次数照计；
 * 空布隆估算误判率记 0；参数越界钳制标 CLAMPED；空白条目 INVALID 不入位图；快照三态分桶对账。
 */
class Bloom2Test {

    private fun filter(n: Int, p: Double): BloomFilter2 =
        BloomFilter2(BloomConfig2.design(n, p).spec)

    // —— 正例：参数推导固定值 ——

    /** 正例：n=100, p=0.01 → 位宽 959，哈希路数 7。 */
    @Test
    fun designBitsAndHashCount100_01() {
        val designed = BloomConfig2.design(100, 0.01)
        assertEquals(959, designed.spec.bits)
        assertEquals(7, designed.spec.hashCount)
        assertEquals(Mark2.PLAIN, designed.mark)
    }

    /** 正例：n=1000, p=0.05 → 位宽 6236，哈希路数 5。 */
    @Test
    fun designBitsAndHashCount1000_05() {
        val designed = BloomConfig2.design(1000, 0.05)
        assertEquals(6236, designed.spec.bits)
        assertEquals(5, designed.spec.hashCount)
    }

    /** 正例：n=10, p=0.02 → 位宽 82，哈希路数 6。 */
    @Test
    fun designBitsAndHashCount10_02() {
        val designed = BloomConfig2.design(10, 0.02)
        assertEquals(82, designed.spec.bits)
        assertEquals(6, designed.spec.hashCount)
    }

    // —— 正例：添加 / 查询 / 估算 ——

    /** 正例：入账「桃花」后再查，PROBABLE。 */
    @Test
    fun addThenProbePresent() {
        val bf = filter(100, 0.01)
        assertEquals(Mark2.PLAIN, bf.add("桃花"))
        assertTrue(bf.mightContain("桃花"))
        assertEquals(Probe2.PROBABLE, bf.probe("桃花"))
    }

    /** 正例：低负载下未入账词查为 ABSENT（无假阴性）。 */
    @Test
    fun probeAbsentForUnknown() {
        val bf = filter(100, 0.01)
        bf.add("桃花")
        assertEquals(Probe2.ABSENT, bf.probe("边塞"))
        assertTrue(!bf.mightContain("边塞"))
    }

    /** 正例：重复添加同词幂等置位；入账调用次数照计，置位数不重复增。 */
    @Test
    fun duplicateAddKeepsAddedCount() {
        val bf = filter(100, 0.01)
        bf.add("桃花")
        bf.add("桃花")
        val snap = bf.snapshot()
        assertEquals(2, snap.addedCount)
        assertTrue(snap.setBits in 1..7)
    }

    /** 正例：估算误判率落在 [0,1] 闭区间。 */
    @Test
    fun estimateFppInRange() {
        val bf = filter(100, 0.01)
        listOf("桃花", "流水", "空山", "新雨").forEach { bf.add(it) }
        val fpp = bf.estimateFpp()
        assertTrue(fpp in 0.0..1.0)
    }

    /** 正例：快照冻结当前入账次数与置位数，与内部计数一致。 */
    @Test
    fun snapshotFreezesCounts() {
        val bf = filter(100, 0.01)
        bf.add("桃花")
        bf.add("流水")
        val snap = bf.snapshot()
        assertEquals(2, snap.addedCount)
        assertTrue(snap.setBits >= 1)
        assertEquals(959, snap.bits)
        assertEquals(7, snap.hashCount)
    }

    /** 正例：快照位宽 / 路数与设计规格一致。 */
    @Test
    fun snapshotFieldsMatchSpec() {
        val designed = BloomConfig2.design(10, 0.02)
        val bf = BloomFilter2(designed.spec)
        val snap = bf.snapshot()
        assertEquals(designed.spec.bits, snap.bits)
        assertEquals(designed.spec.hashCount, snap.hashCount)
    }

    /** 正例：哈希路数恒 ≥1。 */
    @Test
    fun hashCountAtLeastOne() {
        val designed = BloomConfig2.design(1, 0.5)
        assertTrue(designed.spec.hashCount >= 1)
    }

    // —— 边界：参数钳制与空布隆 ——

    /** 边界：预期条数 ≤0 钳为 1，标 CLAMPED。 */
    @Test
    fun expectedZeroClamped() {
        val designed = BloomConfig2.design(0, 0.05)
        assertEquals(1, designed.spec.expected)
        assertEquals(Mark2.CLAMPED, designed.mark)
    }

    /** 边界：误判率 ≤0 钳 0.01，≥1 钳 0.99，标 CLAMPED。 */
    @Test
    fun fppOutOfRangeClamped() {
        val low = BloomConfig2.design(100, 0.0)
        assertEquals(0.01, low.spec.targetFpp, 0.0)
        assertEquals(Mark2.CLAMPED, low.mark)

        val high = BloomConfig2.design(100, 1.5)
        assertEquals(0.99, high.spec.targetFpp, 0.0)
        assertEquals(Mark2.CLAMPED, high.mark)
    }

    /** 边界：空布隆估算误判率记 0，快照置位数为 0。 */
    @Test
    fun emptyBloomEstimateZero() {
        val bf = filter(100, 0.01)
        assertEquals(0.0, bf.estimateFpp(), 0.0)
        val snap = bf.snapshot()
        assertEquals(0, snap.addedCount)
        assertEquals(0, snap.setBits)
    }

    /** 边界：极小位宽（8 位、2 路）下添加 / 查询不崩，入账词仍 PROBABLE。 */
    @Test
    fun tinyBitsStillProbes() {
        val spec = BloomSpec2(bits = 8, hashCount = 2, expected = 4, targetFpp = 0.2)
        val bf = BloomFilter2(spec)
        bf.add("甲")
        assertEquals(Probe2.PROBABLE, bf.probe("甲"))
        assertTrue(bf.snapshot().setBits >= 1)
    }

    // —— 非法收口 + 快照对账 ——

    /** 非法收口：空 / 纯空白条目返 INVALID 不入位图；快照 invalid 分桶对账。 */
    @Test
    fun blankItemInvalidAndSnapshot() {
        val bf = filter(100, 0.01)
        assertEquals(Mark2.INVALID, bf.add(""))
        assertEquals(Mark2.INVALID, bf.add("  "))
        assertEquals(Probe2.ABSENT, bf.probe(""))

        val recorder = BloomStats2Recorder()
        recorder.recordDesign(BloomConfig2.design(100, 0.01).mark)
        recorder.recordAdd(Mark2.INVALID)
        recorder.recordAdd(Mark2.INVALID)
        recorder.recordProbe(bf.probe("桃花"))

        val snap = recorder.snapshot()
        assertEquals(2, snap.invalidCount)
        assertEquals(2, snap.addCount)
        assertEquals(1, snap.probeCount)
        assertEquals(0, snap.clampedCount)
        assertEquals(0, snap.assumedCount)
        assertEquals(BloomStats2.Empty.probableProbes, 0)
    }
}
