package io.legado.app.core.data.shared

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger

/**
 * [SharedStoreRegistry] 共享单例容器纯 JVM 单测（只用 org.junit + JDK 并发原语）。
 *
 * 断言回源切片-21 §1.1/§1.2：双引擎引用同一单例（引用恒等）、供应器只执行一次、
 * 重复登记默认冲突不覆盖、不同键互不串实例、并发首次访问只落一份。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class SharedStoreRegistryTest {

    /** 假 Store：带标签便于区分实例身份。 */
    private class FakeStore(val tag: String)

    private fun placeKey() = sharedStoreKey<FakeStore>(SharedStoreKeys.PLACE_STORE)
    private fun chronoKey() = sharedStoreKey<FakeStore>(SharedStoreKeys.CHRONOLOGY_STORE)

    @Test
    fun `两次懒加载取到同一单例且供应器只调一次`() {
        // 红点：getOrCreate 每次新建实例，双引擎各持一份，违反 §1.1 共享实例引用数=1。
        val registry = SharedStoreRegistry()
        val calls = AtomicInteger(0)
        val key = placeKey()

        val first = registry.getOrCreate(key) {
            calls.incrementAndGet()
            FakeStore("place")
        }
        val second = registry.getOrCreate(key) {
            calls.incrementAndGet()
            FakeStore("place-other")
        }

        assertSame(first, second)
        assertEquals(1, calls.get())
        assertTrue(registry.contains(key))
        assertEquals(1, registry.size())
    }

    @Test
    fun `显式登记后取用同一实例`() {
        // 红点：登记与取用走错键层，取到 null 或另一实例。
        val registry = SharedStoreRegistry()
        val key = placeKey()
        val impl = FakeStore("registered")

        val result = registry.register(key, impl)
        assertTrue(result is SharedRegistryResult.Ok)
        assertSame(impl, registry.get(key))
    }

    @Test
    fun `重复登记默认冲突不覆盖，允许覆盖后换新实例`() {
        // 红点：同键二次登记静默覆盖，旧实例被顶替，双引擎可能中途换成第二份缓存。
        val registry = SharedStoreRegistry()
        val key = placeKey()
        val first = FakeStore("first")
        val second = FakeStore("second")

        registry.register(key, first)
        val conflict = registry.register(key, second)
        assertTrue(conflict is SharedRegistryResult.Conflict)
        assertSame(first, registry.get(key))

        val overwrite = registry.register(key, second, overwrite = true)
        assertTrue(overwrite is SharedRegistryResult.Ok)
        assertSame(second, registry.get(key))
    }

    @Test
    fun `不同键各自独立实例互不串缓存`() {
        // 红点：键层只按类型或收口错误，地名与年代两份数据互相顶替成双轨。
        val registry = SharedStoreRegistry()
        val place = registry.getOrCreate(placeKey()) { FakeStore("place") }
        val chrono = registry.getOrCreate(chronoKey()) { FakeStore("chrono") }

        assertFalse(place === chrono)
        assertEquals(2, registry.size())
        assertSame(place, registry.get(placeKey()))
        assertSame(chrono, registry.get(chronoKey()))
    }

    @Test
    fun `未登记按键取用返回 null 不抛异常`() {
        // 红点：未登记穿透异常或返回占位空实例，上层空态兜底失去明确失败信号。
        val registry = SharedStoreRegistry()
        assertNull(registry.get(placeKey()))
        assertFalse(registry.contains(placeKey()))
    }

    @Test
    fun `并发首次懒加载只落一份实例且供应器单次执行`() {
        // 红点：懒加载路径未收口并发，竞态下供应器跑多次、落进两份实例。
        val registry = SharedStoreRegistry()
        val key = placeKey()
        val threads = 16
        val startGate = CountDownLatch(1)
        val doneGate = CountDownLatch(threads)
        val calls = AtomicInteger(0)
        val instances = mutableListOf<FakeStore>()
        val lock = Any()

        repeat(threads) {
            Thread {
                startGate.await()
                val instance = registry.getOrCreate(key) {
                    calls.incrementAndGet()
                    FakeStore("concurrent")
                }
                synchronized(lock) { instances += instance }
                doneGate.countDown()
            }.start()
        }
        startGate.countDown()
        doneGate.await()

        assertEquals(1, calls.get())
        assertEquals(threads, instances.size())
        instances.forEach { assertSame(instances[0], it) }
        assertEquals(1, registry.size())
    }

    @Test
    fun `已知键名钉死地名与年代两个共享位`() {
        // 红点：键名漂移成两侧各起一名，登记与取用错位成两份缓存实例。
        assertEquals("place_store", SharedStoreKeys.PLACE_STORE)
        assertEquals("chronology_store", SharedStoreKeys.CHRONOLOGY_STORE)
    }
}
