package io.legado.app.ui2.detail

import io.legado.app.ui2.detail.state.DetailAction
import io.legado.app.ui2.detail.state.ReadStatus
import io.legado.app.ui2.detail.state.actionEnabled
import io.legado.app.ui2.detail.state.actionLabel
import io.legado.app.ui2.detail.state.primaryActionFor
import io.legado.app.ui2.detail.state.primaryLabelFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 动作 → 文案 / 可用性纯映射，以及主按钮按状态选动作的全分支校验；不测 UI。 */
class DetailActionTest {

    @Test
    fun `read action label`() {
        assertEquals("开始阅读", actionLabel(DetailAction.Read))
    }

    @Test
    fun `continue action label`() {
        assertEquals("继续阅读", actionLabel(DetailAction.Continue))
    }

    @Test
    fun `add shelf action label`() {
        assertEquals("加入书架", actionLabel(DetailAction.AddShelf))
    }

    @Test
    fun `remove shelf action label`() {
        assertEquals("移出书架", actionLabel(DetailAction.RemoveShelf))
    }

    @Test
    fun `share action label`() {
        assertEquals("分享", actionLabel(DetailAction.Share))
    }

    @Test
    fun `edit meta action label`() {
        assertEquals("编辑信息", actionLabel(DetailAction.EditMeta))
    }

    @Test
    fun `add shelf disabled when already in shelf`() {
        assertFalse(actionEnabled(DetailAction.AddShelf, inShelf = true))
    }

    @Test
    fun `add shelf enabled when not in shelf`() {
        assertTrue(actionEnabled(DetailAction.AddShelf, inShelf = false))
    }

    @Test
    fun `remove shelf enabled when in shelf`() {
        assertTrue(actionEnabled(DetailAction.RemoveShelf, inShelf = true))
    }

    @Test
    fun `remove shelf disabled when not in shelf`() {
        assertFalse(actionEnabled(DetailAction.RemoveShelf, inShelf = false))
    }

    @Test
    fun `share enabled regardless of shelf state`() {
        assertTrue(actionEnabled(DetailAction.Share, inShelf = true))
        assertTrue(actionEnabled(DetailAction.Share, inShelf = false))
    }

    @Test
    fun `edit meta enabled regardless of shelf state`() {
        assertTrue(actionEnabled(DetailAction.EditMeta, inShelf = true))
        assertTrue(actionEnabled(DetailAction.EditMeta, inShelf = false))
    }

    @Test
    fun `primary action for unread is read`() {
        assertEquals(DetailAction.Read, primaryActionFor(ReadStatus.Unread))
    }

    @Test
    fun `primary action for reading is continue`() {
        assertEquals(DetailAction.Continue, primaryActionFor(ReadStatus.Reading))
    }

    @Test
    fun `primary action for finished is continue`() {
        assertEquals(DetailAction.Continue, primaryActionFor(ReadStatus.Finished))
    }

    @Test
    fun `primary label matches primary action label`() {
        assertEquals(actionLabel(primaryActionFor(ReadStatus.Unread)), primaryLabelFor(ReadStatus.Unread))
        assertEquals(actionLabel(primaryActionFor(ReadStatus.Reading)), primaryLabelFor(ReadStatus.Reading))
        assertEquals(actionLabel(primaryActionFor(ReadStatus.Finished)), primaryLabelFor(ReadStatus.Finished))
    }
}
