package io.legado.app.ui.book.read.host

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-110 [PageModeStore] 纯 JVM 单测：三态兜底、字符偏移保留、失败回退与副作用登记。
 * 断言全部给具体期望值；不依赖 View / Android 运行时。
 */
class PageModeHostTest {

    @Test
    fun `初始为无数据态 双侧页数为0 无失败原因`() {
        val store = PageModeStore()

        assertTrue(store.state.isNoData)
        assertEquals(0, store.state.verticalPageCount)
        assertEquals(0, store.state.horizontalPageCount)
        assertEquals(null, store.state.error)
    }

    @Test
    fun `bookOpened 后落地已载态 两种模式页数保留`() {
        val store = PageModeStore()

        store.bookOpened(verticalPages = 12, horizontalPages = 7)

        assertFalse(store.state.isNoData)
        assertFalse(store.state.isFailure)
        assertEquals(12, store.state.verticalPageCount)
        assertEquals(7, store.state.horizontalPageCount)
    }

    @Test
    fun `switchMode 进入加载态 字符偏移在换算期间保留`() {
        val store = PageModeStore()
        store.bookOpened(12, 7)
        store.onConvertSuccess(offset = 350L, 12, 7)

        store.switchMode(Mode.Horizontal)

        assertTrue(store.converting)
        assertEquals(350L, store.charOffset)
        assertEquals(Mode.Horizontal, store.state.mode)
    }

    @Test
    fun `Switch 动作分发后目标模式被登记为请求副作用`() {
        val requested = mutableListOf<Mode>()
        val store = PageModeStore(onSwitchRequested = { requested += it })
        store.bookOpened(12, 7)

        store.dispatch(PageModeAction.Switch(Mode.Horizontal))

        assertEquals(listOf(Mode.Horizontal), requested)
    }

    @Test
    fun `换算成功后落地新页数 字符偏移更新为换算结果`() {
        val store = PageModeStore()
        store.bookOpened(12, 7)
        store.switchMode(Mode.Horizontal)

        store.onConvertSuccess(offset = 428L, verticalPages = 12, horizontalPages = 9)

        assertFalse(store.converting)
        assertEquals(428L, store.charOffset)
        assertEquals(9, store.state.horizontalPageCount)
        assertEquals(null, store.state.error)
    }

    @Test
    fun `换算失败回退章节开头 字符偏移归零`() {
        val store = PageModeStore()
        store.bookOpened(12, 7)
        store.onConvertSuccess(815L, 12, 7)

        store.onConvertFailure("章节边界缺失")

        assertEquals(0L, store.charOffset)
        assertTrue(store.state.isFailure)
    }

    @Test
    fun `失败态携带明确原因 空白原因兜底为固定文案`() {
        val store = PageModeStore()

        store.onConvertFailure("")

        assertEquals("位置换算失败", store.state.error)
    }

    @Test
    fun `失败后再次换算成功恢复已载态`() {
        val store = PageModeStore()
        store.bookOpened(12, 7)
        store.onConvertFailure("章节边界缺失")
        assertTrue(store.state.isFailure)

        store.onConvertSuccess(1024L, 12, 8)

        assertFalse(store.state.isFailure)
        assertEquals(1024L, store.charOffset)
        assertEquals(8, store.state.horizontalPageCount)
    }

    @Test
    fun `纵向切横向再切纵向 加载中字符偏移不被清空`() {
        val store = PageModeStore()
        store.bookOpened(12, 7)
        store.onConvertSuccess(260L, 12, 7)

        store.switchMode(Mode.Horizontal)
        store.switchMode(Mode.Vertical)

        assertEquals(260L, store.charOffset)
        assertTrue(store.converting)
    }

    @Test
    fun `失败 toast 副作用被登记并带上具体原因`() {
        val toasts = mutableListOf<String>()
        val store = PageModeStore(onFailureToast = { toasts += it })

        store.onConvertFailure("无章节起止偏移")

        assertEquals(listOf("无章节起止偏移"), toasts)
    }

    @Test
    fun `无数据态发起切换仍登记请求 且保持禁用语义`() {
        val requested = mutableListOf<Mode>()
        val store = PageModeStore(onSwitchRequested = { requested += it })

        store.switchMode(Mode.Vertical)

        assertEquals(listOf(Mode.Vertical), requested)
        assertTrue(store.state.isNoData)
    }

    @Test
    fun `失败态重试重新登记当前模式换算请求`() {
        val requested = mutableListOf<Mode>()
        val store = PageModeStore(onSwitchRequested = { requested += it })
        store.bookOpened(12, 7)
        store.onConvertFailure("章节边界缺失")

        store.retryConvert()

        assertTrue(store.converting)
        assertEquals(listOf(Mode.Vertical), requested)
    }

    @Test
    fun `非失败态重试不发起重复换算请求`() {
        val requested = mutableListOf<Mode>()
        val store = PageModeStore(onSwitchRequested = { requested += it })
        store.bookOpened(12, 7)

        store.retryConvert()

        assertEquals(emptyList<Mode>(), requested)
        assertFalse(store.converting)
    }

    @Test
    fun `负数页数按0兜底 不崩溃不入负`() {
        val store = PageModeStore()

        store.bookOpened(verticalPages = -3, horizontalPages = -9)

        assertEquals(0, store.state.verticalPageCount)
        assertEquals(0, store.state.horizontalPageCount)
    }

    @Test
    fun `State 为不可变 data class copy 不改写原对象`() {
        val original = PageModeState(Mode.Vertical, 12, 7, null)
        val copied = original.copy(mode = Mode.Horizontal, error = "e")

        assertEquals(Mode.Vertical, original.mode)
        assertEquals(null, original.error)
        assertEquals(Mode.Horizontal, copied.mode)
        assertEquals("e", copied.error)
    }
}
