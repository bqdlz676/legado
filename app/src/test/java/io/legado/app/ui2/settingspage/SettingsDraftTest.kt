package io.legado.app.ui2.settingspage

import io.legado.app.ui2.settingspage.state.SettingGroup
import io.legado.app.ui2.settingspage.state.SettingItem
import io.legado.app.ui2.settingspage.state.SettingKind
import io.legado.app.ui2.settingspage.state.SettingsDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 草稿改动：翻转、滑杆夹取与步进取整、选项越界、脏标记、撤销、changed 输出顺序。
 */
class SettingsDraftTest {

    private fun sampleGroups() = listOf(
        SettingGroup(
            id = "g1",
            title = "阅读",
            items = listOf(
                SettingItem("toggle-line", "行距开关", "行距随章节", SettingKind.Toggle(false)),
                SettingItem("slider-size", "字号", "pt 步进", SettingKind.Slider(12f, 8f, 20f, 1f)),
                SettingItem("choice-font", "字体", "正文字体", SettingKind.Choice(listOf("宋体", "楷体", "仿宋"), 0)),
                SettingItem("plain-hash", "版本", "只读", SettingKind.Plain("1.0")),
            ),
        ),
        SettingGroup(
            id = "g2",
            title = "外观",
            items = listOf(
                SettingItem("toggle-night", "夜间模式", "", SettingKind.Toggle(true)),
            ),
        ),
    )

    private fun draft() = SettingsDraft(sampleGroups())

    @Test
    fun `toggle flips false to true`() {
        val d = draft()
        assertTrue(d.toggle("toggle-line"))
        assertEquals(listOf("toggle-line" to "开"), d.changed())
    }

    @Test
    fun `toggle flips true to false`() {
        val d = draft()
        assertTrue(d.toggle("toggle-night"))
        assertEquals(listOf("toggle-night" to "关"), d.changed())
    }

    @Test
    fun `toggle unknown id returns false`() {
        assertFalse(draft().toggle("nope"))
    }

    @Test
    fun `toggle on plain item returns false`() {
        assertFalse(draft().toggle("plain-hash"))
    }

    @Test
    fun `slider clamps above max`() {
        val d = draft()
        assertTrue(d.setSlider("slider-size", 30f))
        assertEquals(listOf("slider-size" to "20"), d.changed())
    }

    @Test
    fun `slider clamps below min`() {
        val d = draft()
        assertTrue(d.setSlider("slider-size", 0f))
        assertEquals(listOf("slider-size" to "8"), d.changed())
    }

    @Test
    fun `slider rounds to step`() {
        val d = draft()
        assertTrue(d.setSlider("slider-size", 12.6f))
        assertEquals(listOf("slider-size" to "13"), d.changed())
    }

    @Test
    fun `slider unknown id returns false`() {
        assertFalse(draft().setSlider("missing", 5f))
    }

    @Test
    fun `choice accepts valid index`() {
        val d = draft()
        assertTrue(d.choose("choice-font", 2))
        assertEquals(listOf("choice-font" to "仿宋"), d.changed())
    }

    @Test
    fun `choice rejects index too high`() {
        assertFalse(draft().choose("choice-font", 3))
    }

    @Test
    fun `choice rejects index too low`() {
        assertFalse(draft().choose("choice-font", -1))
    }

    @Test
    fun `choice unknown id returns false`() {
        assertFalse(draft().choose("missing", 0))
    }

    @Test
    fun `not dirty on origin`() {
        assertFalse(draft().isDirty())
    }

    @Test
    fun `dirty after toggle`() {
        val d = draft()
        d.toggle("toggle-line")
        assertTrue(d.isDirty())
    }

    @Test
    fun `revert clears dirty`() {
        val d = draft()
        d.toggle("toggle-line")
        d.choose("choice-font", 1)
        d.revert()
        assertFalse(d.isDirty())
        assertTrue(d.changed().isEmpty())
    }

    @Test
    fun `changed outputs pairs in origin order`() {
        val d = draft()
        d.toggle("toggle-line")
        d.choose("choice-font", 2)
        assertEquals(
            listOf("toggle-line" to "开", "choice-font" to "仿宋"),
            d.changed(),
        )
    }

    @Test
    fun `plain never appears in changed`() {
        val d = draft()
        d.toggle("toggle-line")
        assertFalse(d.changed().any { it.first == "plain-hash" })
    }

    @Test
    fun `choosing same index as origin does not mark dirty`() {
        val d = draft()
        d.choose("choice-font", 0)
        assertFalse(d.isDirty())
        assertTrue(d.changed().isEmpty())
    }
}
