package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [AudioPort] 契约单测（纯 JVM，零平台依赖）。
 *
 * 用测试内私有内存桩实现接口，钉住播放端口的状态机与参数顺序 / 单位契约；不锁生产实现。
 * 断言分组：正常 5 条 / 边界 5 条 / 单位与参数顺序 5 条。
 */
class AudioPortTest {

    /** 内存桩：状态表 + 起播记录（id, vol, speed）；不接触播放器实例。 */
    private class FakeAudioPort : AudioPort {
        val state = LinkedHashMap<String, PlayState>()
        val plays = mutableListOf<Triple<String, Float, Float>>()

        override fun play(id: String, vol: Float, speed: Float) {
            plays += Triple(id, vol, speed)
            state[id] = PlayState.PLAYING
        }

        override fun stop(id: String) {
            state[id] = PlayState.IDLE
        }

        override fun state(id: String): PlayState = state[id] ?: PlayState.IDLE
    }

    // ---- 正常口径 ----

    @Test
    fun `play transitions state to playing`() {
        val port = FakeAudioPort()
        port.play("track-1", 0.8f, 1f)
        assertEquals(PlayState.PLAYING, port.state("track-1"))
    }

    @Test
    fun `stop transitions state to idle`() {
        val port = FakeAudioPort()
        port.play("track-1", 0.8f, 1f)
        port.stop("track-1")
        assertEquals(PlayState.IDLE, port.state("track-1"))
    }

    @Test
    fun `fresh id state is idle`() {
        val port = FakeAudioPort()
        assertEquals(PlayState.IDLE, port.state("never-played"))
    }

    @Test
    fun `play records id in first argument slot`() {
        val port = FakeAudioPort()
        port.play("track-9", 0.5f, 1.2f)
        assertEquals("track-9", port.plays.last().first)
    }

    @Test
    fun `replay after stop returns to playing`() {
        val port = FakeAudioPort()
        port.play("track-2", 0.7f, 1f)
        port.stop("track-2")
        port.play("track-2", 0.7f, 1f)
        assertEquals(PlayState.PLAYING, port.state("track-2"))
    }

    // ---- 边界口径 ----

    @Test
    fun `stop unknown id does not throw`() {
        val port = FakeAudioPort()
        var threw = false
        try {
            port.stop("ghost")
        } catch (e: Throwable) {
            threw = true
        }
        assertFalse(threw)
    }

    @Test
    fun `state unknown id defaults to idle`() {
        val port = FakeAudioPort()
        assertEquals(PlayState.IDLE, port.state("ghost"))
    }

    @Test
    fun `two ids keep isolated states`() {
        val port = FakeAudioPort()
        port.play("alpha", 0.6f, 1f)
        port.play("beta", 0.6f, 1f)
        port.stop("alpha")
        assertEquals(PlayState.IDLE, port.state("alpha"))
        assertEquals(PlayState.PLAYING, port.state("beta"))
    }

    @Test
    fun `second play appends a new play record`() {
        val port = FakeAudioPort()
        port.play("track-3", 0.5f, 1f)
        port.play("track-3", 0.5f, 1.4f)
        assertEquals(2, port.plays.size)
    }

    @Test
    fun `repeated state query is stable`() {
        val port = FakeAudioPort()
        port.play("track-4", 0.9f, 1f)
        assertEquals(port.state("track-4"), port.state("track-4"))
    }

    // ---- 单位与参数顺序 ----

    @Test
    fun `play argument order is id vol speed`() {
        val port = FakeAudioPort()
        port.play("track-5", 0.4f, 0.8f)
        val (id, vol, speed) = port.plays.last()
        assertEquals("track-5", id)
        assertEquals(0.4f, vol)
        assertEquals(0.8f, speed)
    }

    @Test
    fun `vol stays in 0 to 1 linear range not percent`() {
        val port = FakeAudioPort()
        port.play("track-6", 0.5f, 1f)
        val vol = port.plays.last().second
        // 契约：0f..1f 线性区间；0.5f 不得被折算成 50（百分制）。
        assertTrue(vol in 0f..1f)
        assertEquals(0.5f, vol)
    }

    @Test
    fun `speed is a multiplier with 1f as normal pace`() {
        val port = FakeAudioPort()
        port.play("track-7", 0.6f, 1.5f)
        val speed = port.plays.last().third
        // 契约：倍率口径，1f = 原速；1.5f 表示 1.5 倍速，不是百分比也不是毫秒偏移。
        assertEquals(1.5f, speed)
        assertTrue(speed > 0f)
    }

    @Test
    fun `stop takes id only`() {
        val port = FakeAudioPort()
        port.play("track-8", 0.6f, 1f)
        port.stop("track-8")
        // 契约：停止入参只有曲目标识，不带音量 / 倍率。
        assertEquals(PlayState.IDLE, port.state("track-8"))
    }

    @Test
    fun `state returns a PlayState enum`() {
        val port = FakeAudioPort()
        port.play("track-10", 0.6f, 1f)
        val state = port.state("track-10")
        assertTrue(state is PlayState)
        assertEquals(PlayState.PLAYING, state)
    }
}
