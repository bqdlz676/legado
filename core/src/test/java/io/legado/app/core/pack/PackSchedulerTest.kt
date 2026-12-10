package io.legado.app.core.pack

import io.legado.app.core.port.ClockPort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * [PackScheduler] 批次编排单测（纯 JVM，网络 / 磁盘 / 时钟 / 选择全部注入）。
 *
 * 覆盖：三片串行，中途一片下载失败，其余两片仍完成；撤选取消保断点、下次选中续传；
 * 进度状态机推到 Done / Failed / Cancelled；离线批次全部推迟。
 */
class PackSchedulerTest {

    private class FixedClock(private val millis: Long) : ClockPort {
        override fun nowMillis(): Long = millis
    }

    /** 假网络：按 url 给固定字节流；失败 url 开流返 null。 */
    private class FakeTransport(
        private val data: Map<String, ByteArray>,
        private val deadUrls: Set<String>,
    ) : Transport {
        override fun open(url: String, rangeStart: Long): InputStream? {
            if (url in deadUrls) return null
            val bytes = data[url] ?: return null
            return ByteArrayInputStream(bytes.copyOfRange(rangeStart.toInt(), bytes.size))
        }

        override fun contentLength(url: String): Long = data[url]?.size?.toLong() ?: -1L
    }

    private fun shaOf(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }

    private fun buildZip(member: String, body: ByteArray): ByteArray {
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { zip ->
            zip.putNextEntry(ZipEntry(member))
            zip.write(body)
            zip.closeEntry()
        }
        return bos.toByteArray()
    }

    @Test
    fun `三片串行 中途一片失败其余两片仍完成`() {
        val disk = MemPackDisk()
        val store = PackStore(disk, FixedClock(1_700_000_000_000L))

        val archives = linkedMapOf<String, ByteArray>()
        val specs = listOf("a", "b", "c").map { id ->
            val member = "dict/$id.bin"
            val body = "正文-$id".toByteArray(Charsets.UTF_8)
            val archive = buildZip(member, body)
            archives["url/$id"] = archive
            PackSpec(id, PackTier.P1, archive.size.toLong(), shaOf(archive),
                listOf(member), "1.0", emptyList())
        }

        val transport = FakeTransport(archives, deadUrls = setOf("url/b"))
        val downloader = RangeDownloader(transport, disk, backoffMs = { 0L }, sleeper = {})
        val installer = PackInstaller(disk, PackVerifier(disk), store)
        val planner = PackPlanner(StorageGuard(disk), Long.MAX_VALUE)
        val manifest = PackManifest(specs, null)
        val progress = ArrayList<PackProgress>()

        val scheduler = PackScheduler(
            manifest = manifest,
            planner = planner,
            downloader = downloader,
            installer = installer,
            store = store,
            urlOf = { "url/${it.packId}" },
            onProgress = { progress.add(it) },
            selection = PackSelection(chosen = setOf("a", "b", "c")),
        )

        val result = scheduler.runBatch(NetworkState(true, true), PowerState(true, 100))

        assertEquals("a、c 完成", listOf("a", "c"), result.completed)
        assertEquals("b 失败", setOf("b"), result.failed.keys)
        assertTrue(result.cancelled.isEmpty())
        assertTrue(result.deferred.isEmpty())
        assertTrue(store.isInstalled("a"))
        assertTrue(store.isInstalled("c"))
        assertFalse(store.isInstalled("b"))

        val states = progress.map { it.state }.toSet()
        assertTrue(states.contains(PackState.Done))
        assertTrue(states.contains(PackState.Failed))
    }

