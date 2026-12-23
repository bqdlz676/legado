package io.legado.app.ui.rss.subscribe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * RSS 订阅屏空态档位纯推导断言。
 * 优先级口径：错误 > 离线 > 检索无果 > 空库；列表非空归内容态
 * （见 RssSubscribeEmptySlotDeriver.derive）。
 */
class RssSubscribeEmptySlotTest {

    @Test
    fun `error 态压过离线态`() {
        val slot = RssSubscribeEmptySlotDeriver.derive(
            errorMessage = "解析失败",
            offline = true,
            query = "kw",
            listEmpty = true,
        )
        assertEquals(RssSubscribeEmptySlot.ERROR, slot)
    }

    @Test
    fun `离线无错有检索词归离线档`() {
        val slot = RssSubscribeEmptySlotDeriver.derive(
            errorMessage = null,
            offline = true,
            query = "kw",
            listEmpty = true,
        )
        assertEquals(RssSubscribeEmptySlot.OFFLINE, slot)
    }

    @Test
    fun `在线有检索词无命中归无果档`() {
        val slot = RssSubscribeEmptySlotDeriver.derive(
            errorMessage = null,
            offline = false,
            query = "kw",
            listEmpty = true,
        )
        assertEquals(RssSubscribeEmptySlot.QUERY_EMPTY, slot)
    }

    @Test
    fun `在线空检索词归空库档`() {
        val slot = RssSubscribeEmptySlotDeriver.derive(
            errorMessage = null,
            offline = false,
            query = "",
            listEmpty = true,
        )
        assertEquals(RssSubscribeEmptySlot.ALL_EMPTY, slot)
    }

    @Test
    fun `列表非空归内容态且不被离线错误覆盖`() {
        val slot = RssSubscribeEmptySlotDeriver.derive(
            errorMessage = "解析失败",
            offline = true,
            query = "kw",
            listEmpty = false,
        )
        assertEquals(RssSubscribeEmptySlot.CONTENT, slot)
    }

    @Test
    fun `离线且有源出离线提示条`() {
        assertTrue(RssSubscribeEmptySlotDeriver.shouldShowOfflineBanner(offline = true, listEmpty = false))
    }

    @Test
    fun `离线但订阅为空不出提示条仍走整页离线档`() {
        assertFalse(RssSubscribeEmptySlotDeriver.shouldShowOfflineBanner(offline = true, listEmpty = true))
        assertEquals(
            RssSubscribeEmptySlot.OFFLINE,
            RssSubscribeEmptySlotDeriver.derive(errorMessage = null, offline = true, query = "", listEmpty = true),
        )
    }

    @Test
    fun `在线有源不出提示条`() {
        assertFalse(RssSubscribeEmptySlotDeriver.shouldShowOfflineBanner(offline = false, listEmpty = false))
    }
}
