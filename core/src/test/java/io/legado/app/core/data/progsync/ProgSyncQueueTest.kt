package io.legado.app.core.data.progsync

import io.legado.app.core.port.FakeKeyValueStorePort
import io.legado.app.core.data.progsync.port.ProgSyncTransportPort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ProgSyncQueue] 离线入队 / 恢复重放 / 持久化 / 退避单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：断网入队不丢；恢复后按 FIFO 顺序补推；队列落 KV 端口，新实例重启可恢复；
 * 失败条目按退避延后，未到期不重打；毒丸剔除不卡死队列。每条用例标注「改坏哪条规则会让它红」。
 */
class ProgSyncQueueTest {

    private fun doc(bookId: String, modified: Long = 1700000000000L) = ProgSyncDocument(
        kind = ProgSyncKind.READ_PROGRESS,
        deviceId = "dev-a",
        capturedAt = modified,
        entries = listOf(
            ReadProgressEntry(
                bookId = bookId,
                chapterId = "ch-1",
                chapterIndex = 0,
                charOffset = 10,
                lastModified = modified,
            ),
        ),
    )

    private fun failure() = ProgSyncTransportPort.UploadOutcome.Failure("网络未连接")
    private fun success() = ProgSyncTransportPort.UploadOutcome.Success

    @Test
    fun `断网入队后首轮全部留队并按入队顺序尝试`() {
        // 红点：失败条目被丢出队，或重放乱序，本断言红。
        val store = FakeKeyValueStorePort()
        val queue = ProgSyncQueue(store, TestClock(1000L))
        queue.enqueue(ProgSyncKind.READ_PROGRESS, ProgSyncCodec.encode(doc("book-a")))
        queue.enqueue(ProgSyncKind.READ_PROGRESS, ProgSyncCodec.encode(doc("book-b")))
        queue.enqueue(ProgSyncKind.READ_PROGRESS, ProgSyncCodec.encode(doc("book-c")))

        val offline = FakeTransport(listOf(failure(), failure(), failure()))
        val report = queue.drain(offline)

        assertEquals(3, report.retried.size)
        assertTrue(report.uploaded.isEmpty())
        assertEquals(3, queue.size())
        // 尝试顺序即入队顺序。
        assertEquals(
            listOf("read_progress|book-a", "read_progress|book-b", "read_progress|book-c"),
            offline.uploads,
        )
    }

    @Test
    fun `恢复联网后按原 FIFO 顺序补推并出队`() {
        // 红点：恢复后乱序补推，或成功条目仍滞留，本断言红。
        val store = FakeKeyValueStorePort()
        val clock = TestClock(1000L)
        val queue = ProgSyncQueue(store, clock)
        queue.enqueue(ProgSyncKind.READ_PROGRESS, ProgSyncCodec.encode(doc("book-a")))
        queue.enqueue(ProgSyncKind.READ_PROGRESS, ProgSyncCodec.encode(doc("book-b")))
        queue.enqueue(ProgSyncKind.READ_PROGRESS, ProgSyncCodec.encode(doc("book-c")))

        queue.drain(FakeTransport(listOf(failure(), failure(), failure())))

        // 失败条目已按退避延后；推进时钟越过退避封顶间隔后，才进入恢复重放。
        clock.advance(ProgSyncBackoff.MAX_DELAY_MS + 1)
        val online = FakeTransport(listOf(success(), success(), success()))
        val report = queue.drain(online)

        assertEquals(
            listOf("read_progress|book-a", "read_progress|book-b", "read_progress|book-c"),
            online.uploads,
        )
        assertEquals(3, report.uploaded.size)
        assertEquals(0, queue.size())
    }

    @Test
    fun `队列持久化到 KV 端口新实例重启不丢`() {
        // 红点：队列只活在内存，重启后条目消失，本断言红。
        val store = FakeKeyValueStorePort()
        val first = ProgSyncQueue(store, TestClock(1000L))
        first.enqueue(ProgSyncKind.READ_PROGRESS, ProgSyncCodec.encode(doc("book-a")))
        val vocabDoc = ProgSyncDocument(
            kind = ProgSyncKind.VOCAB_LOG,
            deviceId = "dev-a",
            capturedAt = 1700000000000L,
            entries = listOf(
                VocabLogEntry(
                    word = "克",
                    bookId = "book-b",
                    definition = "战胜",
                    createdAt = 1700000000000L,
                    lastModified = 1700000000000L,
                ),
            ),
        )
        first.enqueue(ProgSyncKind.VOCAB_LOG, ProgSyncCodec.encode(vocabDoc))

        val restored = ProgSyncQueue(store, TestClock(1000L))
        assertEquals(2, restored.size())
        assertEquals(
            listOf("read_progress", "vocab_log"),
            restored.pending().map { it.kindWire },
        )
    }

    @Test
    fun `失败条目未到退避时间本轮延后不重打`() {
        // 红点：退避间隔没生效，失败后立刻又打，本断言第二次 drain 仍有上传即红。
        val clock = TestClock(1000L)
        val store = FakeKeyValueStorePort()
        val queue = ProgSyncQueue(store, clock)
        queue.enqueue(ProgSyncKind.READ_PROGRESS, ProgSyncCodec.encode(doc("book-a")))

        val offline = FakeTransport(listOf(failure()))
        queue.drain(offline)
        assertEquals(1, offline.uploads.size)

        // 立刻再排：未到期，延后，不再调传输。
        val immediate = FakeTransport(emptyList())
        val deferredReport = queue.drain(immediate)
        assertEquals(1, deferredReport.deferred.size)
        assertTrue(immediate.uploads.isEmpty())

        // 推进过退避间隔后可再次重放。
        clock.advance(ProgSyncBackoff.MAX_DELAY_MS + 1)
        val retry = FakeTransport(listOf(failure()))
        queue.drain(retry)
        assertEquals(1, retry.uploads.size)
    }

    @Test
    fun `载荷解码失败的毒丸条目剔除不卡死队列`() {
        // 红点：毒丸抛异常穿透，或反复重放堵死后面条目，本断言红。
        val store = FakeKeyValueStorePort()
        val queue = ProgSyncQueue(store, TestClock(1000L))
        queue.enqueue(ProgSyncKind.READ_PROGRESS, "{broken-json")
        queue.enqueue(ProgSyncKind.READ_PROGRESS, ProgSyncCodec.encode(doc("book-ok")))

        val online = FakeTransport(listOf(success()))
        val report = queue.drain(online)

        assertEquals(1, report.skipped.size)
        assertEquals(1, report.uploaded.size)
        assertEquals(0, queue.size())
    }
}
