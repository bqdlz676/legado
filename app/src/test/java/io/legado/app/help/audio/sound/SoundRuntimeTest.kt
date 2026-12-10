package io.legado.app.help.audio.sound

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SoundRuntime] 生命周期状态机单测（纯 JVM，假后端驱动）。
 *
 * 覆盖：懒装配只装配一次、高水位修剪释放、低水位保留、释放后自恢复、暂存三态回灌、
 * 前后台同步、换装配释放旧后端、后台状态继承、释放幂等、未装配入口静默 no-op。
 */
class SoundRuntimeTest {

    private class FakeBackend : SoundRuntimeBackend {
        override var mode: SoundMode = SoundMode.DEFAULT
        var preloadCalls = 0
        val played = mutableListOf<SoundEffect>()
        var foregroundCalls = 0
        var backgroundCalls = 0
        var releaseCalls = 0

        override fun preload() {
            preloadCalls++
        }

        override fun play(effect: SoundEffect): PolicyResult {
            played.add(effect)
            return PolicyResult(PlayDecision.PLAY, null)
        }

        override fun onForeground() {
            foregroundCalls++
        }

        override fun onBackground() {
            backgroundCalls++
        }

        override fun release() {
            releaseCalls++
        }
    }

    private fun runtimeWith(factory: (() -> SoundRuntimeBackend?)? = null) =
        SoundRuntime(factory = factory)

    @Test
    fun `懒装配只装配一次，重复取用不重建后端`() {
        val backend = FakeBackend()
        val runtime = runtimeWith { backend }

        assertTrue(runtime.ensureAttached())
        assertFalse(runtime.ensureAttached())
        assertSame(backend, runtime.currentBackend())
        assertEquals(0, backend.releaseCalls)
    }

    @Test
    fun `已装配播放转发后端，未装配静默 no-op 不抛`() {
        val detached = runtimeWith()
        detached.play(SoundEffect.TAP_BUTTON)

        val backend = FakeBackend()
        val runtime = runtimeWith { backend }
        runtime.ensureAttached()
        runtime.play(SoundEffect.TAP_BUTTON)
        assertEquals(listOf(SoundEffect.TAP_BUTTON), backend.played)
    }

    @Test
    fun `高水位修剪释放后端并清空引用`() {
        val backend = FakeBackend()
        val runtime = runtimeWith { backend }
        runtime.ensureAttached()

        assertTrue(runtime.handleTrimMemory(SoundRuntime.HIGH_TRIM_LEVEL))
        assertEquals(1, backend.releaseCalls)
        assertFalse(runtime.isAttached)
        assertNull(runtime.currentBackend())
    }

    @Test
    fun `低水位修剪不释放后端`() {
        val backend = FakeBackend()
        val runtime = runtimeWith { backend }
        runtime.ensureAttached()

        assertFalse(runtime.handleTrimMemory(20))
        assertTrue(runtime.isAttached)
        assertEquals(0, backend.releaseCalls)
    }

    @Test
    fun `释放后再次取用自恢复，重建新后端并释放旧后端`() {
        val first = FakeBackend()
        val second = FakeBackend()
        var supply = listOf(first, second).iterator()
        val runtime = runtimeWith { supply.next() }

        runtime.ensureAttached()
        runtime.release()
        assertEquals(1, first.releaseCalls)

        assertTrue(runtime.ensureAttached())
        assertSame(second, runtime.currentBackend())
        assertEquals(0, second.releaseCalls)
    }

    @Test
    fun `未装配期间同步的三态在装配后回灌后端`() {
        val runtime = runtimeWith()
        runtime.syncMode(SoundMode.MUTED)
        assertEquals(SoundMode.MUTED, runtime.pendingSyncMode)

        val backend = FakeBackend()
        runtime.attach(backend)
        assertEquals(SoundMode.MUTED, backend.mode)
    }

    @Test
    fun `已装配前后台回调转发后端并记录标记`() {
        val backend = FakeBackend()
        val runtime = runtimeWith { backend }
        runtime.ensureAttached()

        runtime.onBackground()
        assertFalse(runtime.isForeground)
        assertEquals(1, backend.backgroundCalls)

        runtime.onForeground()
        assertTrue(runtime.isForeground)
        assertEquals(1, backend.foregroundCalls)
    }

    @Test
    fun `未装配前后台只记标记不触发装配`() {
        var factoryCalls = 0
        val runtime = runtimeWith { factoryCalls++; FakeBackend() }

        runtime.onBackground()
        assertFalse(runtime.isForeground)
        runtime.onForeground()
        assertTrue(runtime.isForeground)
        assertFalse(runtime.isAttached)
        assertEquals(0, factoryCalls)
    }

    @Test
    fun `换装配先释放旧后端`() {
        val first = FakeBackend()
        val second = FakeBackend()
        val runtime = runtimeWith()

        runtime.attach(first)
        runtime.attach(second)
        assertEquals(1, first.releaseCalls)
        assertSame(second, runtime.currentBackend())
    }

    @Test
    fun `后台释放后重建的新后端继承后台标记`() {
        val backend = FakeBackend()
        val runtime = runtimeWith { backend }
        runtime.ensureAttached()
        runtime.onBackground()
        runtime.release()

        val fresh = FakeBackend()
        runtime.attach(fresh)
        assertEquals(1, fresh.backgroundCalls)
        assertEquals(0, fresh.foregroundCalls)
    }

    @Test
    fun `释放幂等，重复调用不抛`() {
        val backend = FakeBackend()
        val runtime = runtimeWith { backend }
        runtime.ensureAttached()

        runtime.release()
        runtime.release()
        assertEquals(1, backend.releaseCalls)
        assertFalse(runtime.isAttached)
    }

    @Test
    fun `工厂落空保持未装配状态`() {
        val runtime = runtimeWith { null }
        assertFalse(runtime.ensureAttached())
        assertFalse(runtime.isAttached)
        runtime.play(SoundEffect.TAP_BUTTON)
    }
}
