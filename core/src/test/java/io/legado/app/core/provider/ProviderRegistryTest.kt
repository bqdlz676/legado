package io.legado.app.core.provider

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger

/**
 * [ProviderRegistry] 契约语义单测（纯 JVM，零 Android / ui 依赖）。
 *
 * 覆盖任务书点名的六类路径：注册 / 取用 / 覆盖 / 缺省 / 冲突 / 并发注册；外加非法空实现、
 * 自依赖成环、双向依赖成环三条登记校验。每条断言上方回源 ProviderRegistry.kt 的真实
 * 契约口径。测试内的接口与实现均为测试缝 Fake，不是生产件。
 */
class ProviderRegistryTest {

    /** 测试缝能力接口 A。 */
    private interface PortAlpha
    /** 测试缝能力接口 B。 */
    private interface PortBeta

    /** 测试缝实现：带一个可识别标签，供断言命中的是哪一份。 */
    private class NamedImpl(val label: String) : PortAlpha, PortBeta

    @Test
    fun `registered implementation is resolved back as the same instance`() {
        // 依据：ProviderRegistry.kt register —— 按类型登记实现；resolve —— 显式层优先取实现
        val registry = ProviderRegistry()
        val impl = NamedImpl("alpha-1")
        val result = registry.register(PortAlpha::class.java, impl)

        assertTrue(result is ProviderRegistry.RegistryResult.Ok)
        assertSame(impl, registry.resolve(PortAlpha::class.java))
        assertTrue(registry.isRegistered(PortAlpha::class.java))
    }

    @Test
    fun `overwrite replaces the previous implementation`() {
        // 依据：ProviderRegistry.kt register overwrite —— 同类型已登记时 overwrite=true 覆盖
        val registry = ProviderRegistry()
        val first = NamedImpl("first")
        val second = NamedImpl("second")
        registry.register(PortAlpha::class.java, first)

        val result = registry.register(PortAlpha::class.java, second, overwrite = true)

        assertTrue(result is ProviderRegistry.RegistryResult.Ok)
        assertSame(second, registry.resolve(PortAlpha::class.java))
        assertEquals(1, registry.size())
    }

    @Test
    fun `resolve falls back to default when explicit registration is absent`() {
        // 依据：ProviderRegistry.kt registerDefault —— 缺省兜底；resolve —— 先显式层后缺省层
        val registry = ProviderRegistry()
        val fallback = NamedImpl("default")
        val defaultResult = registry.registerDefault(PortAlpha::class.java, fallback)

        assertTrue(defaultResult is ProviderRegistry.RegistryResult.Ok)
        assertSame(fallback, registry.resolve(PortAlpha::class.java))
        assertTrue(registry.isRegistered(PortAlpha::class.java))
    }

    @Test
    fun `duplicate registration without overwrite returns conflict`() {
        // 依据：ProviderRegistry.kt Conflict —— 同类型已有实现且未允许覆盖，返回冲突分型
        val registry = ProviderRegistry()
        val first = NamedImpl("first")
        val second = NamedImpl("second")
        registry.register(PortAlpha::class.java, first)

        val result = registry.register(PortAlpha::class.java, second)

        assertTrue(result is ProviderRegistry.RegistryResult.Conflict)
        val conflict = result as ProviderRegistry.RegistryResult.Conflict
        assertEquals(PortAlpha::class.java.name, conflict.typeName)
        assertSame(first, conflict.existing)
        // 冲突不取新实现，旧实现仍在表内。
        assertSame(first, registry.resolve(PortAlpha::class.java))
    }

    @Test
    fun `unknown capability resolves to null without throwing`() {
        // 依据：ProviderRegistry.kt resolve —— 两层都没有返回 null，不抛异常穿透
        val registry = ProviderRegistry()
        assertNull(registry.resolve(PortAlpha::class.java))
        assertFalse(registry.isRegistered(PortAlpha::class.java))
        assertEquals(0, registry.size())
    }

