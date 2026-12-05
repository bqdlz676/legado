package io.legado.app.ui.main.view

import io.legado.app.ui.main.host.EntrySource
import io.legado.app.ui.main.host.SettingsEntryState
import io.legado.app.ui.main.host.SettingsEntryStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-253 [SettingsEntryVisualPlan] 单测：三 Tab + 阅读页共用同一入口件、
 * 来源标签、返回位置保持、失败置灰与共享凭据。断言均给具体期望值。
 */
class SettingsEntryViewTest {

    private fun state(
        visible: Boolean = false,
        source: EntrySource = EntrySource.READ_TAB,
        returnPosition: Int = 0,
        entered: Boolean = false,
        error: String? = null,
    ): SettingsEntryState = SettingsEntryState(
        visible = visible,
        source = source,
        returnPosition = returnPosition,
        entered = entered,
        error = error,
    )

    @Test
    fun `初始方案不可见`() {
        val plan = SettingsEntryVisualPlan.plan(state())
        assertFalse(plan.visible)
        assertFalse(SettingsEntryVisualPlan.clickable(plan))
    }

    @Test
    fun `挂接后可见`() {
        val plan = SettingsEntryVisualPlan.plan(state(visible = true))
        assertTrue(plan.visible)
        assertTrue(SettingsEntryVisualPlan.clickable(plan))
    }

    @Test
    fun `阅读 Tab 来源标签`() {
        assertEquals("阅读 Tab", SettingsEntryVisualPlan.sourceLabel(EntrySource.READ_TAB))
    }

    @Test
    fun `四类来源标签齐全且互不相同`() {
        val labels = EntrySource.entries.map { SettingsEntryVisualPlan.sourceLabel(it) }
        assertEquals(4, labels.size)
        assertEquals(4, labels.toSet().size)
        assertTrue(labels.contains("发现 Tab"))
        assertTrue(labels.contains("书架 Tab"))
        assertTrue(labels.contains("阅读页"))
    }

    @Test
    fun `进入态标记透传`() {
        assertTrue(SettingsEntryVisualPlan.plan(state(visible = true, entered = true)).entered)
        assertFalse(SettingsEntryVisualPlan.plan(state(visible = true)).entered)
    }

    @Test
    fun `返回位置随方案回读`() {
        val plan = SettingsEntryVisualPlan.plan(state(visible = true, returnPosition = 88))
        assertEquals(88, plan.returnPosition)
        assertEquals(88, SettingsEntryVisualPlan.savedReturnPosition(state(returnPosition = 88)))
    }

    @Test
    fun `打开设置不改写已存返回位置`() {
        val host = state(visible = true, returnPosition = 150, entered = true)
        assertEquals(150, SettingsEntryVisualPlan.plan(host).returnPosition)
    }

    @Test
    fun `失败态入口置灰不可点`() {
        val plan = SettingsEntryVisualPlan.plan(
            state(visible = true, error = "入口来源非法"),
        )
        assertTrue(plan.disabled)
        assertFalse(SettingsEntryVisualPlan.clickable(plan))
        assertEquals("入口来源非法", plan.errorMessage)
    }

    @Test
    fun `共享宿主标识与 host 标记一致`() {
        assertEquals(SettingsEntryStore().sharedHostMarker(), SettingsEntryVisualPlan.hostMarker())
        assertEquals("settings-entry-host-single", SettingsEntryVisualPlan.SHARED_HOST_MARKER)
    }

    @Test
    fun `四来源复用同一标识 不各写一份`() {
        EntrySource.entries.forEach { source ->
            val plan = SettingsEntryVisualPlan.plan(state(visible = true, source = source))
            assertEquals(SettingsEntryVisualPlan.SHARED_HOST_MARKER, SettingsEntryVisualPlan.hostMarker())
            assertEquals(source, plan.source)
        }
    }

    @Test
    fun `可见且无错误时入口可点`() {
        assertTrue(SettingsEntryVisualPlan.clickable(SettingsEntryVisualPlan.plan(state(visible = true))))
    }

    @Test
    fun `不可见时入口不可点`() {
        assertFalse(SettingsEntryVisualPlan.clickable(SettingsEntryVisualPlan.plan(state(visible = false))))
    }

    @Test
    fun `错误原因透传 空白失败不落文案`() {
        assertEquals("设置页不可用", SettingsEntryVisualPlan.plan(state(error = "设置页不可用")).errorMessage)
        assertTrue(SettingsEntryVisualPlan.plan(state()).errorMessage == null)
    }

    @Test
    fun `同状态两次方案相等 纯函数确定性`() {
        val host = state(visible = true, source = EntrySource.READER_PAGE, returnPosition = 33)
        assertEquals(SettingsEntryVisualPlan.plan(host), SettingsEntryVisualPlan.plan(host))
    }

    @Test
    fun `位置负数钳到 0`() {
        assertEquals(0, SettingsEntryVisualPlan.savedReturnPosition(state(returnPosition = -5)))
    }
}
