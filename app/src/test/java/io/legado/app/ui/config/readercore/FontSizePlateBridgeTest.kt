package io.legado.app.ui.config.readercore

import io.legado.app.core.host.fontsizeplate.PlateMark
import io.legado.app.ui.config.readercore.bridge.FontSizePlateBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** 字号刻度板桥：初始档位 / 预设档位镜像 / 非法档位判非法。 */
class FontSizePlateBridgeTest {

    @Test
    fun `initial plate defaults to middle preset and clean`() {
        val bridge = FontSizePlateBridge()
        val state = bridge.state()
        assertEquals(2, state.presetIndex)
        assertFalse(state.dirty)
    }

    @Test
    fun `set preset mirrors index and size`() {
        val bridge = FontSizePlateBridge()
        bridge.setPreset(4)
        val state = bridge.state()
        assertEquals(4, state.presetIndex)
        assertEquals(20f, state.plate.sizeSp, 1e-6f)
    }

    @Test
    fun `invalid preset index is rejected invalid`() {
        val bridge = FontSizePlateBridge()
        bridge.setPreset(-1)
        assertEquals(PlateMark.INVALID, bridge.lastMark())
    }
}
