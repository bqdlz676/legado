package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 外链打开方式裁决单测（B2）。纯 JVM，无 android 依赖。 */
class InkExternalOpenCoreTest {

    @Test
    fun `http 且有确认宿主 走确认`() {
        assertEquals(InkExternalOpenCore.Mode.Confirm, InkExternalOpenCore.decide("http://a.com/x", true))
    }

    @Test
    fun `https 且有确认宿主 走确认`() {
        assertEquals(
            InkExternalOpenCore.Mode.Confirm,
            InkExternalOpenCore.decide("https://example.org/path?q=1", true),
        )
    }

    @Test
    fun `无确认宿主 降级直跳`() {
        // 确认页不可用 → 壳内自确认（不是直跳）：先确认再跳的能力不允许因宿主缺失而消失
        assertEquals(InkExternalOpenCore.Mode.SelfConfirm, InkExternalOpenCore.decide("https://example.org", false))
    }

    @Test
    fun `空白地址 直接拒`() {
        assertEquals(InkExternalOpenCore.Mode.Blocked, InkExternalOpenCore.decide("   ", true))
        assertEquals(InkExternalOpenCore.Mode.Blocked, InkExternalOpenCore.decide("", false))
    }

    @Test
    fun `非 http scheme 一律拒`() {
        listOf(
            "javascript:alert(1)",
            "file:///etc/passwd",
            "content://media/1",
            "intent:#Intent;action=view;end",
        ).forEach { url ->
            assertEquals(url, InkExternalOpenCore.Mode.Blocked, InkExternalOpenCore.decide(url, true))
        }
    }

    @Test
    fun `大写 scheme 也认`() {
        assertEquals(InkExternalOpenCore.Mode.Confirm, InkExternalOpenCore.decide("HTTPS://A.COM", true))
    }

    @Test
    fun `首尾空白不影响裁决`() {
        assertEquals(InkExternalOpenCore.Mode.Confirm, InkExternalOpenCore.decide("  https://a.com  ", true))
    }

    @Test
    fun `isBrowsable 只放行 http 系列`() {
        assertTrue(InkExternalOpenCore.isBrowsable("http://a"))
        assertTrue(InkExternalOpenCore.isBrowsable("https://a"))
        assertFalse(InkExternalOpenCore.isBrowsable("mailto:a@b.c"))
        assertFalse(InkExternalOpenCore.isBrowsable("tel:123"))
    }
}
