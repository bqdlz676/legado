package io.legado.app.ui.sandbox.port

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * FU-704 [SpeakerSnapshotPort] 单测：重启保持、坏数据回落 FOLLOW_SYSTEM、非法模式拒收。
 */
class SpeakerSnapshotPortTest {

    private class RecordingStub : SpeakerSnapshotPort {
        var saved: String? = null
        var restored: String = SpeakerSnapshotPort.MODE_FOLLOW_SYSTEM

        override fun save(mode: String) {
            saved = mode
        }

        override fun restore(): String = restored
    }

    @Test
    fun `未写入快照时回读跟随系统`() {
        val port = MemorySpeakerSnapshotPort()
        assertEquals(SpeakerSnapshotPort.MODE_FOLLOW_SYSTEM, port.restore())
    }

    @Test
    fun `保存 ON 后回读 ON`() {
        val port = MemorySpeakerSnapshotPort()
        port.save(SpeakerSnapshotPort.MODE_ON)
        assertEquals(SpeakerSnapshotPort.MODE_ON, port.restore())
    }

    @Test
    fun `保存 MUTED 后回读 MUTED`() {
        val port = MemorySpeakerSnapshotPort()
        port.save(SpeakerSnapshotPort.MODE_MUTED)
        assertEquals(SpeakerSnapshotPort.MODE_MUTED, port.restore())
    }

    @Test
    fun `保存 FOLLOW_SYSTEM 后回读 FOLLOW_SYSTEM`() {
        val port = MemorySpeakerSnapshotPort()
        port.save(SpeakerSnapshotPort.MODE_FOLLOW_SYSTEM)
        assertEquals(SpeakerSnapshotPort.MODE_FOLLOW_SYSTEM, port.restore())
    }

    @Test
    fun `连续保存以后一次为准覆盖先前模式`() {
        val port = MemorySpeakerSnapshotPort()
        port.save(SpeakerSnapshotPort.MODE_ON)
        port.save(SpeakerSnapshotPort.MODE_MUTED)
        assertEquals(SpeakerSnapshotPort.MODE_MUTED, port.restore())
    }

    @Test
    fun `坏数据种子回落到跟随系统`() {
        val port = MemorySpeakerSnapshotPort(seed = "BOOM")
        assertEquals(SpeakerSnapshotPort.MODE_FOLLOW_SYSTEM, port.restore())
    }

    @Test
    fun `空字符串种子回落到跟随系统`() {
        val port = MemorySpeakerSnapshotPort(seed = "")
        assertEquals(SpeakerSnapshotPort.MODE_FOLLOW_SYSTEM, port.restore())
    }

    @Test
    fun `模拟重启：留存 MUTED 注入新实例后保持 MUTED`() {
        val retained = MemorySpeakerSnapshotPort(seed = SpeakerSnapshotPort.MODE_MUTED).restore()
        val restarted = MemorySpeakerSnapshotPort(seed = retained)
        assertEquals(SpeakerSnapshotPort.MODE_MUTED, restarted.restore())
    }

    @Test
    fun `非法模式保存被拒收不入库`() {
        val port = MemorySpeakerSnapshotPort()
        port.save("LOUD")
        assertEquals(SpeakerSnapshotPort.MODE_FOLLOW_SYSTEM, port.restore())
    }

    @Test
    fun `两次回读结果一致且不被读操作改写`() {
        val port = MemorySpeakerSnapshotPort()
        port.save(SpeakerSnapshotPort.MODE_ON)
        assertEquals(port.restore(), port.restore())
    }

    @Test
    fun `端口桩可记录保存入参并回读预置值`() {
        val stub: SpeakerSnapshotPort = RecordingStub()
        stub.save(SpeakerSnapshotPort.MODE_ON)
        assertEquals(SpeakerSnapshotPort.MODE_ON, stub.saved)
        assertEquals(SpeakerSnapshotPort.MODE_FOLLOW_SYSTEM, stub.restore())
    }

    @Test
    fun `常量默认模式等于 FOLLOW_SYSTEM`() {
        assertEquals("FOLLOW_SYSTEM", SpeakerSnapshotPort.MODE_FOLLOW_SYSTEM)
    }

    @Test
    fun `模拟重启：留存 ON 注入新实例后保持 ON`() {
        val retained = MemorySpeakerSnapshotPort(seed = SpeakerSnapshotPort.MODE_ON).restore()
        val restarted = MemorySpeakerSnapshotPort(seed = retained)
        assertEquals(SpeakerSnapshotPort.MODE_ON, restarted.restore())
    }

    @Test
    fun `小写 on 种子为坏数据回落跟随系统`() {
        val port = MemorySpeakerSnapshotPort(seed = "on")
        assertEquals(SpeakerSnapshotPort.MODE_FOLLOW_SYSTEM, port.restore())
    }

    @Test
    fun `null 种子回落到跟随系统`() {
        val port = MemorySpeakerSnapshotPort(seed = null)
        assertEquals(SpeakerSnapshotPort.MODE_FOLLOW_SYSTEM, port.restore())
    }
}
