package io.legado.app.core.data.progsync

import io.legado.app.core.port.FakeKeyValueStorePort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ProgSyncHookRegistry] 触发钩子单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：读完一章 / 切后台 / 下拉书架三个触发点各被调用一次并可断言；钩子只把
 * 请求入队，不直接做网络 IO；空数据也记一次触发。每条用例标注「改坏哪条规则会让它红」。
 */
class ProgSyncHooksTest {

    private fun doc(bookId: String) = ProgSyncDocument(
        kind = ProgSyncKind.READ_PROGRESS,
        deviceId = "dev-a",
        capturedAt = 1700000000000L,
        entries = listOf(
            ReadProgressEntry(
                bookId = bookId,
                chapterId = "ch-1",
                chapterIndex = 0,
                charOffset = 10,
                lastModified = 1700000000000L,
            ),
        ),
    )

    @Test
    fun `三个触发点各调用一次并按顺序留痕`() {
        // 红点：某触发点没记上，或留痕顺序 / 类别错位，本断言红。
        val queue = ProgSyncQueue(FakeKeyValueStorePort(), TestClock(1000L))
        val registry = ProgSyncHookRegistry(queue, TestClock(1000L))

        registry.requestSync(ProgSyncTrigger.CHAPTER_FINISHED, listOf(doc("book-a")))
        registry.requestSync(ProgSyncTrigger.APP_BACKGROUND, listOf(doc("book-b")))
        registry.requestSync(ProgSyncTrigger.SHELF_PULL_REFRESH, listOf(doc("book-c")))

        val triggers = registry.invocations.map { it.trigger }
        assertEquals(
            listOf(
                ProgSyncTrigger.CHAPTER_FINISHED,
                ProgSyncTrigger.APP_BACKGROUND,
                ProgSyncTrigger.SHELF_PULL_REFRESH,
            ),
            triggers,
        )
        assertEquals(
            listOf("read_progress", "read_progress", "read_progress"),
            registry.invocations.flatMap { it.kindWire },
        )
        // 钩子只把文档入队，三条都进了离线队列。
        assertEquals(3, queue.size())
    }

    @Test
    fun `同一触发点可重复调用每次都留痕`() {
        // 红点：重复触发被去重吞掉，本断言留痕数偏少即红。
        val queue = ProgSyncQueue(FakeKeyValueStorePort(), TestClock(1000L))
        val registry = ProgSyncHookRegistry(queue, TestClock(1000L))

        registry.requestSync(ProgSyncTrigger.APP_BACKGROUND, listOf(doc("a")))
        registry.requestSync(ProgSyncTrigger.APP_BACKGROUND, listOf(doc("b")))

        assertEquals(2, registry.invocations.size)
        assertEquals(2, queue.size())
    }

    @Test
    fun `无新数据时触发仍留一次空请求`() {
        // 红点：空文档被钩子静默忽略、不留痕，上层无法判断触发是否发生，本断言红。
        val queue = ProgSyncQueue(FakeKeyValueStorePort(), TestClock(1000L))
        val registry = ProgSyncHookRegistry(queue, TestClock(1000L))

        registry.requestSync(ProgSyncTrigger.SHELF_PULL_REFRESH, emptyList())

        assertEquals(1, registry.invocations.size)
        assertTrue(registry.invocations.first().kindWire.isEmpty())
        assertEquals(0, queue.size())
    }
}
