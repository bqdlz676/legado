package io.legado.app.ui2.settingspage

import io.legado.app.ui2.settingspage.state.SettingGroup
import io.legado.app.ui2.settingspage.state.SettingItem
import io.legado.app.ui2.settingspage.state.SettingKind
import io.legado.app.ui2.settingspage.state.SettingsUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 四态构造、headline 兜底文案、canRetry 分派、分组平铺与四种 kind 构造覆盖。
 */
class SettingsStateTest {

    private fun sampleGroups() = listOf(
        SettingGroup(
            id = "g1",
            title = "阅读",
            items = listOf(
                SettingItem("toggle-line", "行距开关", "", SettingKind.Toggle(false)),
                SettingItem("slider-size", "字号", "", SettingKind.Slider(12f, 8f, 20f, 1f)),
                SettingItem("choice-font", "字体", "", SettingKind.Choice(listOf("宋体", "楷体"), 1)),
                SettingItem("plain-hash", "版本", "", SettingKind.Plain("1.0")),
            ),
        ),
    )

    @Test
    fun `loading state carries no groups`() {
        val state: SettingsUiState = SettingsUiState.Loading
        assertTrue(state is SettingsUiState.Loading)
    }

    @Test
    fun `ready state carries groups`() {
        val state = SettingsUiState.Ready(sampleGroups())
        assertEquals(1, state.groups.size)
    }

    @Test
    fun `empty state is bare`() {
        assertTrue(SettingsUiState.Empty is SettingsUiState.Empty)
    }

    @Test
    fun `failed state carries msg`() {
        val state = SettingsUiState.Failed("写入被拒")
        assertEquals("写入被拒", state.msg)
    }

    @Test
    fun `headline loading`() {
        assertEquals("读取设置中…", SettingsUiState.Loading.headline())
    }

    @Test
    fun `headline ready nonempty`() {
        assertEquals("设置", SettingsUiState.Ready(sampleGroups()).headline())
    }

    @Test
    fun `headline ready empty groups falls back`() {
        assertEquals("暂无设置", SettingsUiState.Ready(emptyList()).headline())
    }

    @Test
    fun `headline empty`() {
        assertEquals("无可用设置", SettingsUiState.Empty.headline())
    }

    @Test
    fun `headline failed`() {
        assertEquals("读取失败", SettingsUiState.Failed("断网").headline())
    }

    @Test
    fun `loading cannot retry`() {
        assertFalse(SettingsUiState.Loading.canRetry())
    }

    @Test
    fun `ready cannot retry`() {
        assertFalse(SettingsUiState.Ready(sampleGroups()).canRetry())
    }

    @Test
    fun `empty can retry`() {
        assertTrue(SettingsUiState.Empty.canRetry())
    }

    @Test
    fun `failed can retry`() {
        assertTrue(SettingsUiState.Failed("断网").canRetry())
    }

    @Test
    fun `ready groups flatten to items in order`() {
        val state = SettingsUiState.Ready(sampleGroups())
        val ids = state.groups.flatMap { it.items }.map { it.id }
        assertEquals(
            listOf("toggle-line", "slider-size", "choice-font", "plain-hash"),
            ids,
        )
    }

    @Test
    fun `four kinds construct and expose fields`() {
        val groups = sampleGroups()
        val kinds = groups.flatMap { it.items }.map { it.kind }
        assertTrue(kinds[0] is SettingKind.Toggle)
        assertTrue(kinds[1] is SettingKind.Slider)
        assertTrue(kinds[2] is SettingKind.Choice)
        assertTrue(kinds[3] is SettingKind.Plain)

        val toggle = kinds[0] as SettingKind.Toggle
        val slider = kinds[1] as SettingKind.Slider
        val choice = kinds[2] as SettingKind.Choice
        val plain = kinds[3] as SettingKind.Plain

        assertFalse(toggle.on)
        assertEquals(8f, slider.min, 1e-6f)
        assertEquals(20f, slider.max, 1e-6f)
        assertEquals(1, choice.selected)
        assertEquals("楷体", choice.options[1])
        assertEquals("1.0", plain.value)
    }

    @Test
    fun `empty ready list has no items`() {
        assertTrue(SettingsUiState.Ready(emptyList()).groups.flatMap { it.items }.isEmpty())
    }
}
