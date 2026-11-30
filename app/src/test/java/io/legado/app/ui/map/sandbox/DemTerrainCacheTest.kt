package io.legado.app.ui.map.sandbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/**
 * DEM 单例缓存单测（D13，纯 JVM，不读 assets / 不引 Android）。
 *
 * 计数桩：解码块内 [AtomicInteger] 计数，验证单飞 / 失败不重试 / 实例唯一；
 * 真值 fixture 由 [DemTerrainElevation.create] 纯 JVM 构造，不走 BitmapFactory。
 */
class DemTerrainCacheTest {

    /** 2×2 真值 fixture：行 0 北缘 0/255，行 1 南缘 0/255。 */
    private fun truth(): DemTerrainElevation =
        DemTerrainElevation.create(2, 2, intArrayOf(0, 255, 0, 255))

    @Before
    fun setUp() {
        // 缓存是进程内单例：用例间清空，避免上一用例的键污染计数断言。
        DemTerrainCache.clear()
    }

    @Test
    fun `同键连续两次解码只跑一次且返回同一实例`() {
        val count = AtomicInteger(0)
        val key = "repeat/asset.png"
        val first = DemTerrainCache.decodeOnce(key) {
            count.incrementAndGet()
            truth()
        }
        val second = DemTerrainCache.decodeOnce(key) {
            count.incrementAndGet()
            truth()
        }
        assertEquals(1, count.get())
        assertSame(first, second)
    }

    @Test
    fun `8 线程并发首调同一键解码仅一次`() {
        val count = AtomicInteger(0)
        val key = "concurrent/asset.png"
        val barrier = CountDownLatch(1)
        val threads = (1..8).map {
            thread {
                barrier.await()
                DemTerrainCache.decodeOnce(key) {
                    count.incrementAndGet()
                    truth()
                }
            }
        }
        barrier.countDown()
        threads.forEach { it.join(10_000) }
        assertEquals(1, count.get())
    }

    @Test
    fun `解码抛异常缓存 Flat，第二次不再尝试解码`() {
        val count = AtomicInteger(0)
        val key = "failure/asset.png"
        val first = DemTerrainCache.decodeOnce(key) {
            count.incrementAndGet()
            throw IllegalStateException("boom")
        }
        assertEquals(TerrainElevation.Flat, first)
        val second = DemTerrainCache.decodeOnce(key) {
            count.incrementAndGet()
            truth()
        }
        assertEquals(1, count.get())
        assertEquals(TerrainElevation.Flat, second)
    }

    @Test
    fun `未命中先兜底 Flat，解码完成后同键返回真值且不新增实例`() {
        val key = "state/asset.png"
        assertNull(DemTerrainCache.peek(key))
        val count = AtomicInteger(0)
        val decoded = DemTerrainCache.decodeOnce(key) {
            count.incrementAndGet()
            truth()
        }
        val cached = DemTerrainCache.peek(key)
        assertSame(decoded, cached)
        assertEquals(1, count.get())
    }

    @Test
    fun `订阅注册时回推当前值，解码写回后通知订阅者`() {
        val key = "observe/asset.png"
        val seen = mutableListOf<TerrainElevation?>()
        val unsubscribe = DemTerrainCache.observe(key) { seen.add(it) }
        // 尚无值：注册不回推。
        assertEquals(0, seen.size)
        DemTerrainCache.decodeOnce(key) { truth() }
        assertEquals(1, seen.size)
        assertSame(seen.first(), DemTerrainCache.peek(key))
        unsubscribe()
    }

    @Test
    fun `内存清理后通知订阅者为空，再次解码计数加一并返回新实例`() {
        val count = AtomicInteger(0)
        val key = "trim/asset.png"
        val seen = mutableListOf<TerrainElevation?>()
        val unsubscribe = DemTerrainCache.observe(key) { seen.add(it) }
        val before = DemTerrainCache.decodeOnce(key) {
            count.incrementAndGet()
            truth()
        }
        assertEquals(1, count.get())

        DemTerrainCache.clear()
        // O-1：清理必须回推 null，存活订阅者不得继续持旧真值实例。
        assertNull(seen.last())
        assertNull(DemTerrainCache.peek(key))

        // 清后重解：只再解一次（计数 +1），且拿到新实例，不是清前旧实例。
        val after = DemTerrainCache.decodeOnce(key) {
            count.incrementAndGet()
            truth()
        }
        assertEquals(2, count.get())
        assertNotSame(before, after)
        assertSame(after, DemTerrainCache.peek(key))
        unsubscribe()
    }
}
