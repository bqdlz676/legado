package io.legado.app.core.text.layout.thumb

import io.legado.app.core.text.layout.thumb.BandKind.BLANK
import io.legado.app.core.text.layout.thumb.BandKind.BODY
import io.legado.app.core.text.layout.thumb.BandKind.HEADING
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 结构条带单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑥条带高按比例且和为 targetH；⑦余量并入末带；⑧targetH 小于带数合并最小带标 merged；
 * ⑨页结构为空判 empty。
 */
class StructBandsTest {

    // —— ⑥ 条带高按比例且和为 targetH ——

    @Test
    fun `条带高按源高比例分配且总和等于目标高`() {
        val layout = listOf(
            LayoutBlock(HEADING, 100),
            LayoutBlock(BODY, 300),
            LayoutBlock(BLANK, 100),
        )
        val result = StructBands.bands(layout, targetH = 100)
        assertFalse(result.empty)
        assertFalse(result.merged)
        assertEquals(listOf(20, 60, 20), result.bands.map { it.heightPx })
        assertEquals(100, result.bands.sumOf { it.heightPx })
        assertEquals(listOf(HEADING, BODY, BLANK), result.bands.map { it.kind })
    }

    // —— ⑦ 余量并入末带 ——

    @Test
    fun `取整余量整笔并入末带不留白线`() {
        val layout = listOf(
            LayoutBlock(HEADING, 100),
            LayoutBlock(BODY, 100),
            LayoutBlock(BLANK, 100),
        )
        val result = StructBands.bands(layout, targetH = 10)
        // 各带向下取整 3，零头 1 归末带：3 / 3 / 4。
        assertEquals(listOf(3, 3, 4), result.bands.map { it.heightPx })
        assertEquals(10, result.bands.sumOf { it.heightPx })
    }

    // —— ⑧ targetH 小于带数合并最小带标 merged ——

    @Test
    fun `带数多于目标高时吞并最小带并标 merged`() {
        val layout = (1..5).map { LayoutBlock(BODY, 100) }
        val result = StructBands.bands(layout, targetH = 2)
        assertFalse(result.empty)
        assertTrue(result.merged)
        assertEquals(2, result.bands.size)
        assertTrue(result.bands.any { it.merged })
        assertEquals(2, result.bands.sumOf { it.heightPx })
    }

    // —— ⑨ 页结构为空判 empty ——

    @Test
    fun `空结构与非正目标高都判 empty`() {
        val emptyLayout = StructBands.bands(emptyList(), targetH = 100)
        assertTrue(emptyLayout.empty)
        assertTrue(emptyLayout.bands.isEmpty())

        val nonPositiveH = StructBands.bands(listOf(LayoutBlock(BODY, 100)), targetH = 0)
        assertTrue(nonPositiveH.empty)
        assertTrue(nonPositiveH.bands.isEmpty())
    }
}
