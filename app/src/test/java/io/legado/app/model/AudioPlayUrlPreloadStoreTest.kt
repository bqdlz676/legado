package io.legado.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 音频播放 URL 预取仓库验收（纯 JVM，JUnit4）。
 *
 * 覆盖：已完成预取只被匹配章节消费；reset 后旧世代结果被拒收；同章加载中不重复发请求；
 * 章节失效后陈旧预取落不进，新一轮世代可正常完成并消费。
 */
class AudioPlayUrlPreloadStoreTest {

    private val firstKey = AudioPlayUrlKey("book", "source", 1)
    private val secondKey = AudioPlayUrlKey("book", "source", 2)

    @Test
    fun `completed preload is consumed only by the matching chapter`() {
        val store = AudioPlayUrlPreloadStore()
        val generation = requireNotNull(store.begin(firstKey))
        store.complete(firstKey, generation, "https://example.com/1.mp3", "line one")

        assertNull(store.consume(secondKey))
        assertEquals(
            PreloadedAudioPlayUrl("https://example.com/1.mp3", "line one"),
            store.consume(firstKey),
        )
        assertNull(store.consume(firstKey))
    }

    @Test
    fun `reset rejects a late result from an old book or source`() {
        val store = AudioPlayUrlPreloadStore()
        val generation = requireNotNull(store.begin(firstKey))
        store.reset()
        store.complete(firstKey, generation, "https://example.com/stale.mp3")

        assertNull(store.consume(firstKey))
    }

    @Test
    fun `same chapter is not requested twice while loading`() {
        val store = AudioPlayUrlPreloadStore()
        val generation = store.begin(firstKey)

        assertNull(store.begin(firstKey))
        store.finish(firstKey)
        assertEquals(generation, store.begin(firstKey))
    }

    @Test
    fun `invalidating a chapter clears stored and late preload results`() {
        val store = AudioPlayUrlPreloadStore()
        val generation = requireNotNull(store.begin(firstKey))
        store.invalidate(firstKey)
        assertFalse(store.complete(firstKey, generation, "https://example.com/stale.mp3"))

        assertNull(store.consume(firstKey))

        val freshGeneration = requireNotNull(store.begin(firstKey))
        assertTrue(store.complete(firstKey, freshGeneration, "https://example.com/fresh.mp3"))
        assertEquals(
            PreloadedAudioPlayUrl("https://example.com/fresh.mp3", null),
            store.consume(firstKey),
        )
    }
}
