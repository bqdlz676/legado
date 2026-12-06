package io.legado.app.ui2.sourcepage

import io.legado.app.ui2.sourcepage.state.SourceHealthUi
import org.junit.Assert.assertEquals
import org.junit.Test

/** 健康度文案与占比口径：全零归 0、负计数兜 0、占比夹 0..1；纯 JVM 单测。 */
class SourceHealthTest {

    @Test
    fun `text mixes three counters`() {
        val health = SourceHealthUi(ok = 6, failed = 2, unknown = 3)
        assertEquals("正常 6 · 异常 2 · 未测 3", health.text())
    }

    @Test
    fun `all zero percent is zero`() {
        assertEquals(0f, SourceHealthUi(0, 0, 0).healthPercent(), 1e-6f)
    }

    @Test
    fun `all zero text shows zeros`() {
        assertEquals("正常 0 · 异常 0 · 未测 0", SourceHealthUi(0, 0, 0).text())
    }

    @Test
    fun `percent equals ok over total`() {
        val health = SourceHealthUi(ok = 6, failed = 2, unknown = 2)
        assertEquals(0.6f, health.healthPercent(), 1e-6f)
    }

    @Test
    fun `unknown counts into denominator`() {
        val health = SourceHealthUi(ok = 1, failed = 0, unknown = 3)
        assertEquals(0.25f, health.healthPercent(), 1e-6f)
    }

    @Test
    fun `failed counts into denominator`() {
        val health = SourceHealthUi(ok = 1, failed = 3, unknown = 0)
        assertEquals(0.25f, health.healthPercent(), 1e-6f)
    }

    @Test
    fun `all ok gives full percent`() {
        assertEquals(1f, SourceHealthUi(ok = 5, failed = 0, unknown = 0).healthPercent(), 1e-6f)
    }

    @Test
    fun `negative counters total zero gives zero percent`() {
        val health = SourceHealthUi(ok = -3, failed = -2, unknown = -1)
        assertEquals(0f, health.healthPercent(), 1e-6f)
    }

    @Test
    fun `negative ok clamped in text`() {
        val health = SourceHealthUi(ok = -1, failed = 2, unknown = 0)
        assertEquals("正常 0 · 异常 2 · 未测 0", health.text())
    }

    @Test
    fun `percent clamped when ok exceeds total`() {
        val health = SourceHealthUi(ok = 5, failed = -2, unknown = 0)
        assertEquals(1f, health.healthPercent(), 1e-6f)
    }

    @Test
    fun `partial percent half`() {
        val health = SourceHealthUi(ok = 2, failed = 2, unknown = 0)
        assertEquals(0.5f, health.healthPercent(), 1e-6f)
    }

    @Test
    fun `default constructor counters are zero`() {
        val health = SourceHealthUi(0, 0, 0)
        assertEquals(0f, health.healthPercent(), 1e-6f)
        assertEquals("正常 0 · 异常 0 · 未测 0", health.text())
    }
}
