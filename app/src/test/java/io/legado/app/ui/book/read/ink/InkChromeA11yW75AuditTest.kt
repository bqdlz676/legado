package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * W75 无障碍纵深审计单测（离线 JVM，不触 Compose / View / Context）。
 *
 * 对照主桶现有函数签名（见 `InkChromeA11y.kt`）：
 *  - `internal slotDescription(text: String): String?`
 *  - `rowDescription(regionLabel, left, middle, right): String?`
 *  - `headerDescription(slots: ChromeSlotTexts): String?`
 *  - `footerDescription(slots: ChromeSlotTexts): String?`
 *  - `internal sanitizeSlotText(text: String): String`
 *  - `internal truncateDescription(description: String): String`
 *
 * 覆盖：六槽有/空态、装饰空槽、视觉顺序（左→中→右）、私有标记不泄漏。
 * 修复点：标记二（STX）不可解析槽落空且不泄漏控制字符；清洗同时剔除 SOH / STX。
 *
 * 与 `InkChromeA11yTest.kt` 的分工：电量百分比描述（null / 72 / 0 / 100 / 夹取 / 负电量）、
 * 标记一不可解析落空、超长截断与阈值内原样返回等口径已由主桶 A11yTest 承担，本文件不再
 * 重复登记；本文件只保留 W75 新增的六槽纵深、标记二 / STX 口径用例。
 */
class InkChromeA11yW75AuditTest {

    private fun descOf(value: String?): String = value ?: error("description unexpectedly null")

    // ---- A. 六槽有内容 / 空内容 ----

    @Test
    fun `页眉左书名槽有内容带左槽标签`() {
        val slots = ChromeSlotTexts(headerLeft = "红楼梦")
        assertEquals("页眉 左：红楼梦", descOf(headerDescription(slots)))
    }

    @Test
    fun `页眉左空白槽描述为 null`() {
        val slots = ChromeSlotTexts(headerLeft = "   ")
        assertNull(headerDescription(slots))
    }

    @Test
    fun `页眉中章节槽有内容左槽为空只出中槽`() {
        val slots = ChromeSlotTexts(headerMiddle = "第三章")
        assertEquals("页眉 中：第三章", descOf(headerDescription(slots)))
    }

    @Test
    fun `页眉右槽时间排在中槽之后`() {
        val slots = ChromeSlotTexts(headerLeft = "红楼梦", headerMiddle = "第三章", headerRight = "14:30")
        assertEquals(
            "页眉 左：红楼梦 中：第三章 右：14:30",
            descOf(headerDescription(slots)),
        )
    }

    @Test
    fun `页脚左页码槽带左槽标签`() {
        val slots = ChromeSlotTexts(footerLeft = "页码 12")
        assertEquals("页脚 左：页码 12", descOf(footerDescription(slots)))
    }

    @Test
    fun `页脚中进度槽带中槽标签`() {
        val slots = ChromeSlotTexts(footerMiddle = "60%")
        assertEquals("页脚 中：60%", descOf(footerDescription(slots)))
    }

    @Test
    fun `页脚右剩余时长槽带右槽标签`() {
        val slots = ChromeSlotTexts(footerRight = "剩 30 分钟")
        assertEquals("页脚 右：剩 30 分钟", descOf(footerDescription(slots)))
    }

    // ---- C. 装饰空槽不产节点 ----

    @Test
    fun `空串槽描述归一 null`() {
        assertNull(slotDescription(""))
    }

    @Test
    fun `纯空白槽描述归一 null`() {
        assertNull(slotDescription("   "))
        assertNull(slotDescription("　 \t "))
    }

    @Test
    fun `空白占位槽不进整行描述`() {
        val desc = rowDescription(A11Y_REGION_FOOTER, "   ", "", "")
        assertNull(desc)
    }

    // ---- D. 朗读顺序 = 视觉顺序（左→中→右）----

    // W75 独有边界：rowDescription 三槽全填时的左→中→右顺序；主桶 A11yTest 的三槽全填
    // 用例走 headerDescription 入口（「headerDescription 取页眉三槽」），本用例守整行入口，不重复。
    @Test
    fun `整行描述顺序为左中右`() {
        val desc = descOf(rowDescription(A11Y_REGION_HEADER, "长夜", "第三章", "12:30"))
        assertEquals("页眉 左：长夜 中：第三章 右：12:30", desc)
    }

    @Test
    fun `空槽剔除后保持左中右相对顺序`() {
        val desc = descOf(rowDescription(A11Y_REGION_FOOTER, "", "60%", ""))
        assertEquals("页脚 中：60%", desc)
    }

    @Test
    fun `页眉页脚入口顺序与整行口径一致`() {
        val header = descOf(headerDescription(
            ChromeSlotTexts(headerLeft = "长夜", headerMiddle = "第三章", headerRight = "12:30"),
        ))
        val footer = descOf(footerDescription(
            ChromeSlotTexts(footerLeft = "页码 12", footerMiddle = "60%", footerRight = "剩 30 分钟"),
        ))
        assertEquals("页眉 左：长夜 中：第三章 右：12:30", header)
        assertEquals("页脚 左：页码 12 中：60% 右：剩 30 分钟", footer)
    }

    // ---- E. 私有标记不泄漏 ----

    @Test
    fun `标记二不可解析槽落空且不泄漏控制字符`() {
        // 修复点：STX 槽规格不可解析时必须落空，不把 STX / 残迹泄给读屏。
        assertNull(slotDescription("${BATTERY_NUMBER_MARKER}abc"))
        assertNull(slotDescription("$BATTERY_NUMBER_MARKER"))
    }

    @Test
    fun `清洗同时剔除标记一与标记二字符`() {
        // 修复点：sanitizeSlotText 同时过滤 SOH / STX。
        val cleaned = sanitizeSlotText(
            "${BATTERY_ICON_MARKER}长夜 ${BATTERY_NUMBER_MARKER}片段",
        )
        assertEquals("长夜 片段", cleaned)
        assertFalse(cleaned.contains(BATTERY_ICON_MARKER))
        assertFalse(cleaned.contains(BATTERY_NUMBER_MARKER))
    }

    // W75 独有边界：标记二（STX）可解析槽口径；主桶 A11yTest:90 守的是标记一图标槽，
    // 标记二可解析路径仅此处登记，保留不删。
    @Test
    fun `标记二可解析图标槽描述为电量 Npct`() {
        val iconText = "${BATTERY_NUMBER_MARKER}72"
        assertEquals("电量 72%", descOf(slotDescription(iconText)))
    }

    @Test
    fun `任意场景描述均不含私有标记字符`() {
        val slots = ChromeSlotTexts(
            headerLeft = "${BATTERY_ICON_MARKER}72",
            headerMiddle = "章节${BATTERY_NUMBER_MARKER}名",
            headerRight = "${BATTERY_ICON_MARKER}-1",
            footerLeft = "页码",
        )
        val header = descOf(headerDescription(slots))
        val footer = descOf(footerDescription(slots))
        assertFalse(header.contains(BATTERY_ICON_MARKER))
        assertFalse(header.contains(BATTERY_NUMBER_MARKER))
        assertFalse(footer.contains(BATTERY_ICON_MARKER))
        assertFalse(footer.contains(BATTERY_NUMBER_MARKER))
    }
}
