package io.legado.app.ui2.detail

import io.legado.app.ui2.detail.skeleton.EmptyKind
import io.legado.app.ui2.detail.skeleton.ErrorKind
import io.legado.app.ui2.detail.skeleton.cacheEntryAvailable
import io.legado.app.ui2.detail.skeleton.emptyHeadline
import io.legado.app.ui2.detail.skeleton.emptyHint
import io.legado.app.ui2.detail.skeleton.errorHeadline
import io.legado.app.ui2.detail.skeleton.errorHint
import io.legado.app.ui2.detail.skeleton.mapEmptyKind
import io.legado.app.ui2.detail.skeleton.mapErrorKind
import io.legado.app.ui2.detail.skeleton.retryEnabled
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 空态三文案 / 错误两措辞映射，以及重试与缓存入口的布尔门控纯函数校验。 */
class DetailSkeletonTest {

    @Test
    fun `deleted empty headline`() {
        assertEquals("书籍已删除", emptyHeadline(EmptyKind.Deleted))
    }

    @Test
    fun `missing data empty headline`() {
        assertEquals("数据缺失", emptyHeadline(EmptyKind.MissingData))
    }

    @Test
    fun `not synced empty headline`() {
        assertEquals("尚未同步", emptyHeadline(EmptyKind.NotSynced))
    }

    @Test
    fun `empty reason deleted keyword maps to deleted`() {
        assertEquals(EmptyKind.Deleted, mapEmptyKind("这本书已被删除"))
    }

    @Test
    fun `empty reason synced keyword maps to not synced`() {
        assertEquals(EmptyKind.NotSynced, mapEmptyKind("书目尚未同步"))
    }

    @Test
    fun `empty reason unknown falls back to missing data`() {
        assertEquals(EmptyKind.MissingData, mapEmptyKind("别的什么空因"))
    }

    @Test
    fun `empty hints are non blank for all kinds`() {
        assertTrue(emptyHint(EmptyKind.Deleted).isNotBlank())
        assertTrue(emptyHint(EmptyKind.MissingData).isNotBlank())
        assertTrue(emptyHint(EmptyKind.NotSynced).isNotBlank())
    }

    @Test
    fun `offline error headline`() {
        assertEquals("网络已断开", errorHeadline(ErrorKind.Offline))
    }

    @Test
    fun `parse error headline`() {
        assertEquals("内容解析失败", errorHeadline(ErrorKind.Parse))
    }

    @Test
    fun `cache entry available only for offline`() {
        assertTrue(cacheEntryAvailable(ErrorKind.Offline))
        assertFalse(cacheEntryAvailable(ErrorKind.Parse))
    }

    @Test
    fun `retry enabled for both error kinds`() {
        assertTrue(retryEnabled(ErrorKind.Offline))
        assertTrue(retryEnabled(ErrorKind.Parse))
    }

    @Test
    fun `error message network keyword maps to offline`() {
        assertEquals(ErrorKind.Offline, mapErrorKind("网络断开，连接超时"))
        assertEquals(ErrorKind.Offline, mapErrorKind("当前离线"))
    }

    @Test
    fun `error message unknown falls back to parse`() {
        assertEquals(ErrorKind.Parse, mapErrorKind("书页结构对不上"))
    }

    @Test
    fun `error hints are non blank for both kinds`() {
        assertTrue(errorHint(ErrorKind.Offline).isNotBlank())
        assertTrue(errorHint(ErrorKind.Parse).isNotBlank())
    }
}
