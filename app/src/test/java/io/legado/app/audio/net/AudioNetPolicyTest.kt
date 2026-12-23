package io.legado.app.audio.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** [AudioNetPolicy] 弱网分档纯 JVM 验收。 */
class AudioNetPolicyTest {

    @Test
    fun `WiFi 与各蜂窝代际分档正确`() {
        assertEquals(NetTier.WIFI, AudioNetPolicy.tierOf(isWifi = true, CellularClass.TWO_G))
        assertEquals(NetTier.FOUR_G, AudioNetPolicy.tierOf(false, CellularClass.FOUR_G))
        assertEquals(NetTier.THREE_G, AudioNetPolicy.tierOf(false, CellularClass.THREE_G))
        assertEquals(NetTier.TWO_G, AudioNetPolicy.tierOf(false, CellularClass.TWO_G))
        assertEquals(NetTier.UNKNOWN, AudioNetPolicy.tierOf(false, CellularClass.UNKNOWN))
    }

    @Test
    fun `未知传输档落最保守参数`() {
        val unknown = AudioNetPolicy.paramsOf(NetTier.UNKNOWN)
        val twoG = AudioNetPolicy.paramsOf(NetTier.TWO_G)
        assertEquals(twoG.bufferMs, unknown.bufferMs)
        assertEquals(twoG.latencyMs, unknown.latencyMs)
        assertEquals(twoG.maxBitrateKbps, unknown.maxBitrateKbps)
        assertEquals(twoG.retries, unknown.retries)
    }

    @Test
    fun `四档参数互不相同`() {
        val wifi = AudioNetPolicy.paramsOf(NetTier.WIFI)
        val four = AudioNetPolicy.paramsOf(NetTier.FOUR_G)
        val three = AudioNetPolicy.paramsOf(NetTier.THREE_G)
        val two = AudioNetPolicy.paramsOf(NetTier.TWO_G)
        // 只与 wifi 之外的档位比较，避免列表含 wifi 自身时首次迭代自比恒等。
        listOf(four, three, two).forEach {
            assertNotEquals(wifi.maxBitrateKbps, it.maxBitrateKbps)
        }
        assertNotEquals(four.maxBitrateKbps, three.maxBitrateKbps)
        assertNotEquals(three.maxBitrateKbps, two.maxBitrateKbps)
        assertNotEquals(wifi.bufferMs, two.bufferMs)
    }

    @Test
    fun `断网兜底不崩，落保守参数`() {
        val offline = AudioNetPolicy.offlineParams()
        assertEquals(AudioNetPolicy.paramsOf(NetTier.UNKNOWN), offline)
    }

    @Test
    fun `传输类型裁决 WiFi 优先`() {
        assertEquals(NetTier.WIFI, AudioNetPolicy.tierOfTransport(AudioNetPolicy.TRANSPORT_WIFI, false))
        assertEquals(NetTier.UNKNOWN, AudioNetPolicy.tierOfTransport(AudioNetPolicy.TRANSPORT_CELLULAR, false))
    }
}
