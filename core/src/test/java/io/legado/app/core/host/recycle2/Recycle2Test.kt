package io.legado.app.core.host.recycle2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * recycle2 三包件（Pool / Bucket2 / RecycleStatsRecorder）纯 JVM 单测。
 *
 * 三线口径：正常走查（取用→还回→复用）；边界（空池、上限临界、零记录）；
 * 非法（重复还回、外来件归还、负尺寸、桶数或上限非正）。断言回源生产件 KDoc：
 * 空池新建标 created、重复还回标 doubleReturn 丢弃、超上限归末桶标 overflow。
 */
class Recycle2Test {

    /** 正常：空池取用走工厂新建，回执标 created。 */
    @Test
    fun `acquire from empty pool creates fresh item`() {
        val pool = Pool { Any() }
        val entry = pool.acquire()
        assertTrue(entry.created)
        assertEquals(0, pool.idleCount())
    }

    /** 正常：还回后再次取用复用同一游离件，回执标未新建。 */
    @Test
    fun `release then acquire reuses same instance`() {
        val pool = Pool { Any() }
        val first = pool.acquire()
        pool.release(first.item)
        val second = pool.acquire()
        assertFalse(second.created)
        assertSame(first.item, second.item)
    }

    /** 非法：同一对象重复还回标 doubleReturn，游离件数不膨胀。 */
    @Test
    fun `repeated release is double return and discarded`() {
        val pool = Pool { Any() }
        val item = pool.acquire().item
        assertFalse(pool.release(item).doubleReturn)
        assertTrue(pool.release(item).doubleReturn)
        assertEquals(1, pool.idleCount())
    }

    /** 正常：同时发出的两件是不同实例，不互相串用。 */
    @Test
    fun `two issued items are distinct instances`() {
        val pool = Pool { Any() }
        val first = pool.acquire()
        val second = pool.acquire()
        assertNotSame(first.item, second.item)
    }

    /** 正常：等分桶边界落桶正确，带内尺寸不标溢出。 */
    @Test
    fun `bucket divides equal bands`() {
        val bucket = Bucket2(bucketCount = 4, maxSize = 100)
        assertEquals(0, bucket.slot(0).index)
        assertEquals(0, bucket.slot(24).index)
        assertEquals(1, bucket.slot(25).index)
        assertEquals(2, bucket.slot(50).index)
        assertEquals(3, bucket.slot(99).index)
        assertFalse(bucket.slot(50).overflow)
    }

    /** 正常：尺寸 ≥ 上限归末桶并标 overflow。 */
    @Test
    fun `size at or above max overflows to last bucket`() {
        val bucket = Bucket2(bucketCount = 4, maxSize = 100)
        val atMax = bucket.slot(100)
        assertEquals(3, atMax.index)
        assertTrue(atMax.overflow)
        val above = bucket.slot(200)
        assertEquals(3, above.index)
        assertTrue(above.overflow)
    }

    /** 非法：负尺寸返 -1 槽位，不落桶。 */
    @Test
    fun `negative size returns invalid slot`() {
        val bucket = Bucket2(bucketCount = 4, maxSize = 100)
        val slot = bucket.slot(-1)
        assertEquals(-1, slot.index)
        assertFalse(slot.overflow)
    }

    /** 非法：桶数 ≤0 判 invalid，任何尺寸不落桶。 */
    @Test
    fun `zero bucket count is invalid`() {
        val bucket = Bucket2(bucketCount = 0, maxSize = 100)
        assertTrue(bucket.invalid)
        assertEquals(-1, bucket.slot(10).index)
    }

    /** 非法：上限 ≤0 判 invalid，任何尺寸不落桶。 */
    @Test
    fun `zero max size is invalid`() {
        val bucket = Bucket2(bucketCount = 4, maxSize = 0)
        assertTrue(bucket.invalid)
        assertEquals(-1, bucket.slot(10).index)
    }

    /** 边界：恰为上限的尺寸即按溢出处理，不混入末桶带内。 */
    @Test
    fun `exact max size boundary overflows`() {
        val bucket = Bucket2(bucketCount = 2, maxSize = 10)
        assertTrue(bucket.slot(10).overflow)
        assertFalse(bucket.slot(9).overflow)
    }

    /** 非法：归还从未发出过的外来件标 doubleReturn，不入池。 */
    @Test
    fun `release foreign item is double return`() {
        val pool = Pool { Any() }
        val foreign = Any()
        assertTrue(pool.release(foreign).doubleReturn)
        assertEquals(0, pool.idleCount())
    }

    /** 对账：统计器登记取用、还回、新建、重复归还、溢出五路支路。 */
    @Test
    fun `stats recorder matches branches`() {
        val recorder = RecycleStatsRecorder()
        recorder.recordAcquire(fresh = true)
        recorder.recordAcquire(fresh = false)
        recorder.recordRelease(doubleReturn = false)
        recorder.recordRelease(doubleReturn = true)
        recorder.recordOverflow()
        val stats = recorder.snapshot()
        assertEquals(2L, stats.acquireCount)
        assertEquals(2L, stats.releaseCount)
        assertEquals(1L, stats.createdCount)
        assertEquals(1L, stats.doubleReturnCount)
        assertEquals(1L, stats.overflowCount)
    }

    /** 对账：Empty 基线五项归零，与实测快照不是同一对象。 */
    @Test
    fun `empty stats baseline is zero and distinct`() {
        val recorder = RecycleStatsRecorder()
        recorder.recordAcquire(fresh = true)
        val stats = recorder.snapshot()
        assertFalse(RecycleStats.Empty === stats)
        assertEquals(0L, RecycleStats.Empty.acquireCount)
        assertEquals(0L, RecycleStats.Empty.createdCount)
    }
}
