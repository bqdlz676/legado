package io.legado.app.core.robust

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 断网闸：验「有快照/无快照/快照过期/网络恢复/重复判定幂等」五类。
 * 为什么必须验幂等：界面重组会反复调 resolve，带副作用就会出现「刷一次旧一档」。
 */
class OfflineGateTest {

    /** 可控时钟：把时间变成参数，测试不依赖真实时间。 */
    private class FakeClock(var now: Long = 1_000L) {
        fun read(): Long = now
    }

    @Test
    fun `断网且从未成功过给空态`() {
        val gate = OfflineGate<String>(clock = { 0L })
        assertEquals(OfflineResolution.Empty, gate.resolve(online = false))
    }

    @Test
    fun `断网有新鲜快照给缓存且带年龄`() {
        val clock = FakeClock()
        val gate = OfflineGate<String>(ttlMillis = 1_000L, clock = clock::read)
        gate.onSuccess("书架快照")
        clock.now += 400L
        val r = gate.resolve(online = false)
        assertTrue(r is OfflineResolution.Cached)
        r as OfflineResolution.Cached
        assertEquals("书架快照", r.value)
        assertEquals(400L, r.ageMillis)
    }

    @Test
    fun `断网且快照过期给陈旧态但仍交出内容`() {
        val clock = FakeClock()
        val gate = OfflineGate<String>(ttlMillis = 1_000L, clock = clock::read)
        gate.onSuccess("旧图")
        clock.now += 9_000L
        val r = gate.resolve(online = false)
        assertTrue(r is OfflineResolution.Stale)
        assertEquals("旧图", (r as OfflineResolution.Stale).value)
    }

    @Test
    fun `在线时不给旧图_一律等新数据`() {
        val clock = FakeClock()
        val gate = OfflineGate<String>(clock = clock::read)
        assertEquals(OfflineResolution.Awaiting, gate.resolve(online = true))
        gate.onSuccess("v1")
        // 在线时 resolve 不返回缓存：旧图冒充新图是最隐蔽的错
        assertEquals(OfflineResolution.Awaiting, gate.resolve(online = true))
        assertTrue(gate.hasSnapshot())
    }

    @Test
    fun `重复判定幂等_连续十次结果一致`() {
        val clock = FakeClock()
        val gate = OfflineGate<String>(ttlMillis = 1_000L, clock = clock::read)
        gate.onSuccess("x")
        val first = gate.resolve(online = false)
        repeat(10) {
            assertEquals(first, gate.resolve(online = false))
            assertEquals(first, gate.resolve(online = false))
        }
    }

    @Test
    fun `失败不清空旧快照_clear 才清`() {
        val clock = FakeClock()
        val gate = OfflineGate<String>(clock = clock::read)
        gate.onSuccess("keep")
        // 没有再调 onSuccess（模拟一次失败），快照必须还在
        assertTrue(gate.hasSnapshot())
        gate.clear()
        assertEquals(OfflineResolution.Empty, gate.resolve(online = false))
    }
}
