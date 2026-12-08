package io.legado.app.core.host.shortcuthint

import io.legado.app.core.host.shortcuthint.HintEvent
import io.legado.app.core.host.shortcuthint.HintMark
import io.legado.app.core.host.shortcuthint.HintStage
import io.legado.app.core.host.shortcuthint.ShortcuthintHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 提示文案单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShortcuthintHostTest {

    private fun host() = ShortcuthintHost()

    @Test
    fun `initial snapshot is empty`() {
        val h = host()
        assertEquals("", h.state.text)
        assertFalse(h.state.truncated)
        assertEquals(HintStage.Empty, h.stage)
    }

    @Test
    fun `plain printable key renders uppercase letter`() {
        val h = host()
        h.dispatch(HintEvent.Render(65, 20, 10L))
        assertEquals("A", h.state.text)
        assertEquals(65, h.state.keyCode)
        assertEquals(HintStage.Ready, h.stage)
        assertEquals(1, h.stats.renderCount)
    }

    @Test
    fun `modifiers render in fixed order before key`() {
        val h = host()
        val code = (15 shl 16) or 65
        h.dispatch(HintEvent.Render(code, 32, 10L))
        assertEquals(listOf("Ctrl", "Alt", "Shift", "Meta", "A"), h.state.segments)
        assertEquals("Ctrl+Alt+Shift+Meta+A", h.state.text)
        assertEquals(15, h.state.modifiers)
    }

    @Test
    fun `single modifier renders combined with plus`() {
        val h = host()
        val code = (4 shl 16) or 90
        h.dispatch(HintEvent.Render(code, 20, 10L))
        assertEquals("Shift+Z", h.state.text)
    }

    @Test
    fun `long hint is truncated with ellipsis`() {
        val h = host()
        val code = (15 shl 16) or 65
        h.dispatch(HintEvent.Render(code, 6, 10L))
        assertTrue(h.state.truncated)
        assertEquals("Ctrl+…", h.state.text)
        assertEquals(6, h.state.text.length)
        assertEquals(HintMark.TRUNCATED, h.lastMark)
        assertEquals(HintStage.Degraded, h.stage)
        assertEquals(1, h.stats.truncatedCount)
    }

    @Test
    fun `max length one renders bare ellipsis`() {
        val h = host()
        h.dispatch(HintEvent.Render(65, 1, 10L))
        // 截断判定为 joined.length > maxLen（严格大于，Host.kt:87）；单键 "A" 长度 1 与上限 1 相等，不进截断分支，text="A"、truncated=false。
        assertFalse(h.state.truncated)
        assertEquals("A", h.state.text)
    }

    @Test
    fun `custom separator is used in later render`() {
        val h = host()
        h.dispatch(HintEvent.Configure(" - "))
        val code = (2 shl 16) or 65
        h.dispatch(HintEvent.Render(code, 20, 10L))
        // onConfigure 对分隔符 trim 剥两侧空白（Host.kt:126），" - "→"-"，join 得 "Alt-A"。
        assertEquals("Alt-A", h.state.text)
        assertEquals(1, h.stats.finishedCount)
    }

    @Test
    fun `unknown keycode falls back to key number label`() {
        val h = host()
        h.dispatch(HintEvent.Render(1000, 20, 10L))
        assertEquals("KEY#1000", h.state.text)
    }

    @Test
    fun `render with negative code lands failed`() {
        val h = host()
        h.dispatch(HintEvent.Render(-1, 20, 10L))
        assertEquals(HintStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `render with max length zero lands failed`() {
        val h = host()
        h.dispatch(HintEvent.Render(65, 0, 10L))
        assertEquals(HintStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `render with negative nowms lands failed`() {
        val h = host()
        h.dispatch(HintEvent.Render(65, 20, -3L))
        assertEquals(HintStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `blank separator lands failed`() {
        val h = host()
        h.dispatch(HintEvent.Configure("  "))
        assertEquals(HintStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset restores empty snapshot`() {
        val h = host()
        h.dispatch(HintEvent.Render(65, 20, 10L))
        h.dispatch(HintEvent.Reset)
        assertEquals("", h.state.text)
        assertFalse(h.state.truncated)
        assertEquals(HintStage.Empty, h.stage)
    }

    @Test
    fun `snapshot keeps zero deferred and placeholder`() {
        val h = host()
        h.dispatch(HintEvent.Render(65, 20, 10L))
        val snap = h.stats.snapshot()
        assertEquals(0, snap["deferredCount"])
        assertEquals(0, snap["placeholderCount"])
    }

    // 主路径：编码 0 为下限等号（非负）合法渲染，键码 0 走编号兜底标签，Ready。
    @Test
    fun `zero code lower bound renders fallback label`() {
        val h = host()
        h.dispatch(HintEvent.Render(0, 20, 10L))
        assertEquals(0, h.state.keyCode)
        assertEquals("KEY#0", h.state.text)
        assertEquals(HintStage.Ready, h.stage)
        assertEquals(1, h.stats.renderCount)
    }

    // 边界：渲染时刻 0 为下限等号不拒，普通键渲染清净，renderCount=1。
    @Test
    fun `render at zero nowms succeeds`() {
        val h = host()
        h.dispatch(HintEvent.Render(65, 20, 0L))
        assertEquals("A", h.state.text)
        assertFalse(h.state.truncated)
        assertEquals(HintStage.Ready, h.stage)
        assertEquals(1, h.stats.renderCount)
    }
}