    @Test
    fun `取消在下的片 part保留 下次选中续传完成`() {
        val disk = MemPackDisk()
        val manifest = PackManifest(emptyList(), null)
        val store = PackStore(disk, FixedClock(1_700_000_000_000L), manifest)

        val archives = linkedMapOf<String, ByteArray>()
        val specs = listOf("a", "b").map { id ->
            val member = "dict/$id.bin"
            // 正文超过单块（8KiB）：取消探针在下一块边界停流，part 断点才会落在部分字节上。
            // 高熵随机字节保证 deflate 后压缩包仍大于单块，重复正文会被压到单块内导致断点落满片。
            val rnd = java.util.Random(42L)
            val body = ByteArray(12_000).also { rnd.nextBytes(it) }
            val archive = buildZip(member, body)
            archives["url/$id"] = archive
            PackSpec(id, PackTier.P1, archive.size.toLong(), shaOf(archive),
                listOf(member), "1.0", emptyList())
        }
        val manifestFull = PackManifest(specs, null)

        val transport = FakeTransport(archives, emptySet())
        val downloader = RangeDownloader(transport, disk, backoffMs = { 0L }, sleeper = {})
        val installer = PackInstaller(disk, PackVerifier(disk), store)
        val planner = PackPlanner(StorageGuard(disk), Long.MAX_VALUE)

        // 构造期进度回调里要回写同一编排器；局部 val 在自身初始化器内不可见，先用可空占位持有，
        // 构造完成后再取出非空实例供后续批次调用（回调在 runBatch 执行期才触发，引用届时已就位）。
        var schedulerRef: PackScheduler? = null
        // 撤选只在第一批生效一次；第二批重新选中 b 后续传不得被同一回调再次撤选。
        var deselectedOnce = false
        schedulerRef = PackScheduler(
            manifest = manifestFull,
            planner = planner,
            downloader = downloader,
            installer = installer,
            store = store,
            urlOf = { "url/${it.packId}" },
            onProgress = { p ->
                // b 下出第一块后撤选：触发取消探针在下一块边界停流。
                if (p.packId == "b" && p.state == PackState.Downloading && p.downloaded > 0 && !deselectedOnce) {
                    deselectedOnce = true
                    schedulerRef!!.updateSelection(PackSelection(chosen = setOf("a")))
                }
            },
            selection = PackSelection(chosen = setOf("a", "b")),
        )
        val scheduler = requireNotNull(schedulerRef) { "调度器不应为空" }

        val first = scheduler.runBatch(NetworkState(true, true), PowerState(true, 100))
        assertEquals(listOf("a"), first.completed)
        assertEquals(listOf("b"), first.cancelled)
        assertTrue("取消后 part 断点保留", disk.exists("pack/b.part"))
        val partial = disk.length("pack/b.part")
        assertTrue("断点应为部分字节", partial > 0 && partial < archives.getValue("url/b").size)
        assertFalse(store.isInstalled("b"))

        // 重新选中 b：从断点续传，不重下已落字节。
        scheduler.updateSelection(PackSelection(chosen = setOf("a", "b")))
        val second = scheduler.runBatch(NetworkState(true, true), PowerState(true, 100))
        assertEquals(listOf("b"), second.completed)
        assertTrue(store.isInstalled("b"))
        assertFalse(disk.exists("pack/b.part"))
    }

    @Test
    fun `离线批次 全部推迟不下载`() {
        val disk = MemPackDisk()
        val archive = buildZip("dict/a.bin", "x".toByteArray())
        val spec = PackSpec("a", PackTier.P1, archive.size.toLong(), shaOf(archive),
            listOf("dict/a.bin"), "1.0", emptyList())
        val manifest = PackManifest(listOf(spec), null)
        val store = PackStore(disk, FixedClock(1_700_000_000_000L), manifest)
        val transport = FakeTransport(mapOf("url/a" to archive), emptySet())
        val scheduler = PackScheduler(
            manifest = manifest,
            planner = PackPlanner(StorageGuard(disk), Long.MAX_VALUE),
            downloader = RangeDownloader(transport, disk, backoffMs = { 0L }, sleeper = {}),
            installer = PackInstaller(disk, PackVerifier(disk), store),
            store = store,
            urlOf = { "url/${it.packId}" },
            selection = PackSelection(chosen = setOf("a")),
        )

        val result = scheduler.runBatch(NetworkState(false, false), PowerState(true, 100))

        assertTrue(result.completed.isEmpty())
        assertTrue(result.failed.isEmpty())
        assertTrue(result.cancelled.isEmpty())
        assertTrue(result.deferred.containsKey("a"))
    }
}
