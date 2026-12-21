package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 页眉 / 页脚读屏描述纯函数单测（离线 JVM，不触 Compose / View / Context）。
 *
 * 覆盖：不可达 null、电量百分比描述、整行空槽 / 全空 / 单槽 / 槽位顺序、图标槽「电量 N%」、
 * 私有标记字符不泄漏、不可达 / 不可解析标记槽落空、超长截断、中英文混排、页眉 / 页脚
 * 便捷入口、清洗与 trim 口径。
 */
class InkChromeA11yTest {

    private fun descOf(value: String?): String = value ?: error("description unexpectedly null")

    private fun specOf(percent: Int): BatteryIconSpec =
        batteryIconSpec(percent) ?: error("battery spec unavailable for $percent")

    // ---- 电量图标描述 ----

    @Test
    fun `不可达规格 null 描述为 null`() {
        assertNull(batteryDescription(null))
    }

    @Test
    fun `72 电量描述为电量 72pct`() {
        assertEquals("电量 72%", batteryDescription(specOf(72)))
    }

    @Test
    fun `0 电量描述为电量 0pct`() {
        assertEquals("电量 0%", batteryDescription(specOf(0)))
    }

    @Test
    fun `100 电量描述为电量 100pct`() {
        assertEquals("电量 100%", batteryDescription(specOf(100)))
    }

    @Test
    fun `越界 150 按夹取后 100 描述`() {
        assertEquals("电量 100%", batteryDescription(specOf(150)))
    }

    @Test
    fun `负百分比不可达 经描述仍为 null`() {
        assertNull(batteryDescription(batteryIconSpec(-1)))
        assertNull(batteryDescription(batteryIconSpec(-50)))
    }

    // ---- 整行描述：空态 / 槽位 ----

    @Test
    fun `整行三槽全空 返回 null`() {
        assertNull(rowDescription(A11Y_REGION_HEADER, "", "", ""))
    }

    @Test
    fun `整行纯空白槽 返回 null`() {
        assertNull(rowDescription(A11Y_REGION_HEADER, "   ", "　", " \t "))
    }

    @Test
    fun `单文本左槽 描述带左槽标签`() {
        val desc = descOf(rowDescription(A11Y_REGION_HEADER, "长夜", "", ""))
        assertEquals("页眉 左：长夜", desc)
    }

    @Test
    fun `中右槽顺序与标签保留`() {
        val desc = descOf(rowDescription(A11Y_REGION_HEADER, "", "第三章", "12:30"))
        assertEquals("页眉 中：第三章 右：12:30", desc)
    }

    @Test
    fun `空槽跳过 只保留有字槽`() {
        val desc = descOf(rowDescription(A11Y_REGION_FOOTER, "页码 12", "", "剩余 30 分钟"))
        assertEquals("页脚 左：页码 12 右：剩余 30 分钟", desc)
    }

    // ---- 图标槽 ----

    @Test
    fun `图标槽单槽描述为电量 72pct`() {
        val iconText = "${BATTERY_ICON_MARKER}72"
        assertEquals("电量 72%", descOf(slotDescription(iconText)))
    }

    @Test
    fun `整行图标槽描述为电量 Npct 且不带标记`() {
        val slots = ChromeSlotTexts(
            headerLeft = "长夜",
            headerMiddle = "",
            headerRight = "${BATTERY_ICON_MARKER}72",
        )
        val desc = descOf(headerDescription(slots))
        assertEquals("页眉 左：长夜 右：电量 72%", desc)
        assertFalse(desc.contains(BATTERY_ICON_MARKER))
    }

    @Test
    fun `不可达标记槽 描述为 null`() {
        assertNull(slotDescription("${BATTERY_ICON_MARKER}-1"))
    }

    @Test
    fun `标记后数字不可解析 描述为 null`() {
        assertNull(slotDescription("${BATTERY_ICON_MARKER}abc"))
        assertNull(slotDescription("$BATTERY_ICON_MARKER"))
    }

    // ---- 文本清洗 / 混排 / 截断 ----

    @Test
    fun `中英文混排文本原样保留`() {
        val desc = descOf(rowDescription(A11Y_REGION_HEADER, "Chapter 3 第三章 长夜", "", ""))
        assertTrue(desc.contains("Chapter 3 第三章 长夜"))
    }

    @Test
    fun `普通文本夹带标记字符 标记被剔除`() {
        val cleaned = sanitizeSlotText("${BATTERY_ICON_MARKER}长夜 ${BATTERY_ICON_MARKER}")
        assertEquals("长夜", cleaned)
    }

    @Test
    fun `槽文本首尾空白 trim 后入描述`() {
        val desc = descOf(slotDescription("  章节名  "))
        assertEquals("章节名", desc)
    }

    @Test
    fun `超长描述按码点截断并收尾省略号`() {
        val longText = "夜".repeat(80)
        val desc = descOf(rowDescription(A11Y_REGION_HEADER, "", longText, ""))
        assertTrue(desc.endsWith("…"))
        val codePoints = desc.codePointCount(0, desc.length)
        assertEquals(A11Y_MAX_DESCRIPTION_LENGTH + 1, codePoints)
        assertTrue(desc.length <= A11Y_MAX_DESCRIPTION_LENGTH + 1)
    }

    @Test
    fun `截断阈值内描述原样返回`() {
        val shortText = "长夜难明"
        val desc = descOf(rowDescription(A11Y_REGION_HEADER, shortText, "", ""))
        assertEquals("页眉 左：长夜难明", desc)
        assertFalse(desc.endsWith("…"))
    }

    // ---- 页眉 / 页脚便捷入口 ----

    @Test
    fun `headerDescription 取页眉三槽`() {
        val slots = ChromeSlotTexts(
            headerLeft = "长夜",
            headerMiddle = "第三章",
            headerRight = "12:30",
        )
        val desc = descOf(headerDescription(slots))
        assertEquals("页眉 左：长夜 中：第三章 右：12:30", desc)
    }

    @Test
    fun `footerDescription 取页脚三槽`() {
        val slots = ChromeSlotTexts(
            footerLeft = "页码 12",
            footerMiddle = "60%",
            footerRight = "剩余 30 分钟",
        )
        val desc = descOf(footerDescription(slots))
        assertEquals("页脚 左：页码 12 中：60% 右：剩余 30 分钟", desc)
    }

    @Test
    fun `页眉页脚全空 便捷入口均为 null`() {
        val slots = ChromeSlotTexts()
        assertNull(headerDescription(slots))
        assertNull(footerDescription(slots))
    }

    @Test
    fun `任意场景描述均不含私有标记字符`() {
        val slots = ChromeSlotTexts(
            headerLeft = "${BATTERY_ICON_MARKER}72",
            headerMiddle = "章节${BATTERY_ICON_MARKER}名",
            headerRight = "${BATTERY_ICON_MARKER}-1",
            footerLeft = "页码",
        )
        val header = headerDescription(slots)
        val footer = footerDescription(slots)
        // 本场景页眉两槽有字、页脚左槽有字，两行描述均非空；非空断言左右对称，
        // 空态场景由既有「页眉页脚全空 便捷入口均为 null」用例覆盖。
        assertNotNull(header)
        assertNotNull(footer)
        assertFalse(requireNotNull(header).contains(BATTERY_ICON_MARKER))
        assertFalse(requireNotNull(footer).contains(BATTERY_ICON_MARKER))
    }
}
