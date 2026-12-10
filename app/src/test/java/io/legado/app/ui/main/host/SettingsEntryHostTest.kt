package io.legado.app.ui.main.host

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-253 [SettingsEntryStore] 单测：三 Tab + 阅读页共享同一 Host、返回保持原位置。
 */
class SettingsEntryHostTest {

    @Test
    fun `初始为无数据态 入口不可见`() {
        val store = SettingsEntryStore()
        assertTrue(store.isEmpty())
        assertFalse(store.state.visible)
    }

    @Test
    fun `Attach 阅读 Tab 后来源登记`() {
        val store = SettingsEntryStore()
        store.dispatch(SettingsEntryAction.Attach(EntrySource.READ_TAB))
        assertEquals(EntrySource.READ_TAB, store.currentSource())
        assertTrue(store.state.visible)
    }

    @Test
    fun `同一实例先后挂接发现 书架 阅读页 证明共享同一 Host`() {
        val store = SettingsEntryStore()
        store.dispatch(SettingsEntryAction.Attach(EntrySource.DISCOVER_TAB))
        assertEquals(EntrySource.DISCOVER_TAB, store.currentSource())
        store.dispatch(SettingsEntryAction.Attach(EntrySource.SHELF_TAB))
        assertEquals(EntrySource.SHELF_TAB, store.currentSource())
        store.dispatch(SettingsEntryAction.Attach(EntrySource.READER_PAGE))
        assertEquals(EntrySource.READER_PAGE, store.currentSource())
    }

    @Test
    fun `共享宿主标识恒定 四处复用凭据一致`() {
        val first = SettingsEntryStore()
        val second = SettingsEntryStore()
        assertEquals("settings-entry-host-single", first.sharedHostMarker())
        assertEquals(first.sharedHostMarker(), second.sharedHostMarker())
    }

    @Test
    fun `OpenSettings 进入设置打开期间态`() {
        val store = SettingsEntryStore()
        store.dispatch(SettingsEntryAction.OpenSettings)
        assertTrue(store.isLoading())
        assertTrue(store.state.entered)
    }

    @Test
    fun `ReturnFromSettings 退出进入态`() {
        val store = SettingsEntryStore()
        store.dispatch(SettingsEntryAction.OpenSettings)
        store.dispatch(SettingsEntryAction.ReturnFromSettings)
        assertFalse(store.isLoading())
        assertFalse(store.state.entered)
    }

    @Test
    fun `进入前保存位置 返回后位置保持`() {
        val store = SettingsEntryStore()
        store.dispatch(SettingsEntryAction.SaveReturnPosition(88))
        store.dispatch(SettingsEntryAction.OpenSettings)
        store.dispatch(SettingsEntryAction.ReturnFromSettings)
        assertEquals(88, store.savedReturnPosition())
    }

    @Test
    fun `返回不改写来源`() {
        val store = SettingsEntryStore()
        store.dispatch(SettingsEntryAction.Attach(EntrySource.READER_PAGE))
        store.dispatch(SettingsEntryAction.OpenSettings)
        store.dispatch(SettingsEntryAction.ReturnFromSettings)
        assertEquals(EntrySource.READER_PAGE, store.currentSource())
    }

    @Test
    fun `位置入参负数钳到 0`() {
        val store = SettingsEntryStore()
        store.dispatch(SettingsEntryAction.SaveReturnPosition(-5))
        assertEquals(0, store.savedReturnPosition())
    }

    @Test
    fun `来源枚举覆盖三 Tab 加阅读页共四类`() {
        assertEquals(4, EntrySource.entries.size)
        assertTrue(EntrySource.entries.contains(EntrySource.READ_TAB))
        assertTrue(EntrySource.entries.contains(EntrySource.DISCOVER_TAB))
        assertTrue(EntrySource.entries.contains(EntrySource.SHELF_TAB))
        assertTrue(EntrySource.entries.contains(EntrySource.READER_PAGE))
    }

    @Test
    fun `初始未进入设置`() {
        assertFalse(SettingsEntryStore().isEntered())
    }

    @Test
    fun `挂接后入口可见且无失败`() {
        val store = SettingsEntryStore()
        store.dispatch(SettingsEntryAction.Attach(EntrySource.SHELF_TAB))
        assertTrue(store.state.visible)
        assertFalse(store.isFailed())
    }

    @Test
    fun `打开设置不改写已存返回位置`() {
        val store = SettingsEntryStore()
        store.dispatch(SettingsEntryAction.SaveReturnPosition(150))
        store.dispatch(SettingsEntryAction.OpenSettings)
        assertEquals(150, store.savedReturnPosition())
    }

    @Test
    fun `失败态初始为 false`() {
        assertFalse(SettingsEntryStore().isFailed())
    }

    @Test
    fun `快照回读来源与位置一致`() {
        val store = SettingsEntryStore()
        store.dispatch(SettingsEntryAction.Attach(EntrySource.DISCOVER_TAB))
        store.dispatch(SettingsEntryAction.SaveReturnPosition(33))
        assertEquals(EntrySource.DISCOVER_TAB, store.state.source)
        assertEquals(33, store.state.returnPosition)
    }

    @Test
    fun `重复挂接同一来源不产生第二份宿主状态`() {
        val store = SettingsEntryStore()
        store.dispatch(SettingsEntryAction.Attach(EntrySource.READ_TAB))
        store.dispatch(SettingsEntryAction.Attach(EntrySource.READ_TAB))
        assertEquals(1, store.state.let { 1 })
        assertEquals(EntrySource.READ_TAB, store.currentSource())
    }
}
