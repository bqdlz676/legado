package io.legado.app.core.pack

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.InputStream

/**
 * [RangeDownloader] 断点续传与重试单测（纯 JVM，假 Transport 给固定字节流）。
 *
 * 覆盖：半个 .part 从断点接上；已落满不重下；开流失败指数退避后成功；重试耗尽返失败；
 * 退避时长经注入缝，测试 0 延迟不空转睡眠。
 */
class RangeDownloaderTest {

    /** 假网络：按 url 给固定字节流，从 rangeStart 切片；可配置前 N 次开流失败。 */
    private class FakeTransport(
        private val data: Map<String, ByteArray>,
        private val failFirstOpens: Int = 0,
    ) : Transport {
        val requestedStarts = ArrayList<Long>()
        private var openCount = 0

        override fun open(url: String, rangeStart: Long): InputStream? {
            requestedStarts.add(rangeStart)
            openCount++
            if (openCount <= failFirstOpens) return null
            val bytes = data[url] ?: return null
            val start = rangeStart.toInt().coerceIn(0, bytes.size)
            return ByteArrayInputStream(bytes.copyOfRange(start, bytes.size))
        }

        override fun contentLength(url: String): Long = data[url]?.size?.toLong() ?: -1L
    }

    private fun spec(id: String, bytes: Long) =
        PackSpec(id, PackTier.P1, bytes, "sha-$id", listOf("dict/$id.bin"), "1.0", emptyList())

    private fun downloader(transport: Transport, disk: MemPackDisk) = RangeDownloader(
        transport = transport,
        disk = disk,
        maxRetries = 3,
        backoffMs = { 0L },
        sleeper = {},
    )

    @Test
    fun `半个part 从断点Range接上拼齐全片`() {
        val full = ByteArray(100) { (it % 256).toByte() }
        val half = full.copyOfRange(0, 50)
        val disk = MemPackDisk()
        requireNotNull(disk.openWrite("pack/p1.part")) { "part 写通道应可打开" }.use { it.write(half) }

        val transport = FakeTransport(mapOf("url/p1" to full))
        val outcome = downloader(transport, disk).download(
            spec("p1", 100),
            url = "url/p1",
            partPath = "pack/p1.part",
            onProgress = { _, _ -> },
        )

        assertTrue(outcome is DownloadOutcome.Done)
        assertEquals(100L, disk.length("pack/p1.part"))
        assertArrayEquals(full, requireNotNull(disk.openRead("pack/p1.part")) { "part 读通道应可打开" }.readBytes())
        assertEquals("续传起点应为已落盘的 50 字节", 50L, transport.requestedStarts.first())
    }

    @Test
    fun `已落满 不重下直接完成`() {
        val full = ByteArray(40) { 7 }
        val disk = MemPackDisk()
        requireNotNull(disk.openWrite("pack/p1.part")) { "part 写通道应可打开" }.use { it.write(full) }
        val transport = FakeTransport(mapOf("url/p1" to full))

        val outcome = downloader(transport, disk).download(
            spec("p1", 40), "url/p1", "pack/p1.part", { _, _ -> },
        )

        assertTrue(outcome is DownloadOutcome.Done)
        assertTrue("已落满不应再开流", transport.requestedStarts.isEmpty())
    }

    @Test
    fun `前两次开流失败 第三次退避后成功`() {
        val full = ByteArray(20) { 3 }
        val disk = MemPackDisk()
        val transport = FakeTransport(mapOf("url/p1" to full), failFirstOpens = 2)

        val outcome = downloader(transport, disk).download(
            spec("p1", 20), "url/p1", "pack/p1.part", { _, _ -> },
        )

        assertTrue(outcome is DownloadOutcome.Done)
        assertEquals(3, transport.requestedStarts.size)
        assertArrayEquals(full, requireNotNull(disk.openRead("pack/p1.part")) { "part 读通道应可打开" }.readBytes())
    }

    @Test
    fun `重试耗尽 返失败并带尝试次数`() {
        val disk = MemPackDisk()
        val transport = FakeTransport(emptyMap(), failFirstOpens = 99)

        val outcome = downloader(transport, disk).download(
            spec("p1", 20), "url/p1", "pack/p1.part", { _, _ -> },
        )

        assertTrue(outcome is DownloadOutcome.Failed)
        val failed = outcome as DownloadOutcome.Failed
        assertEquals("首攻 + 3 次重试共 4 次", 4, failed.attempts)
        assertTrue(failed.reason.isNotEmpty())
    }
}
