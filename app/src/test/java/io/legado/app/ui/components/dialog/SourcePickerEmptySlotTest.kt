package io.legado.app.ui.components.dialog

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 书源选择弹窗空态档位纯推导断言。
 * 优先级口径：错误 > 离线 > 空候选；有候选归内容态（见 SourcePickerState.emptySlot）。
 */
class SourcePickerEmptySlotTest {

    @Test
    fun `error 态压过离线态`() {
        val state = SourcePickerState(
            query = "kw",
            rows = emptyList(),
            loading = false,
            error = "拉取失败",
            offline = true,
        )
        assertEquals(SourcePickerEmptySlot.ERROR, state.emptySlot)
    }

    @Test
    fun `离线无错无候选归离线档`() {
        val state = SourcePickerState(
            query = "kw",
            rows = emptyList(),
            loading = false,
            error = null,
            offline = true,
        )
        assertEquals(SourcePickerEmptySlot.OFFLINE, state.emptySlot)
    }

    @Test
    fun `在线无候选归空候选档`() {
        val state = SourcePickerState(
            query = "kw",
            rows = emptyList(),
            loading = false,
            error = null,
            offline = false,
        )
        assertEquals(SourcePickerEmptySlot.EMPTY, state.emptySlot)
    }

    @Test
    fun `有候选行归内容态`() {
        val row = SourcePickerRowUi(key = "u", displayName = "源", group = "g")
        val state = SourcePickerState(
            query = "",
            rows = listOf(row),
            loading = false,
            error = null,
            // 内容态用例必须 online：离线优先级高于内容，offline=true 会被 OFFline 档吃掉（旧夹具自撞优先级）。
            offline = false,
        )
        assertEquals(SourcePickerEmptySlot.CONTENT, state.emptySlot)
    }
}
