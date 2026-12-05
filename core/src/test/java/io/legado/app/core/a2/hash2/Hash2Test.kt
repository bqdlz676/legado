package io.legado.app.core.a2.hash2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * hash2 三件（Fnv1a2 / Murmur2 / Fingerprint2 + HashStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：FNV-1a 32 位返回无符号值、空串返基线；64 位返有符号位模式；
 * MurmurHash3 x86_32 种子可换；分段字数越界钳制标 CLAMPED；空 / 纯空白标 ASSUMED；
 * 碰撞分组只收 size>=2 同指纹组；统计快照三态分桶对账。固定期望值由独立 Python 实现回算。
 */
class Hash2Test {

    // —— 正例：FNV 固定期望值 ——

    /** 正例：空串 FNV-1a 32 位返回偏移基线 2166136261。 */
    @Test
    fun fnv32EmptyReturnsBasis() {
        assertEquals(2166136261L, Fnv1a2.hash32(""))
    }

    /** 正例："abc" 的 FNV-1a 32 位固定值 440920331。 */
    @Test
    fun fnv32FixedValueAbc() {
        assertEquals(440920331L, Fnv1a2.hash32("abc"))
    }

    /** 正例："hello" 的 FNV-1a 64 位固定有符号值 -6615550055289275125。 */
    @Test
    fun fnv64FixedValueHello() {
        assertEquals(-6615550055289275125L, Fnv1a2.hash64("hello"))
    }

    /** 正例：同串重复散列结果一致（确定性，可复现）。 */
    @Test
    fun fnvDeterministicRepeat() {
        assertEquals(Fnv1a2.hash64("legado"), Fnv1a2.hash64("legado"))
        assertEquals(-2390049602909368665L, Fnv1a2.hash64("legado"))
    }

    // —— 正例：Murmur 固定期望值 ——

    /** 正例："abc" seed=0 的 Murmur32 有符号固定值 -1277324294。 */
    @Test
    fun murmur32FixedValueSeed0() {
        assertEquals(-1277324294, Murmur2.hash32("abc", 0))
        assertEquals(0, Murmur2.hash32("", 0))
    }

    /** 正例：换种子散列结果改变；"hello" seed=7 固定值 -702530709。 */
    @Test
    fun murmurSeedChangesResult() {
        assertTrue(Murmur2.hash32("hello", 0) != Murmur2.hash32("hello", 7))
        assertEquals(-702530709, Murmur2.hash32("hello", 7))
        assertEquals(415870660, Murmur2.hash32("", 7))
    }

    // —— 正例：分段指纹与分组 ——

    /** 正例：5 字文本按 3 字切段，得「红楼梦」「开篇」两段，全 PLAIN。 */
    @Test
    fun segmentPlainSplit() {
        val bag = Fingerprint2.segment("红楼梦开篇", 3)
        assertTrue(!bag.emptyInput)
        assertEquals(2, bag.segments.size)
        assertEquals("红楼梦", "红楼梦开篇".substring(0, 3))
        assertEquals(Fnv1a2.hash64("红楼梦"), bag.segments[0].hash)
        assertEquals(Fnv1a2.hash64("开篇"), bag.segments[1].hash)
        assertTrue(bag.segments.all { it.mark == Mark2.PLAIN })
    }

    /** 正例：两条相同「桃花」与一条「流水」，归出 1 个 size=2 碰撞组。 */
    @Test
    fun collisionGroupsPairs() {
        val groups = Fingerprint2.collisionGroups(listOf("桃花", "桃花", "流水"))
        assertEquals(1, groups.size)
        assertEquals(2, groups[0].members.size)
        assertEquals(Fnv1a2.hash64("桃花"), groups[0].fingerprint)
        assertEquals(listOf("桃花", "桃花"), groups[0].members)
    }

    /** 正例：同一指纹汉明距离为 0。 */
    @Test
    fun hammingDistanceIdenticalZero() {
        val fp = Fnv1a2.hash64("book")
        assertEquals(0, Fingerprint2.hammingDistance(fp, fp))
    }

    /** 正例：两个不同指纹汉明距离落在 1..63 之间。 */
    @Test
    fun hammingDistanceDifferent() {
        val d = Fingerprint2.hammingDistance(Fnv1a2.hash64("hello"), Fnv1a2.hash64("book"))
        assertTrue(d in 1..63)
    }

    // —— 边界：钳制与空输入 ——

    /** 边界：段长 ≤0 钳为 1 字一段，5 字文本得 5 段，全 CLAMPED。 */
    @Test
    fun segmentClampedWhenCharsZero() {
        val bag = Fingerprint2.segment("红楼梦开篇", 0)
        assertEquals(5, bag.segments.size)
        assertTrue(bag.segments.all { it.mark == Mark2.CLAMPED })
    }

    /** 边界：段长大于文本长度钳为文本长度，整文一段，CLAMPED。 */
    @Test
    fun segmentClampedWhenCharsTooLarge() {
        val bag = Fingerprint2.segment("红楼梦开篇", 99)
        assertEquals(1, bag.segments.size)
        assertEquals(Fnv1a2.hash64("红楼梦开篇"), bag.segments[0].hash)
        assertEquals(Mark2.CLAMPED, bag.segments[0].mark)
    }

    /** 边界：空串返空袋，emptyInput=true，分段列表为空，标 ASSUMED 口径。 */
    @Test
    fun emptyBagAssumed() {
        val bag = Fingerprint2.segment("", 3)
        assertTrue(bag.emptyInput)
        assertEquals(emptyList<SegmentFp2>(), bag.segments)
        assertEquals(Fnv1a2.hash64(""), bag.whole)
    }

    /** 边界：纯空白文本同样返空袋，标 ASSUMED 口径。 */
    @Test
    fun blankBagAssumed() {
        val bag = Fingerprint2.segment("   ", 2)
        assertTrue(bag.emptyInput)
        assertEquals(0, bag.segments.size)
    }

    // —— 非法收口 + 快照对账 ——

    /** 非法收口：空白条目不入组；快照三态分桶对账，空袋计 ASSUMED。 */
    @Test
    fun blankExcludedFromGroupAndSnapshot() {
        val groups = Fingerprint2.collisionGroups(listOf("桃花", "  ", "桃花", ""))
        assertEquals(1, groups.size)
        assertEquals(2, groups[0].members.size)

        val recorder = HashStats2Recorder()
        recorder.recordBag(Fingerprint2.segment("", 3))
        recorder.recordBag(Fingerprint2.segment("红楼梦开篇", 3))
        recorder.recordGroups(groups)
        recorder.recordFnv()
        recorder.recordMurmur()

        val snap = recorder.snapshot()
        assertEquals(1, snap.assumedCount)
        assertEquals(2, snap.segmentCount)
        assertEquals(1, snap.groupCount)
        assertEquals(0, snap.clampedCount)
        assertEquals(0, snap.invalidCount)
        assertEquals(1, snap.fnvCount)
        assertEquals(1, snap.murmurCount)
        assertEquals(HashStats2.Empty.groupCount, 0)
    }
}
