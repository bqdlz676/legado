package io.legado.app.ui.sandbox.port

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * FU-703 [SilenceFollowPort] 单测：显式 ON / MUTED 不被系统音量覆盖，跟随系统按音量取态。
 */
class SilenceFollowPortTest {

    private class EchoStub : SilenceFollowPort {
        override fun onSystemVolumeChanged(volume: Int, mode: String): String = mode
    }

    @Test
    fun `显式 ON 在零音量下不被翻成静音`() {
        assertEquals(SilenceFollowPort.MODE_ON, DefaultSilenceFollowPort.onSystemVolumeChanged(0, SilenceFollowPort.MODE_ON))
    }

    @Test
    fun `显式 ON 在高音量下保持 ON`() {
        assertEquals(SilenceFollowPort.MODE_ON, DefaultSilenceFollowPort.onSystemVolumeChanged(15, SilenceFollowPort.MODE_ON))
    }

    @Test
    fun `显式 MUTED 在高音量下不被解除`() {
        assertEquals(SilenceFollowPort.MODE_MUTED, DefaultSilenceFollowPort.onSystemVolumeChanged(15, SilenceFollowPort.MODE_MUTED))
    }

    @Test
    fun `显式 MUTED 在零音量下保持 MUTED`() {
        assertEquals(SilenceFollowPort.MODE_MUTED, DefaultSilenceFollowPort.onSystemVolumeChanged(0, SilenceFollowPort.MODE_MUTED))
    }

    @Test
    fun `跟随系统且音量为 0 落静音`() {
        assertEquals(SilenceFollowPort.MODE_MUTED, DefaultSilenceFollowPort.onSystemVolumeChanged(0, SilenceFollowPort.MODE_FOLLOW_SYSTEM))
    }

    @Test
    fun `跟随系统且音量为 1 保持跟随系统`() {
        assertEquals(SilenceFollowPort.MODE_FOLLOW_SYSTEM, DefaultSilenceFollowPort.onSystemVolumeChanged(1, SilenceFollowPort.MODE_FOLLOW_SYSTEM))
    }

    @Test
    fun `跟随系统且音量为 15 保持跟随系统`() {
        assertEquals(SilenceFollowPort.MODE_FOLLOW_SYSTEM, DefaultSilenceFollowPort.onSystemVolumeChanged(15, SilenceFollowPort.MODE_FOLLOW_SYSTEM))
    }

    @Test
    fun `未知模式字符串在零音量下按静音兜底`() {
        assertEquals(SilenceFollowPort.MODE_MUTED, DefaultSilenceFollowPort.onSystemVolumeChanged(0, "LOUD"))
    }

    @Test
    fun `未知模式字符串在有声音量下按跟随系统兜底`() {
        assertEquals(SilenceFollowPort.MODE_FOLLOW_SYSTEM, DefaultSilenceFollowPort.onSystemVolumeChanged(10, "LOUD"))
    }

    @Test
    fun `负音量按 0 处理落静音`() {
        assertEquals(SilenceFollowPort.MODE_MUTED, DefaultSilenceFollowPort.onSystemVolumeChanged(-3, SilenceFollowPort.MODE_FOLLOW_SYSTEM))
    }

    @Test
    fun `小写 on 不被视为显式 ON`() {
        assertEquals(SilenceFollowPort.MODE_MUTED, DefaultSilenceFollowPort.onSystemVolumeChanged(0, "on"))
    }

    @Test
    fun `端口桩原样透传当前模式`() {
        val stub: SilenceFollowPort = EchoStub()
        assertEquals(SilenceFollowPort.MODE_MUTED, stub.onSystemVolumeChanged(15, SilenceFollowPort.MODE_MUTED))
    }

    @Test
    fun `常量 MODE_ON 等于 ON`() {
        assertEquals("ON", SilenceFollowPort.MODE_ON)
    }

    @Test
    fun `常量 MODE_MUTED 等于 MUTED`() {
        assertEquals("MUTED", SilenceFollowPort.MODE_MUTED)
    }

    @Test
    fun `常量 MODE_FOLLOW_SYSTEM 等于 FOLLOW_SYSTEM`() {
        assertEquals("FOLLOW_SYSTEM", SilenceFollowPort.MODE_FOLLOW_SYSTEM)
    }
}
