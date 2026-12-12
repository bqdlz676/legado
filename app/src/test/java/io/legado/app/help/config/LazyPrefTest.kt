package io.legado.app.help.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/**
 * [LazyPref] 懒读委托单测：首读默认值一致、并发首读只初始化一次、set 刷新缓存并回写。
 * 纯 JVM 跑通，不触 Android 偏好存储。
 */
class LazyPrefTest {

    @Test
    fun `first read returns read default and repeated reads are cached`() {
        var reads = 0
        val pref = LazyPref(read = { reads++; "default" }, write = {})

        assertEquals("default", pref.get())
        assertEquals("default", pref.get())
        assertEquals(1, reads)
    }

    @Test
    fun `concurrent first read initializes exactly once`() {
        val reads = AtomicInteger(0)
        val pref = LazyPref(read = { reads.incrementAndGet(); "value" }, write = {})
        val threads = 200
        val start = CountDownLatch(1)
        val barrier = CountDownLatch(threads)
        // 并发收集必须用线程安全列表：200 线程同时 add 普通 ArrayList 会在扩容竞态下丢条目，
        // 与委托「首读只初始化一次」的契约无关；once-only 计数断言（reads==1）保持不变。
        val values = CopyOnWriteArrayList<String>()

        repeat(threads) {
            thread {
                start.await()
                values.add(pref.get())
                barrier.countDown()
            }
        }
        start.countDown()
        barrier.await()

        assertEquals(1, reads.get())
        assertEquals(threads, values.size)
        values.forEach { assertSame("value", it) }
    }

    @Test
    fun `set refreshes cached value and persists through write`() {
        var persisted: String? = null
        val pref = LazyPref(read = { "def" }, write = { persisted = it })

        assertEquals("def", pref.get())
        pref.set("custom")
        assertEquals("custom", pref.get())
        assertEquals("custom", persisted)
    }

    @Test
    fun `set before first read skips read and persists`() {
        var reads = 0
        val persisted = mutableListOf<String>()
        val pref = LazyPref(read = { reads++; "def" }, write = { persisted.add(it) })

        pref.set("x")
        assertEquals("x", pref.get())
        assertEquals(0, reads)
        assertEquals(listOf("x"), persisted)
    }
}
