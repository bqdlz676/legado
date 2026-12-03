package io.legado.app.ui.font

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB232 回归 pin2 · 字体缓存淘汰未钉分支现状锁定（只钉既有行为，不新增口径）。
 *
 * 被钉对象：[FontCacheEvictor] / [FontCacheEntry] / [FontCacheDefaults]。
 * 既有行为由 [FontCacheEvictorTest] 覆盖未超容量 / 超一字节淘汰 / 双键排序 / 释放字节 /
 * touch 计数递增与同刻幂等 / 整表六类拒绝 / 跨排列确定序；本件只补钉既有件未钉的分支：
 * touch 三项拒绝闸（空键 / 负字节 / 负时刻）、项数上限为负、项数与容量贴线合法、
 * 容量闸先于项数上限闸、兜底默认常量取值。
 * 断言逐条注释注明源码行号；纯 JVM 驱动，不引用 Android 类型。
 */
class FontPin2CacheEvictorContractTest {

    private companion object {
        const val CAP = 100L
        const val MAX_ITEMS = 12
    }

    private fun entry(
        key: String,
        bytes: Long,
        count: Int = 0,
        atMs: Long = 1000L,
    ) = FontCacheEntry(
        key = key,
        bytes = bytes,
        usageCount = count,
        lastUsedAtMs = atMs,
    )

    private fun touchRejected(result: FontCacheTouchResult) =
        result as FontCacheTouchResult.FontCacheTouchRejected

    private fun evictRejected(state: FontCacheState) =
        state as FontCacheState.FontCacheRejected

    // ---------- touch 单项拒绝闸（既有件未钉） ----------

    @Test
    fun `pin touch blank key rejected empty key`() {
        // 钉现状：FontCacheEvictor.kt:31-34 touch 首闸空键落 EMPTY_KEY，计数与时刻不更新
        val result = FontCacheEvictor.touch(entry("   ", 10, count = 2, atMs = 1000), atMs = 2000)

        assertTrue(result is FontCacheTouchResult.FontCacheTouchRejected)
        assertEquals(FontCacheRejectReason.EMPTY_KEY, touchRejected(result).reason)
    }

    @Test
    fun `pin touch negative bytes rejected negative bytes`() {
        // 钉现状：FontCacheEvictor.kt:35-38 次闸项字节为负落 NEGATIVE_BYTES
        val result = FontCacheEvictor.touch(entry("body", -1), atMs = 2000)

        assertEquals(FontCacheRejectReason.NEGATIVE_BYTES, touchRejected(result).reason)
    }

    @Test
    fun `pin touch negative timestamp rejected negative timestamp`() {
        // 钉现状：FontCacheEvictor.kt:39-42 三闸命中时刻为负落 NEGATIVE_TIMESTAMP
        val result = FontCacheEvictor.touch(entry("body", 10, atMs = 1000), atMs = -1)

        assertEquals(FontCacheRejectReason.NEGATIVE_TIMESTAMP, touchRejected(result).reason)
    }

    // ---------- 整表评估：上限贴线与闸顺序 ----------

    @Test
    fun `pin negative item limit rejected item limit exceeded`() {
        // 钉现状：FontCacheEvictor.kt:76-83 maxItems < 0 落 ITEM_LIMIT_EXCEEDED，原值不带单项键 / 字节
        val state = FontCacheEvictor.evict(
            listOf(entry("body", 10)),
            capacityBytes = CAP,
            maxItems = -1,
        )

        assertTrue(state is FontCacheState.FontCacheRejected)
        val rejected = evictRejected(state)
        assertEquals(FontCacheRejectReason.ITEM_LIMIT_EXCEEDED, rejected.reason)
        assertNull(rejected.offendingKey)
        assertNull(rejected.offendingBytes)
    }

    @Test
    fun `pin entry count equal to item limit allowed`() {
        // 钉现状：FontCacheEvictor.kt:128 仅 items.size > maxItems 才拒，等于上限本值合法
        val state = FontCacheEvictor.evict(
            listOf(entry("a", 30), entry("b", 30)),
            capacityBytes = 60,
            maxItems = 2,
        )

        assertTrue(state is FontCacheState.FontCacheIdle)
    }

    @Test
    fun `pin total bytes equal to capacity stays idle`() {
        // 钉现状：FontCacheEvictor.kt:137-140 totalBytes <= capacityBytes 落 Idle，等于容量本值不淘汰
        val state = FontCacheEvictor.evict(
            listOf(entry("a", 40), entry("b", 20)),
            capacityBytes = 60,
            maxItems = MAX_ITEMS,
        )

        assertTrue(state is FontCacheState.FontCacheIdle)
    }

    @Test
    fun `pin capacity nonpositive checked before negative item limit`() {
        // 钉现状：FontCacheEvictor.kt:68-75 容量闸先于 :76-83 项数上限闸，闸顺序固定不调换
        val state = FontCacheEvictor.evict(
            listOf(entry("body", 10)),
            capacityBytes = 0,
            maxItems = -1,
        )

        assertEquals(FontCacheRejectReason.CAPACITY_NON_POSITIVE, evictRejected(state).reason)
    }

    // ---------- 兜底默认常量取值（钉现状，不新增口径） ----------

    @Test
    fun `pin default constants anchor 600kb 12 items min usage one`() {
        // 钉现状：FontCacheState.kt:28 DEFAULT_CAPACITY_BYTES 兜底缓存总容量 600KB
        // 钉现状：FontCacheState.kt:36 DEFAULT_MAX_ITEMS 兜底项数上限 12；:43 MIN_USAGE_COUNT 首次命中计数 1
        assertEquals(600L * 1024, FontCacheDefaults.DEFAULT_CAPACITY_BYTES)
        assertEquals(12, FontCacheDefaults.DEFAULT_MAX_ITEMS)
        assertEquals(1, FontCacheDefaults.MIN_USAGE_COUNT)
    }
}
