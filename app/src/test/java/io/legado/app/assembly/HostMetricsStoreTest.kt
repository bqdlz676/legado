package io.legado.app.assembly

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 指标存储口径测试（纯 JVM，不碰 Android）。
 *
 * 三条判据：
 * 1. 写一次读回，字段逐个相等；
 * 2. 文件被写坏（半截 JSON / 版本不认识），读回空表且不抛；
 * 3. 文件不存在时返回空表，不抛。
 */
class HostMetricsStoreTest {

    private fun tempFile(): File = File.createTempFile("host-metrics", ".json").apply { delete() }

    @Test
    fun `写入后读回字段一致`() {
        val file = tempFile()
        val store = HostMetricsStore(file)
        val report = HostBus.ExecReport(
            total = 2236,
            executed = 100,
            ok = 90,
            failed = 10,
            totalMs = 4321L,
            failures = listOf(
                HostBus.Executed("a.b", false, null, "host-invoke", "NPE", 1L, null)
            )
        )
        store.saveFrom(report, mapOf("weight" to 198, "misc" to 1273))

        val loaded = store.load()
        assertEquals(2236, loaded.total)
        assertEquals(100, loaded.executed)
        assertEquals(90, loaded.ok)
        assertEquals(10, loaded.failed)
        assertEquals(4321L, loaded.totalMs)
        assertEquals(198, loaded.domains["weight"])
        assertEquals(1273, loaded.domains["misc"])
        assertEquals(1, loaded.failures.size)
        assertEquals("a.b", loaded.failures[0].pkg)
        file.delete()
    }

    @Test
    fun `损坏文件回落空表不抛`() {
        val file = tempFile()
        file.writeText("{\"version\":1,\"total\":2236") // 半截 JSON：模拟进程被杀
        val loaded = HostMetricsStore(file).load()
        assertEquals(0, loaded.total)
        assertEquals(0, loaded.executed)
        file.delete()
    }

    @Test
    fun `版本不认识回落空表`() {
        val file = tempFile()
        file.writeText("{\"version\":99,\"total\":1,\"executed\":1,\"ok\":1,\"failed\":0}")
        assertEquals(0, HostMetricsStore(file).load().total)
        file.delete()
    }

    @Test
    fun `文件不存在返回空表`() {
        val file = tempFile()
        assertTrue(!file.exists())
        assertEquals(0, HostMetricsStore(file).load().executed)
    }
}
