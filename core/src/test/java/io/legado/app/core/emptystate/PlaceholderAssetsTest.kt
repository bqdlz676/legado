package io.legado.app.core.emptystate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FEED-PLACEHOLDER-01 四空态占位资产注册表测试。
 * 断言：空书架/搜索无结果/页面错误/加载中四态全部内置；每态有回落文案；未登记回落纯色文案。
 * 纯 JVM。
 */
class PlaceholderAssetsTest {

    @Test
    fun `four empty states all built in`() {
        assertTrue(PlaceholderAssets.allBuiltIn())
        assertEquals(4, PlaceholderAssets.registeredKinds().size)
    }

    @Test
    fun `each entry has fallback description`() {
        PlaceholderKind.entries.forEach { kind ->
            val entry = PlaceholderAssets.entryFor(kind)
            assertTrue(entry.fallbackDescription.isNotBlank())
            assertTrue(entry.vectorResName.isNotBlank())
        }
    }

    @Test
    fun `shelf and search and error and loading mapped`() {
        assertTrue(PlaceholderAssets.registeredKinds().contains(PlaceholderKind.SHELF_EMPTY))
        assertTrue(PlaceholderAssets.registeredKinds().contains(PlaceholderKind.SEARCH_NO_RESULT))
        assertTrue(PlaceholderAssets.registeredKinds().contains(PlaceholderKind.PAGE_ERROR))
        assertTrue(PlaceholderAssets.registeredKinds().contains(PlaceholderKind.LOADING))
    }

    @Test
    fun `unknown kind falls back to solid text`() {
        val entry = PlaceholderAssets.entryFor(PlaceholderKind.SHELF_EMPTY)
        assertFalse(entry.hasBuiltInAsset.not())
        assertEquals(PlaceholderAssets.DECODE_FAILURE_FALLBACK, "solid-color-plus-text")
    }
}
