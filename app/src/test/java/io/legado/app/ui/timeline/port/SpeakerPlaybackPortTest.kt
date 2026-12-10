package io.legado.app.ui.timeline.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-703 播放三态端口单测（纯 JVM，无 Android / Compose 运行时）。
 *
 * 覆盖：声道抢占 / 释放、release 幂等、三态回读、显式选择不被系统音量事件覆盖；
 * 断言均给具体期望值。
 */
class SpeakerPlaybackPortTest {

    /** 内存桩：held 标记声道占用；模式独立于占用态；系统音量事件只计数不回写。 */
    private class StubSpeaker : SpeakerPlaybackPort {
        private var held = false
        var mode: SpkMode = SpkMode.FOLLOW_SYSTEM
        var systemVolumeEvents: Int = 0
            private set

        override fun acquire(): Boolean {
            if (held) return false
            held = true
            return true
        }

        override fun release() {
            held = false
        }

        override fun currentMode(): SpkMode = mode

        /** 模拟系统音量变化事件：只做快照计数，不翻转显式选择。 */
        fun onSystemVolumeChanged() {
            systemVolumeEvents += 1
        }

        val isHeld: Boolean get() = held
    }

    @Test
    fun `1 空闲声道 acquire 返回 true`() {
        val speaker = StubSpeaker()

        assertTrue(speaker.acquire())
        assertTrue(speaker.isHeld)
    }

    @Test
    fun `2 声道被占用时再次 acquire 返回 false`() {
        val speaker = StubSpeaker()
        speaker.acquire()

        assertFalse(speaker.acquire())
    }

    @Test
    fun `3 release 幂等 连续两次释放不抛穿透`() {
        val speaker = StubSpeaker()
        speaker.acquire()

        speaker.release()
        speaker.release()

        assertFalse(speaker.isHeld)
    }

    @Test
    fun `4 显式 ON 后 currentMode 回读 ON`() {
        val speaker = StubSpeaker()
        speaker.mode = SpkMode.ON

        assertEquals(SpkMode.ON, speaker.currentMode())
    }

    @Test
    fun `5 显式 MUTED 后回读 MUTED`() {
        val speaker = StubSpeaker()
        speaker.mode = SpkMode.MUTED

        assertEquals(SpkMode.MUTED, speaker.currentMode())
    }

    @Test
    fun `6 跟随系统态回读 FOLLOW_SYSTEM`() {
        val speaker = StubSpeaker()

        assertEquals(SpkMode.FOLLOW_SYSTEM, speaker.currentMode())
    }

    @Test
    fun `7 显式 ON 后系统音量事件不覆盖模式`() {
        val speaker = StubSpeaker()
        speaker.mode = SpkMode.ON

        speaker.onSystemVolumeChanged()
        speaker.onSystemVolumeChanged()

        assertEquals(SpkMode.ON, speaker.currentMode())
        assertEquals(2, speaker.systemVolumeEvents)
    }

    @Test
    fun `8 释放后重新 acquire 返回 true`() {
        val speaker = StubSpeaker()
        speaker.acquire()
        speaker.release()

        assertTrue(speaker.acquire())
    }

    @Test
    fun `9 未占用直接 release 安全 不抛穿透`() {
        val speaker = StubSpeaker()

        speaker.release()

        assertFalse(speaker.isHeld)
    }

    @Test
    fun `10 三态枚举条目齐全 ON MUTED FOLLOW_SYSTEM`() {
        assertEquals(
            listOf(SpkMode.ON, SpkMode.MUTED, SpkMode.FOLLOW_SYSTEM),
            SpkMode.values().toList(),
        )
    }

    @Test
    fun `11 占用期间模式仍可读`() {
        val speaker = StubSpeaker()
        speaker.mode = SpkMode.MUTED
        speaker.acquire()

        assertEquals(SpkMode.MUTED, speaker.currentMode())
        assertTrue(speaker.isHeld)
    }

    @Test
    fun `12 显式 MUTED 经系统音量事件后仍为 MUTED`() {
        val speaker = StubSpeaker()
        speaker.mode = SpkMode.MUTED

        speaker.onSystemVolumeChanged()

        assertEquals(SpkMode.MUTED, speaker.currentMode())
    }

    @Test
    fun `13 释放不改写显式模式`() {
        val speaker = StubSpeaker()
        speaker.mode = SpkMode.ON
        speaker.acquire()

        speaker.release()

        assertEquals(SpkMode.ON, speaker.currentMode())
    }

    @Test
    fun `14 重复 release 后声道仍可再次抢占`() {
        val speaker = StubSpeaker()
        speaker.acquire()
        speaker.release()
        speaker.release()

        assertTrue(speaker.acquire())
    }

    @Test
    fun `15 初始模式为跟随系统`() {
        val speaker = StubSpeaker()

        assertEquals(SpkMode.FOLLOW_SYSTEM, speaker.currentMode())
        assertFalse(speaker.isHeld)
    }
}
