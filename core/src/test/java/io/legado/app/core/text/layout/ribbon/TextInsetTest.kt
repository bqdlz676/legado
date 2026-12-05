package io.legado.app.core.text.layout.ribbon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 文字内框单测：内截取切角与燕尾较大者、芯边挤死判 collapsed、竖排改上下方向。纯 JVM 夹具。
 */
class TextInsetTest {

    // ⑦ 内缩取切角宽与燕尾宽中较大者，两端对称。
    @Test
    fun `inset takes the larger of cut and tail`() {
        val cutWins = TextInsetFactory.inset(RibbonSpec.of(28f, 10f, 4f, 200f))
        assertEquals(10f, cutWins.insetPx, 1e-6f)
        assertEquals(cutWins.lead, cutWins.trail, 1e-6f)

        val tailWins = TextInsetFactory.inset(RibbonSpec.of(28f, 4f, 12f, 200f))
        assertEquals(12f, tailWins.insetPx, 1e-6f)
    }

    // ⑧ 内缩后芯边余量 ≤0：判 collapsed。
    @Test
    fun `starved span is collapsed`() {
        val inset = TextInsetFactory.inset(RibbonSpec.of(28f, 28f, 28f, 200f))
        assertTrue(inset.collapsed)
        assertTrue(inset.availableSpanPx <= 0f)
    }

    // ⑨ 竖排：内缩改为上下方向，方向标记翻转，数值不变。
    @Test
    fun `vertical inset swaps to top bottom direction`() {
        val spec = RibbonSpec.of(28f, 6f, 4f, 200f)
        val horizontal = TextInsetFactory.inset(spec, vertical = false)
        val vertical = TextInsetFactory.inset(spec, vertical = true)

        assertFalse(horizontal.vertical)
        assertTrue(vertical.vertical)
        assertEquals(horizontal.insetPx, vertical.insetPx, 1e-6f)
        assertEquals(vertical.lead, vertical.trail, 1e-6f)
    }
}
