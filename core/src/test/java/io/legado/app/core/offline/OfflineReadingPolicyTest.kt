package io.legado.app.core.offline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * READ-OFFLINE-01 离线/弱网/可读范围裁决内核测试。
 * 断言：断网/弱网/已下载/未下载四象限归类正确；离线有缓存可翻页；离线无缓存给重试；
 * 整册离线标识；未知网络兜底重试不空屏。纯 JVM。
 */
class OfflineReadingPolicyTest {

    private fun range(whole: Boolean, cached: Int, total: Int) = ReadableRange(
        wholeBookDownloaded = whole,
        cachedChapterCount = cached,
        totalChapterCount = total,
        cachedChapterTitles = emptyList(),
    )

    @Test
    fun `offline with cache reads cache and can turn page`() {
        val verdict = OfflineReadingPolicy.decide(
            online = false, weakNetwork = false, cachedPageCount = 12,
            failed = true, range = range(false, 3, 20),
        )
        assertEquals(OfflineQuadrant.OFFLINE_CACHED, verdict.quadrant)
        assertTrue(verdict.canTurnPage)
        assertFalse(verdict.retryVisible)
        assertNotNull(verdict.offlineBanner)
    }

    @Test
    fun `offline without cache shows empty state with retry`() {
        val verdict = OfflineReadingPolicy.decide(
            online = false, weakNetwork = false, cachedPageCount = 0,
            failed = true, range = range(false, 0, 20),
        )
        assertEquals(OfflineQuadrant.OFFLINE_UNCACHED, verdict.quadrant)
        assertFalse(verdict.canTurnPage)
        assertTrue(verdict.retryVisible)
    }

    @Test
    fun `weak net degrades to saveflow but keeps reading`() {
        val verdict = OfflineReadingPolicy.decide(
            online = true, weakNetwork = true, cachedPageCount = 0,
            failed = false, range = range(false, 0, 20),
        )
        assertEquals(OfflineQuadrant.WEAK_NET, verdict.quadrant)
        assertTrue(verdict.canTurnPage)
        assertNotNull(verdict.offlineBanner)
    }

    @Test
    fun `online uncached failed gives retry`() {
        val verdict = OfflineReadingPolicy.decide(
            online = true, weakNetwork = false, cachedPageCount = 0,
            failed = true, range = range(false, 0, 20),
        )
        assertEquals(OfflineQuadrant.ONLINE_UNCACHED, verdict.quadrant)
        assertTrue(verdict.retryVisible)
    }

    @Test
    fun `unknown network falls back to retry without blank screen`() {
        val verdict = OfflineReadingPolicy.decide(
            online = null, weakNetwork = false, cachedPageCount = 0,
            failed = true, range = range(false, 0, 20),
        )
        assertEquals(OfflineQuadrant.UNKNOWN, verdict.quadrant)
        assertTrue(verdict.retryVisible)
        assertNotNull(verdict.offlineBanner)
    }

    @Test
    fun `whole book offline label only when fully downloaded`() {
        assertEquals("整册离线", OfflineReadingPolicy.wholeBookOfflineLabel(range(true, 20, 20)))
        assertNull(OfflineReadingPolicy.wholeBookOfflineLabel(range(false, 3, 20)))
    }

    @Test
    fun `readable range describes partial and full cache`() {
        assertEquals("整册已下载，当前可离线阅读", range(true, 20, 20).describe())
        assertEquals("已缓存 3 章 / 共 20 章", range(false, 3, 20).describe())
        assertEquals("本章尚未下载，联网后可续读", range(false, 0, 20).describe())
    }
}
