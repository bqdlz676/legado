package io.legado.app.ui.map.sandbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SandboxParticleRingPool 单测：零分配固定槽位池的分配/释放/往返/遍历/清空与泛型可用性。
 * 纯 JVM，不引 Android / Compose / Robolectric。
 */
class SandboxParticleRingPoolTest {

    @Test
    fun capacityZeroIsTreatedAsOne() {
        val pool = SandboxParticleRingPool<String>(0)
        assertEquals(1, pool.freeCount) // capacity=0 按 1 处理，初始空闲槽为 1
        assertEquals(0, pool.size)
        val slot = pool.acquire()
        assertTrue(slot >= 0)
        assertEquals(-1, pool.acquire()) // 满后再分配返回 -1
    }

    @Test
    fun initialSizeZeroAndFreeCountEqualsCapacity() {
        val pool = SandboxParticleRingPool<String>(3)
        assertEquals(0, pool.size)
        assertEquals(3, pool.freeCount)
    }

    @Test
    fun acquireUntilFullReturnsMinusOne() {
        val pool = SandboxParticleRingPool<String>(3)
        val first = pool.acquire()
        val second = pool.acquire()
        val third = pool.acquire()
        assertTrue(first >= 0)
        assertTrue(second >= 0)
        assertTrue(third >= 0)
        assertEquals(3, pool.size)
        assertEquals(0, pool.freeCount)
        assertEquals(-1, pool.acquire()) // 池满，再取返回 -1
    }

    @Test
    fun releaseDecrementsSizeAndMarksSlotDead() {
        val pool = SandboxParticleRingPool<String>(3)
        val slot = pool.acquire()
        pool.put(slot, "alive")
        assertEquals(1, pool.size)
        assertTrue(pool.isAlive(slot))
        pool.release(slot)
        assertEquals(0, pool.size)
        assertEquals(3, pool.freeCount) // 容量 3 全空闲（原断言写 1 与初值/clear 口径矛盾）
        assertFalse(pool.isAlive(slot))
        assertNull(pool.get(slot))
    }

    @Test
    fun duplicateReleaseDoesNotInflateFreeCount() {
        val pool = SandboxParticleRingPool<String>(3)
        val slot = pool.acquire()
        pool.release(slot)
        pool.release(slot) // 重复释放必须被忽略
        assertEquals(0, pool.size)
        assertEquals(3, pool.freeCount) // freeCount 不超过 capacity
        assertFalse(pool.isAlive(slot))
    }

    @Test
    fun putGetRoundTrip() {
        val pool = SandboxParticleRingPool<String>(2)
        val slot = pool.acquire()
        pool.put(slot, "落文")
        assertEquals("落文", pool.get(slot))
    }

    @Test
    fun getOutOfBoundsReturnsNull() {
        val pool = SandboxParticleRingPool<String>(2)
        assertNull(pool.get(-1))
        assertNull(pool.get(2))
        assertNull(pool.get(99))
    }

    @Test
    fun putOutOfBoundsIsIgnored() {
        val pool = SandboxParticleRingPool<String>(2)
        pool.put(-1, "x") // 越界写入被忽略
        pool.put(2, "x")
        pool.put(99, "x")
        assertEquals(0, pool.size)
        assertEquals(2, pool.freeCount)
    }

    @Test
    fun forEachAliveOnlyVisitsAliveSlotsInStableOrder() {
        val pool = SandboxParticleRingPool<String>(3)
        val s0 = pool.acquire()
        val s1 = pool.acquire()
        val s2 = pool.acquire()
        pool.put(s0, "甲")
        pool.put(s1, "乙")
        pool.put(s2, "丙")
        // 先释放中间槽，确认遍历只命中存活槽
        pool.release(s1)
        val visited = mutableListOf<Pair<Int, String>>()
        pool.forEachAlive { slot, value -> visited.add(slot to value) }
        assertEquals(2, visited.size)
        assertEquals(s0, visited[0].first)
        assertEquals("甲", visited[0].second)
        assertEquals(s2, visited[1].first)
        assertEquals("丙", visited[1].second)
    }

    @Test
    fun forEachAliveReleasingCurrentSlotDoesNotSkipLater() {
        val pool = SandboxParticleRingPool<String>(3)
        val s0 = pool.acquire()
        val s1 = pool.acquire()
        val s2 = pool.acquire()
        pool.put(s0, "甲")
        pool.put(s1, "乙")
        pool.put(s2, "丙")
        val visited = mutableListOf<Int>()
        pool.forEachAlive { slot, _ ->
            if (slot == s1) {
                pool.release(s1) // 遍历中释放当前槽
            }
            visited.add(slot)
        }
        // 释放中间槽后，后续存活槽 s2 仍必须被遍历到，不能跳过
        assertEquals(listOf(s0, s1, s2), visited)
        assertFalse(pool.isAlive(s1))
    }

    @Test
    fun clearResetsSizeAndMarksAllDead() {
        val pool = SandboxParticleRingPool<String>(3)
        val s0 = pool.acquire()
        val s1 = pool.acquire()
        pool.put(s0, "甲")
        pool.put(s1, "乙")
        pool.clear()
        assertEquals(0, pool.size)
        assertEquals(3, pool.freeCount)
        assertFalse(pool.isAlive(s0))
        assertFalse(pool.isAlive(s1))
        assertNull(pool.get(s0))
    }

    @Test
    fun clearThenAcquireToFullCapacityAgain() {
        val pool = SandboxParticleRingPool<String>(3)
        repeat(3) { pool.acquire() }
        pool.clear()
        repeat(3) {
            assertTrue(pool.acquire() >= 0)
        }
        assertEquals(3, pool.size)
        assertEquals(0, pool.freeCount)
        assertEquals(-1, pool.acquire())
    }

    @Test
    fun thousandAcquireReleaseCycleKeepsInvariant() {
        val pool = SandboxParticleRingPool<Int>(3)
        repeat(1000) {
            val held = mutableListOf<Int>()
            while (true) {
                val slot = pool.acquire()
                if (slot < 0) break
                held.add(slot)
            }
            assertEquals(3, pool.size)
            assertEquals(0, pool.freeCount)
            for (slot in held) {
                pool.release(slot)
            }
            assertEquals(0, pool.size)
            assertEquals(3, pool.freeCount) // size/freeCount 自洽
        }
    }

    @Test
    fun genericStringPayloadWorks() {
        val pool = SandboxParticleRingPool<String>(1)
        val slot = pool.acquire()
        pool.put(slot, "sandbox")
        assertEquals("sandbox", pool.get(slot))
    }

    @Test
    fun genericIntPayloadWorks() {
        val pool = SandboxParticleRingPool<Int>(1)
        val slot = pool.acquire()
        pool.put(slot, 42)
        assertEquals(42, pool.get(slot))
    }
}
