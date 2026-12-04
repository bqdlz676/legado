package io.legado.app.core.text.layout.colophon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 印章贴位单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑧印章贴末字右下；⑨越框向内钳标 clamped；⑩与落款重叠向下让位标 shifted。
 * 夹具字身 16、行距 4、印宽 32、比例 0.5。
 */
class SealAnchorTest {

    private val spec = ColophonSpec.of(charSizePx = 16, lineGapPx = 4, topWhitespaceRatio = 0.5, sealSizePx = 32)

    @Test
    fun `印章贴末字右下`() {
        // 改坏：贴位落在末字左上 / 居中，或未取读序最后一格，即红。
        val block = SignatureBlock.layout("松", spec, pageW = 400, pageH = 800)
        val anchor = SealAnchor.anchor(block, spec, pageW = 400, pageH = 800)
        assertFalse(anchor.clamped)
        assertFalse(anchor.shifted)
        assertFalse(anchor.outOfBounds)
        assertEquals(16, anchor.rect.x)
        assertEquals(16, anchor.rect.y)
        assertEquals(32, anchor.rect.sizePx)
    }

    @Test
    fun `越出版框向内钳并标 clamped`() {
        // 改坏：越框不内钳、钳了不标 clamped，或越界事实未记 outOfBounds，即红。
        val narrowSpec = ColophonSpec.of(charSizePx = 16, lineGapPx = 4, topWhitespaceRatio = 0.5, sealSizePx = 16)
        val block = SignatureBlock.layout("松", narrowSpec, pageW = 400, pageH = 800)
        val anchor = SealAnchor.anchor(block, narrowSpec, pageW = 20, pageH = 800)
        assertTrue(anchor.clamped)
        assertTrue(anchor.outOfBounds)
        assertFalse(anchor.shifted)
        assertEquals(4, anchor.rect.x)
        assertTrue(anchor.rect.x + anchor.rect.sizePx <= 20)
    }

    @Test
    fun `与落款重叠向下让位标 shifted`() {
        // 改坏：重叠时压字不放位，或让位不留痕 shifted，即红。
        // 九字双列：右列五字更高，末字在左列底部，印面右下探入右列下沿，触发向下让位。
        val block = SignatureBlock.layout("松风入耳来山水清音", spec, pageW = 400, pageH = 800)
        assertEquals(2, block.columns)
        val anchor = SealAnchor.anchor(block, spec, pageW = 400, pageH = 800)
        assertTrue(anchor.shifted)
        assertFalse(anchor.clamped)
        assertFalse(anchor.outOfBounds)
        assertEquals(block.blockHeightPx, anchor.rect.y)
        assertTrue(anchor.rect.y + anchor.rect.sizePx <= 800)
    }
}
