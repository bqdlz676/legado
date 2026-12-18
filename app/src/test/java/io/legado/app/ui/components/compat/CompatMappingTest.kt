package io.legado.app.ui.components.compat

import io.legado.app.ui.components.ComponentPalette
import io.legado.app.ui.components.HalfSheetHostSnapshot
import io.legado.app.ui.components.ReaderSnapshot
import io.legado.app.ui.components.isRestoredExactly
import io.legado.app.ui.components.inkslate.contract.InkDerivedColors
import io.legado.app.ui.components.inkslate.contract.InkPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * S-11/S-12 双源收口映射单测（纯 JVM，只用 org.junit + java.*）。
 *
 * 对账口径：旧 [HalfSheetHostSnapshot] → 新 [ReaderSnapshot] 单向映射逐字段断言；
 * §1.3 登记三色 token 由基础 token 明度偏移公式复现；六色取名非零且两两互异；
 * 未知工具名回退墨灰不抛异常。
 */
class CompatMappingTest {

    @Test
    fun `旧快照映射后五字段与新契约签名逐字段一致`() {
        val old = HalfSheetHostSnapshot(
            pageIndex = 3,
            scrollOffset = 240,
            highlightKeys = setOf("seg-a", "seg-b"),
        )

        val mapped: ReaderSnapshot = old.toReaderSnapshot()

        assertEquals(old.pageIndex, mapped.chapterIndex)
        assertEquals(old.scrollOffset, mapped.scrollPosition)
        assertEquals(old.highlightKeys, mapped.selectedSegments)
        // 旧契约无段内偏移与可见性布尔，两项兜底值由新契约口径规定
        assertEquals(0, mapped.segmentOffset)
        assertEquals(false, mapped.underlineVisible)
    }

    @Test
    fun `登记三色 token 与 §1·3 复算值一致且门面直取 token`() {
        // 门面转发值即已登记 token，运行期不再二次偏移
        assertEquals(InkPalette.INK_GRAY.token, InkDerivedColors.inkGray)
        assertEquals(InkPalette.INDIGO.token, InkDerivedColors.indigo)
        assertEquals(InkPalette.GAMBOGE.token, InkDerivedColors.gamboge)

        // §1.3 出处可复现：基础 token 按登记比例走通道公式，结果与正式 token 一致
        assertEquals(
            ComponentPalette.INK_GRAY,
            InkDerivedColors.darken(ComponentPalette.TEXT_TERTIARY, InkDerivedColors.INK_GRAY_DARKEN_RATIO),
        )
        assertEquals(
            ComponentPalette.INDIGO,
            InkDerivedColors.lighten(ComponentPalette.STONE_BLUE, InkDerivedColors.INDIGO_LIGHTEN_RATIO),
        )
        assertEquals(
            ComponentPalette.GAMBOGE,
            InkDerivedColors.lighten(ComponentPalette.BRAND_COPPER, InkDerivedColors.GAMBOGE_LIGHTEN_RATIO),
        )
        // 公式二次调用结果相同，明度偏移可复现
        assertEquals(
            InkDerivedColors.darken(ComponentPalette.TEXT_TERTIARY, InkDerivedColors.INK_GRAY_DARKEN_RATIO),
            InkDerivedColors.darken(ComponentPalette.TEXT_TERTIARY, InkDerivedColors.INK_GRAY_DARKEN_RATIO),
        )
    }

    @Test
    fun `六色工具名均返回非零颜色且两两互异`() {
        // 收口后六色为独立语义 token，花青不再就近复用石青、藤黄不再就近复用古铜，故断言六色两两不同。
        val names = listOf("朱砂", "墨灰", "花青", "藤黄", "暖金", "石青")
        val colors = names.map { InkDerivedColors.derivedInkColor(it) }

        colors.forEach { color -> assertTrue("派生颜色为 0", color != 0) }
        assertEquals("六色色值必须两两唯一", colors.size, colors.toSet().size)
    }

    @Test
    fun `未知工具名回退默认墨灰且不抛异常`() {
        val fallback = InkDerivedColors.derivedInkColor("不存在的色名")
        val gray = InkDerivedColors.derivedInkColor("墨灰")

        assertEquals(gray, fallback)
        assertTrue(fallback != 0)
    }

    @Test
    fun `两份一致旧快照映射后还原判定为真`() {
        val beforeOld = HalfSheetHostSnapshot(
            pageIndex = 3,
            scrollOffset = 240,
            highlightKeys = setOf("seg-a", "seg-b"),
        )
        val afterOld = beforeOld.copy()

        val before = beforeOld.toReaderSnapshot()
        val after = afterOld.toReaderSnapshot()

        assertTrue(isRestoredExactly(before, after))
    }
}
