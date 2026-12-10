package io.legado.app.core.port

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 端口假实现契约单测 · A 组：随机 / 键值 / 网络抓取 / 文件读写 / 日志（纯 JVM，零 Android）。
 *
 * 本组只钉内存 Fake 的行为口径，不锁生产实现；每条用例对应一个端口契约判据。
 */
class PortFakesTestA {

    // ---- RandomPort ----

    @Test
    fun `random nextInt stays inside bound and empty bound returns zero`() {
        // 依据：RandomPort.nextInt —— 0..bound-1；bound<=0 返回 0
        val random = FakeRandomPort(seed = 42L)
        repeat(50) {
            val value = random.nextInt(10)
            assertTrue(value in 0 until 10)
        }
        assertEquals(0, random.nextInt(0))
        assertEquals(0, random.nextInt(-3))
    }

    @Test
    fun `random same seed reproduces the same sequence`() {
        // 依据：FakeRandomPort —— 固定种子确定性序列，断言可逐位钉死
        val first = FakeRandomPort(seed = 7L)
        val second = FakeRandomPort(seed = 7L)
        repeat(10) {
            assertEquals(first.nextLong(), second.nextLong())
        }
    }

    @Test
    fun `random nextBytes honors size and non positive size gives empty array`() {
        // 依据：RandomPort.nextBytes —— size<=0 返回空数组
        val random = FakeRandomPort(seed = 1L)
        assertEquals(5, random.nextBytes(5).size)
        assertEquals(0, random.nextBytes(0).size)
        assertEquals(0, random.nextBytes(-2).size)
    }

    // ---- KeyValueStorePort ----

    @Test
    fun `kv put get remove and keys round trip`() {
        // 依据：KeyValueStorePort getString/putString/remove/keys
        val store = FakeKeyValueStorePort()
        assertNull(store.getString("chapter-1"))

        store.putString("chapter-1", "第三回")
        assertEquals("第三回", store.getString("chapter-1"))
        assertEquals(setOf("chapter-1"), store.keys())

        store.remove("chapter-1")
        assertNull(store.getString("chapter-1"))
        assertEquals(0, store.keys().size)
    }

    @Test
    fun `kv blank key is ignored without throwing`() {
        // 依据：KeyValueStorePort.putString —— 空串键由实现层忽略，不抛异常
        val store = FakeKeyValueStorePort()
        store.putString("", "ignored")
        assertEquals(0, store.keys().size)
    }

    // ---- FetchPort ----

    @Test
    fun `fetch canned success is returned by url`() {
        // 依据：FetchPort.fetch —— 成功带状态码 / 字节体 / 内容类型
        val body = "hello".toByteArray()
        val port: FetchPort = FakeFetchPort(
            canned = mapOf(
                "https://example.com/a" to FetchOutcome.Success(
                    statusCode = 200,
                    bodyBytes = body,
                    contentType = "text/plain",
                ),
            ),
        )
        val outcome = port.fetch(FetchRequest(url = "https://example.com/a"))
        assertEquals(true, outcome is FetchOutcome.Success)
        val success = outcome as FetchOutcome.Success
        assertEquals(200, success.statusCode)
        assertArrayEquals(body, success.bodyBytes)
        assertEquals("text/plain", success.contentType)
    }

    @Test
    fun `fetch uncanned url falls back to network unreachable failure`() {
        // 依据：FetchOutcome.Failure —— 失败以分型表达，不抛异常
        val port: FetchPort = FakeFetchPort()
        val outcome = port.fetch(FetchRequest(url = "https://offline.example.com"))
        assertEquals(true, outcome is FetchOutcome.Failure)
        val failure = outcome as FetchOutcome.Failure
        assertEquals(FetchFailure.NETWORK_UNREACHABLE, failure.reason)
        assertEquals(false, failure.detail.isNullOrEmpty())
    }

    // ---- FilePort ----

    @Test
    fun `file write read bytes and text round trip with utf 8`() {
        // 依据：FilePort writeBytes/readBytes/writeText/readText；文本固定 UTF-8
        val files = FakeFilePort()
        assertFalse(files.exists("note.txt"))
        assertNull(files.readText("note.txt"))

        assertEquals(true, files.writeText("note.txt", "满庭芳"))
        assertEquals(true, files.exists("note.txt"))
        assertEquals("满庭芳", files.readText("note.txt"))
        assertArrayEquals("满庭芳".toByteArray(Charsets.UTF_8), files.readBytes("note.txt"))
    }

    @Test
    fun `file missing read returns null and delete missing returns false`() {
        // 依据：FilePort —— 读不到返回 null，删不存在返回 false，不抛异常
        val files = FakeFilePort()
        assertNull(files.readBytes("ghost.bin"))
        assertFalse(files.delete("ghost.bin"))

        files.writeBytes("a.bin", ByteArray(3))
        assertEquals(true, files.delete("a.bin"))
        assertFalse(files.delete("a.bin"))
    }

    // ---- LogPort ----

    @Test
    fun `log records entries by level tag and message`() {
        // 依据：LogPort.log；FakeLogPort.entries 返回不可变快照
        val log = FakeLogPort()
        log.log(LogPort.Level.WARN, "reader", "字体缺失回落")
        log.log(LogPort.Level.ERROR, "fetch", "网络不可达")

        val entries = log.entries()
        assertEquals(2, entries.size)
        assertEquals(LogPort.Level.WARN, entries[0].level)
        assertEquals("reader", entries[0].tag)
        assertEquals("字体缺失回落", entries[0].message)
        assertEquals(LogPort.Level.ERROR, entries[1].level)

        log.clear()
        assertEquals(0, log.entries().size)
    }
}
