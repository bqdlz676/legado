package io.legado.app.core.pack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [StorageGuard] 空间预检单测（纯 JVM，剩余空间由内存假盘注入）。
 *
 * 覆盖：待落盘总量满足放行；不足按「总量 ×2 + 20 MiB 余量」拒下并带实测 / 所需；
 * 空间不可读保守拒下，不臆造充足放行。
 */
class StorageGuardTest {

    @Test
    fun `空间满足 预检放行`() {
        val disk = MemPackDisk(free = 100L * 1024 * 1024)
        val guard = StorageGuard(disk)

        val result = guard.ensure(10L * 1024 * 1024)

        assertTrue(result is StorageGuard.GuardResult.Ok)
    }

    @Test
    fun `空间不足 拒下并带实测与所需字节`() {
        val pending = 10L * 1024 * 1024
        val disk = MemPackDisk(free = 100L)
        val guard = StorageGuard(disk)

        val result = guard.ensure(pending)

        assertTrue(result is StorageGuard.GuardResult.Denied)
        val denied = result as StorageGuard.GuardResult.Denied
        assertEquals(100L, denied.free)
        val need = pending * 2 + StorageGuard.MARGIN_BYTES
        assertEquals(need, denied.need)
        assertTrue(denied.reason.contains("存储不足"))
    }

    @Test
    fun `空间不可读 保守拒下`() {
        val disk = MemPackDisk(free = -1L)
        val guard = StorageGuard(disk)

        val result = guard.ensure(1024)

        assertTrue(result is StorageGuard.GuardResult.Denied)
        assertTrue((result as StorageGuard.GuardResult.Denied).reason.contains("不可读取"))
    }
}
