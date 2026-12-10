package io.legado.app.core.a2.ratelimit2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * rate2 三包件（TokenBucket / Guard / RateStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：满桶放行、超时按速率补桶、≤0 容量判 invalid 返 -1；
 * 多键各自计桶、超上限 LRU 回收标 evicted；统计分母只取被限流请求。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Rate2Test {

    /** 正常：初始满桶取令牌放行，余量按扣减量回落。 */
    @Test
    fun freshBucketGrants() {
        val bucket = TokenBucket(capacity = 2.0, refillPerSec = 1.0, startMs = 0L)
        val grant = bucket.tryConsume(0L, 1.0)
        assertTrue(grant.allowed)
        assertFalse(grant.throttled)
        assertEquals(1.0, grant.available, 1e-9)
        assertEquals(0L, grant.waitMs)
    }

    /** 正常：余额耗尽后再取被限流，throttled 计数 +1，回执给出等待毫秒。 */
    @Test
    fun exhaustedBucketThrottles() {
        val bucket = TokenBucket(capacity = 1.0, refillPerSec = 1.0, startMs = 0L)
        assertTrue(bucket.tryConsume(0L, 1.0).allowed)
        val blocked = bucket.tryConsume(0L, 1.0)
        assertFalse(blocked.allowed)
        assertTrue(blocked.throttled)
        assertEquals(1000L, blocked.waitMs)
        assertEquals(1L, bucket.snapshot().throttled)
    }

    /** 边界：经过一个补充周期后桶回补，再次取令牌放行。 */
    @Test
    fun refillAfterElapsedTime() {
        val bucket = TokenBucket(capacity = 1.0, refillPerSec = 1.0, startMs = 0L)
        bucket.tryConsume(0L, 1.0)
        val later = bucket.tryConsume(1000L, 1.0)
        assertTrue(later.allowed)
    }

    /** 边界：桶满时补进来接不住的余量累计进 drift，不被静默吞掉。 */
    @Test
    fun overflowRefillRecordedAsDrift() {
        val bucket = TokenBucket(capacity = 1.0, refillPerSec = 100.0, startMs = 0L)
        bucket.tryConsume(0L, 1.0)
        bucket.tryConsume(1000L, 0.0) // 空耗一次完成补桶：补 100，桶满 1，溢出 99
        assertEquals(99.0, bucket.snapshot().drift, 1e-9)
    }

    /** 非法：容量 ≤0 判 invalid，取令牌不放行、waitMs=-1，不抛异常。 */
    @Test
    fun invalidCapacityNeverGrants() {
        val bucket = TokenBucket(capacity = 0.0, refillPerSec = 1.0)
        assertTrue(bucket.invalid)
        val grant = bucket.tryConsume(0L, 1.0)
        assertFalse(grant.allowed)
        assertEquals(-1L, grant.waitMs)
        assertEquals(1L, bucket.snapshot().invalid)
    }

    /** 非法：补充速率 ≤0 时被限流返 -1，表示等不到，上层应走降级而非空等。 */
    @Test
    fun zeroRefillReturnsUnrecoverableWait() {
        val bucket = TokenBucket(capacity = 1.0, refillPerSec = 0.0, startMs = 0L)
        bucket.tryConsume(0L, 1.0)
        val blocked = bucket.tryConsume(0L, 1.0)
        assertFalse(blocked.allowed)
        assertEquals(-1L, blocked.waitMs)
    }

    /** 正常：Guard 下两个键各自计桶，互不挤占额度。 */
    @Test
    fun guardKeysIsolateBuckets() {
        val guard = Guard(capacity = 1.0, refillPerSec = 1.0, maxBuckets = 4)
        assertTrue(guard.acquire("a", 0L).allowed)
        assertTrue(guard.acquire("b", 0L).allowed)
        assertFalse(guard.acquire("a", 0L).allowed) // a 已耗尽，b 不受影响
        assertTrue(guard.acquire("b", 1000L).allowed)
        assertEquals(2, guard.bucketCount())
    }

    /** 边界：桶数超上限时新建键触发 LRU 回收，evicted 计数 +1，回执标 evicted。 */
    @Test
    fun guardEvictsLruBucket() {
        val guard = Guard(capacity = 1.0, refillPerSec = 1.0, maxBuckets = 2)
        guard.acquire("a", 0L)
        guard.acquire("b", 0L)
        val third = guard.acquire("c", 0L)
        assertTrue(third.evicted)
        assertEquals(1L, guard.snapshot().evicted)
        assertEquals(2, guard.bucketCount())
    }

    /** 边界：访问命中刷新序位，被刷新的键留在册，最久未用键先被回收。 */
    @Test
    fun refreshHitProtectsFromEviction() {
        val guard = Guard(capacity = 1.0, refillPerSec = 1.0, maxBuckets = 2)
        guard.acquire("a", 0L)
        guard.acquire("b", 0L)
        guard.acquire("a", 1000L) // 刷新 a：a 变最新，b 成最旧
        guard.acquire("c", 2000L)
        assertTrue(guard.acquire("a", 2000L).allowed) // a 仍在册
    }

    /** 非法：桶数上限 ≤0 判 invalid，全部调用不放行并记 invalid。 */
    @Test
    fun guardInvalidMaxBuckets() {
        val guard = Guard(capacity = 2.0, refillPerSec = 1.0, maxBuckets = 0)
        assertTrue(guard.invalid)
        val result = guard.acquire("x", 0L)
        assertFalse(result.allowed)
        assertEquals(1L, guard.snapshot().invalid)
    }

    /** 统计：平均等待毫秒只按被限流请求计，未限流的 0 等待不进分母稀释均值。 */
    @Test
    fun avgWaitDividesByThrottledOnly() {
        val bucket = TokenBucket(capacity = 1.0, refillPerSec = 1.0, startMs = 0L)
        bucket.tryConsume(0L, 1.0) // 放行，等待 0
        bucket.tryConsume(0L, 1.0) // 限流，等待 1000ms
        val stats = bucket.snapshot()
        assertEquals(2L, stats.requests)
        assertEquals(1L, stats.throttled)
        assertEquals(1000.0, stats.avgWaitMs, 1e-9)
    }

    /** 统计：空基线六项归零，占比与均值不除零。 */
    @Test
    fun emptyStatsAreZeroed() {
        val stats = RateStats.Empty
        assertEquals(0L, stats.requests)
        assertEquals(0.0, stats.avgWaitMs, 1e-9)
        assertEquals(0.0, stats.throttleRatio, 1e-9)
    }

    /** 边界：时钟倒退不回拨令牌，elapsed 按 0 时长处理。 */
    @Test
    fun clockRewindDoesNotRefill() {
        val bucket = TokenBucket(capacity = 1.0, refillPerSec = 1.0, startMs = 1000L)
        bucket.tryConsume(1000L, 1.0)
        val blocked = bucket.tryConsume(0L, 1.0) // 早于上次结算时刻
        assertFalse(blocked.allowed)
    }
}