    @Test
    fun `concurrent registration keeps table consistent with no escaped failure`() {
        // 依据：ProviderRegistry.kt —— 线程安全；显式层用 ConcurrentHashMap，登记复合操作持锁
        val registry = ProviderRegistry()
        val threads = 16
        val startGate = CountDownLatch(1)
        val doneGate = CountDownLatch(threads)
        val okCount = AtomicInteger(0)

        repeat(threads) { index ->
            Thread {
                startGate.await()
                val impl = NamedImpl("concurrent-$index")
                val result = registry.register(PortAlpha::class.java, impl, overwrite = true)
                if (result is ProviderRegistry.RegistryResult.Ok) {
                    okCount.incrementAndGet()
                }
                doneGate.countDown()
            }.start()
        }
        startGate.countDown()
        doneGate.await()

        assertEquals(threads, okCount.get())
        // 同类型覆盖语义下只留一份；并发结束后表内可取到非空实现。
        assertEquals(1, registry.size())
        assertTrue(registry.resolve(PortAlpha::class.java) is PortAlpha)
    }

    @Test
    fun `null implementation is rejected as invalid`() {
        // 依据：ProviderRegistry.kt Invalid —— 实现为空返回明确错误文本，不静默放行
        val registry = ProviderRegistry()
        // 以可空引用传入 null；非空断言转换（null as PortAlpha）会在调用前先抛 NPE，走不到拒绝分支。
        val nullImpl: PortAlpha? = null
        val result = registry.register(PortAlpha::class.java, nullImpl)

        assertTrue(result is ProviderRegistry.RegistryResult.Invalid)
        val invalid = result as ProviderRegistry.RegistryResult.Invalid
        assertTrue(invalid.reason.contains("实现为空"))
        assertFalse(registry.isRegistered(PortAlpha::class.java))
    }

    @Test
    fun `self dependency is rejected as cycle`() {
        // 依据：ProviderRegistry.kt Cycle —— 依赖清单含自身即判成环
        val registry = ProviderRegistry()
        val impl = NamedImpl("self")
        val result = registry.register(
            PortAlpha::class.java,
            impl,
            dependsOn = listOf(PortAlpha::class),
        )

        assertTrue(result is ProviderRegistry.RegistryResult.Cycle)
        val cycle = result as ProviderRegistry.RegistryResult.Cycle
        assertEquals(listOf(PortAlpha::class.java.name, PortAlpha::class.java.name), cycle.chain)
        assertFalse(registry.isRegistered(PortAlpha::class.java))
    }

    @Test
    fun `two way dependency is rejected as cycle with readable chain`() {
        // 依据：ProviderRegistry.kt findCycleBackTo —— 沿依赖闭包回到起点即回滚本次写入
        val registry = ProviderRegistry()
        val alpha = NamedImpl("alpha")
        val beta = NamedImpl("beta")
        registry.register(PortBeta::class.java, beta, dependsOn = listOf(PortAlpha::class))

        val result = registry.register(
            PortAlpha::class.java,
            alpha,
            dependsOn = listOf(PortBeta::class),
        )

        assertTrue(result is ProviderRegistry.RegistryResult.Cycle)
        val cycle = result as ProviderRegistry.RegistryResult.Cycle
        assertEquals(PortAlpha::class.java.name, cycle.chain.first())
        assertTrue(cycle.chain.contains(PortBeta::class.java.name))
        // 成环回滚：新条目未落表，旧条目仍在。
        assertFalse(registry.isRegistered(PortAlpha::class.java))
        assertTrue(registry.isRegistered(PortBeta::class.java))
    }

    @Test
    fun `acyclic dependency chain registers successfully`() {
        // 反向边界：不成环的依赖链必须放行（防止环检测把合法 DAG 误判成环）
        val registry = ProviderRegistry()
        val alpha = NamedImpl("alpha")
        val beta = NamedImpl("beta")
        registry.register(PortAlpha::class.java, alpha)
        val result = registry.register(
            PortBeta::class.java,
            beta,
            dependsOn = listOf(PortAlpha::class),
        )

        assertTrue(result is ProviderRegistry.RegistryResult.Ok)
        assertSame(alpha, registry.resolve(PortAlpha::class.java))
        assertSame(beta, registry.resolve(PortBeta::class.java))
    }
}
