package io.legado.app.core.compute.card

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [CardPlates] 版式丈量单测：空三段、正文多行、三段并存的带高与顶边坐标逐条钉死；
 * 纯 JVM，只用 org.junit，不引 kotlin.test。
 */
class CardPlateTest {

    @Test
    fun `empty text yields zero bands and padding-only tops`() {
        // 红点：空文本被算出正的带高或把正文顶边挤出留白，本断言红。
        val plate = CardPlates.measure(widthPx = 300, heightPx = 400, paddingPx = 24, 0, 0, 0)
        assertEquals(0, plate.titleBand.lineCount)
        assertEquals(0, plate.bodyBand.heightPx)
        assertEquals(0, plate.footerBand.heightPx)
        assertEquals(24, plate.bodyTopPx)
        assertEquals(24, plate.footerTopPx)
        assertEquals(252, plate.innerWidthPx)
    }

    @Test
    fun `body lines multiply body line height`() {
        // 红点：正文三行未按 BODY_LINE_PX 计高，或出处顶边未加段间距，本断言红。
        val plate = CardPlates.measure(300, 400, 24, 0, 3, 0)
        assertEquals(3, plate.bodyBand.lineCount)
        assertEquals(3 * CardPlates.BODY_LINE_PX, plate.bodyBand.heightPx)
        assertEquals(24, plate.bodyTopPx)
        assertEquals(24 + 3 * CardPlates.BODY_LINE_PX + CardPlates.SECTION_GAP_PX, plate.footerTopPx)
    }

    @Test
    fun `three bands stack with gaps between non-empty bands`() {
        // 红点：书名 / 正文 / 出处三段顶边错位，或段间距漏加，本断言红。
        val plate = CardPlates.measure(300, 400, 24, 1, 2, 1)
        assertEquals(24 + CardPlates.TITLE_LINE_PX + CardPlates.SECTION_GAP_PX, plate.bodyTopPx)
        val expectedFooterTop = plate.bodyTopPx + 2 * CardPlates.BODY_LINE_PX + CardPlates.SECTION_GAP_PX
        assertEquals(expectedFooterTop, plate.footerTopPx)
        assertEquals(CardPlates.FOOTER_LINE_PX, plate.footerBand.heightPx)
        assertEquals(plate.footerTopPx - 24 + CardPlates.FOOTER_LINE_PX, plate.contentHeightPx)
    }
}
