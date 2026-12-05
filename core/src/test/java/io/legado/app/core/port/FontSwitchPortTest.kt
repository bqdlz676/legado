package io.legado.app.core.port

import io.legado.app.core.port.FontSwitchPort.Companion.ALERT_SWITCH_FAILED
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [FontSwitchPort] 契约单测（纯 JVM，零平台依赖）。
 *
 * 用测试内私有内存桩实现接口，钉住切换口径、告警码与标识 / 字段顺序；不锁生产实现。
 * 断言分组：正常 5 条 / 边界 5 条 / 单位与参数顺序 5 条。
 */
class FontSwitchPortTest {

    /** 内存桩：记录当前字体与最近一次切换；可注入下一次切换失败以验证告警口径。 */
    private class FakeFontSwitch : FontSwitchPort {
        var current: FontRef? = null
        var failNext = false
        var lastSwitched: FontRef? = null
        private var lastAlert: String? = null

        override fun currentFont(): FontRef? = current

        override fun switchFont(font: FontRef) {
            lastSwitched = font
            if (failNext) {
                failNext = false
                lastAlert = ALERT_SWITCH_FAILED
                return
            }
            current = font
            lastAlert = null
        }

        override fun alertCode(): String? = lastAlert
    }

    // ---- 正常口径 ----

    @Test
    fun `switch then currentFont returns stored ref`() {
        val port = FakeFontSwitch()
        port.switchFont(FontRef("song", "regular"))
        assertEquals("song", port.currentFont()?.family)
    }

    @Test
    fun `font family roundtrips`() {
        val port = FakeFontSwitch()
        port.switchFont(FontRef("hei", "bold"))
        assertEquals("hei", port.currentFont()?.family)
    }

    @Test
    fun `font variant roundtrips`() {
        val port = FakeFontSwitch()
        port.switchFont(FontRef("kai", "italic"))
        assertEquals("italic", port.currentFont()?.variant)
    }

    @Test
    fun `switch same ref keeps current state`() {
        val port = FakeFontSwitch()
        val ref = FontRef("song", "regular")
        port.switchFont(ref)
        port.switchFont(ref)
        assertEquals(ref, port.currentFont())
    }

    @Test
    fun `later switch overrides earlier ref`() {
        val port = FakeFontSwitch()
        port.switchFont(FontRef("song", "regular"))
        port.switchFont(FontRef("hei", "bold"))
        assertEquals("hei", port.currentFont()?.family)
    }

    // ---- 边界口径 ----

    @Test
    fun `currentFont unset yields null`() {
        val port = FakeFontSwitch()
        assertNull(port.currentFont())
    }

    @Test
    fun `switch blank family converges without throw`() {
        val port = FakeFontSwitch()
        port.switchFont(FontRef("", ""))
        assertNotNull(port.currentFont())
        assertEquals("", port.currentFont()?.family)
    }

    @Test
    fun `failed switch leaves a non blank alert code`() {
        val port = FakeFontSwitch()
        port.failNext = true
        port.switchFont(FontRef("hei", "bold"))
        assertNotNull(port.alertCode())
        assertTrue(port.alertCode()!!.isNotBlank())
    }

    @Test
    fun `failed alert code matches the declared constant`() {
        val port = FakeFontSwitch()
        port.failNext = true
        port.switchFont(FontRef("hei", "bold"))
        assertEquals(ALERT_SWITCH_FAILED, port.alertCode())
    }

    @Test
    fun `healthy switch clears previous failure alert`() {
        val port = FakeFontSwitch()
        port.failNext = true
        port.switchFont(FontRef("hei", "bold"))
        port.switchFont(FontRef("song", "regular"))
        assertNull(port.alertCode())
    }

    // ---- 单位与参数顺序 ----

    @Test
    fun `switchFont argument order is font only`() {
        val port = FakeFontSwitch()
        val ref = FontRef("kai", "regular")
        port.switchFont(ref)
        assertEquals(ref, port.lastSwitched)
    }

    @Test
    fun `FontRef positional order is family then variant`() {
        val ref = FontRef("song", "italic")
        assertEquals("song", ref.family)
        assertEquals("italic", ref.variant)
    }

    @Test
    fun `empty variant denotes no variant requirement`() {
        val ref = FontRef("hei", "")
        assertTrue(ref.variant.isEmpty())
        assertEquals("hei", ref.family)
    }

    @Test
    fun `alert constants are distinct literals`() {
        assertTrue(FontSwitchPort.ALERT_UNRESOLVED.isNotBlank())
        assertTrue(FontSwitchPort.ALERT_SWITCH_FAILED.isNotBlank())
        assertEquals(false, FontSwitchPort.ALERT_UNRESOLVED == FontSwitchPort.ALERT_SWITCH_FAILED)
    }

    @Test
    fun `currentFont returns null before any switch`() {
        val port = FakeFontSwitch()
        assertNull(port.currentFont())
        assertNull(port.alertCode())
    }
}
