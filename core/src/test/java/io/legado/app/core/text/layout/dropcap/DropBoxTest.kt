package io.legado.app.core.text.layout.dropcap

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 下沉占位盒单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单③占位盒与正文重叠判定：半开区间含左 / 上沿，不含右 / 下沿。
 * 夹具字号 20、行高 20、下沉 3 行、占 1 列，盒 (0,0) 宽 20 高 60。
 */
class DropBoxTest {

    private val spec = DropSpec.of(bodySizePx = 20f, sinkLines = 3, columns = 1, lineHeightPx = 20f)
    private val box = DropBox.of(spec, topY = 0f, lineHeightPx = 20f)

    @Test
    fun `盒内点判重叠沿含左与上`() {
        assertTrue(box.overlapsText(10f, 0f))
        assertTrue(box.overlapsText(0f, 10f))
        assertTrue(box.overlapsText(19.9f, 59.9f))
    }

    @Test
    fun `右沿下沿与盒外点不判重叠`() {
        // 改坏：右沿 / 下沿误含，一行被重复避让两次，即红。
        assertFalse(box.overlapsText(20f, 10f))
        assertFalse(box.overlapsText(0f, 60f))
        assertFalse(box.overlapsText(-1f, 10f))
        assertFalse(box.overlapsText(10f, -1f))
    }
}
