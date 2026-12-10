package io.legado.app.base

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * 权限理由闸门纯并发单测（纯 JVM，JUnit4；AtomicBoolean 守护，不引平台时钟）。
 *
 * 覆盖：同一闸门只在首次授权前展示一次理由；并发 100 路抢闸只有一路拿到。线程池段仅按入参
 * 超时记录，不改调度与等待口径。
 */
class PermissionRationaleGateTest {

    @Test
    fun onlyFirstPermissionCheckShowsRationale() {
        val gate = PermissionRationaleGate()

        assertTrue(gate.acquire())
        assertFalse(gate.acquire())
        assertFalse(gate.acquire())
    }

    @Test
    fun concurrentPermissionChecksOnlyAcquireOnce() {
        val gate = PermissionRationaleGate()
        val executor = Executors.newFixedThreadPool(8)

        try {
            val results = (1..100).map {
                executor.submit<Boolean> { gate.acquire() }
            }.map { it.get(5, TimeUnit.SECONDS) }

            assertEquals(1, results.count { it })
        } finally {
            executor.shutdownNow()
        }
    }
}
