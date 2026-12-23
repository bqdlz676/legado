package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * W92 读屏语义挂载 / 遍历顺序 / 充电后缀 / 描述去重单测（离线纯 JVM，不触 Compose / View /
 * Context，不依赖 Android 运行时）。
 *
 * 对照主桶纯函数层（见 `InkChromeA11y.kt`）：
 *  - `internal slotTraversalIndices(active, isRtl, mirrorInRtl = false): List<Int?>`
 *  - `batteryDescription(level: Int, charging: Boolean): String?`
 *  - `batteryDescription(spec: BatteryIconSpec?): String?`（兼容入口）
 *  - `internal slotAnnounce(text: String): Set<String>`
 *  - `internal rowAnnounce(left, middle, right): Set<String>`
 *
 * 分组：
 *  - A 组（8 条）：遍历索引计算——2/3 槽、空槽剔除、LTR / RTL 镜像与不镜像两种口径；
 *  - B 组（4 条）：电量描述与充电中后缀组合（不可达 / 未充 / 充电 / 负电量）；
 *  - C 组（4 条）：描述去重——给定槽状态 → 应产生的可朗读串集合，一槽至多一份。
 *
 * 与既有 `InkChromeA11yTest` / `InkChromeA11yW75AuditTest` 的分工：百分比夹取、空槽跳过、
 * 标记不泄漏、超长截断等口径已由前两件承担，本文件不重复登记；本文件只守 W92 新增的
 * 索引、充电后缀与去重集合口径。
 */
class InkChromeA11yW92TalkbackTest {

    private fun descOf(value: String?): String = value ?: error("description unexpectedly null")

    // ---- A. 遍历索引计算 ----

    @Test
    fun `LTR 三槽全填 索引左中右 012`() {
        assertEquals(
            listOf(0, 1, 2),
            slotTraversalIndices(listOf(true, true, true), isRtl = false),
        )
    }

    @Test
    fun `LTR 中空槽剔除 左右槽占 01`() {
        assertEquals(
            listOf(0, null, 1),
            slotTraversalIndices(listOf(true, false, true), isRtl = false),
        )
    }

    @Test
    fun `LTR 左空槽剔除 中右槽占 01`() {
        assertEquals(
            listOf(null, 0, 1),
            slotTraversalIndices(listOf(false, true, true), isRtl = false),
        )
    }

    @Test
    fun `LTR 全空槽 索引全为 null 不占位`() {
        assertEquals(
            listOf(null, null, null),
            slotTraversalIndices(listOf(false, false, false), isRtl = false),
        )
    }

    @Test
    fun `RTL 不镜像口径 索引与 LTR 一致`() {
        // 口径：索引按逻辑槽位角色固定（左 0 / 中 1 / 右 2），RTL 视觉镜像由 Row 完成，
        // 本层不反转索引。
        assertEquals(
            listOf(0, 1, 2),
            slotTraversalIndices(listOf(true, true, true), isRtl = true, mirrorInRtl = false),
        )
    }

    @Test
    fun `RTL 镜像口径三槽 索引反转 210`() {
        assertEquals(
            listOf(2, 1, 0),
            slotTraversalIndices(listOf(true, true, true), isRtl = true, mirrorInRtl = true),
        )
    }

    @Test
    fun `RTL 镜像口径左右槽 右槽先访 0 左槽后访 1`() {
        assertEquals(
            listOf(1, null, 0),
            slotTraversalIndices(listOf(true, false, true), isRtl = true, mirrorInRtl = true),
        )
    }

    @Test
    fun `单槽两方向索引均为 0 空表归一为空表`() {
        assertEquals(
            listOf(0),
            slotTraversalIndices(listOf(false, true, false), isRtl = false),
        )
        assertEquals(
            listOf(0),
            slotTraversalIndices(listOf(false, true, false), isRtl = true, mirrorInRtl = true),
        )
        assertEquals(
            emptyList<Int?>(),
            slotTraversalIndices(emptyList(), isRtl = false),
        )
    }

    // ---- B. 电量描述与充电后缀 ----

    @Test
    fun `不可达规格 null 描述为 null`() {
        assertNull(batteryDescription(null))
    }

    @Test
    fun `72 未充电描述电量 72pct`() {
        assertEquals("电量 72%", batteryDescription(batteryIconSpec(72)))
        assertEquals("电量 72%", batteryDescription(72, charging = false))
    }

    @Test
    fun `充电中规格追加充电中后缀 数值形参同口径`() {
        val spec = BatteryIconSpec(
            percent = 72,
            fillRatio = 0.72f,
            showBolt = true,
            level = 3,
        )
        assertEquals("电量 72%，充电中", batteryDescription(spec))
        assertEquals("电量 72%，充电中", batteryDescription(72, charging = true))
    }

    @Test
    fun `负电量不可达 数值形参描述恒为 null`() {
        assertNull(batteryDescription(-1, charging = false))
        assertNull(batteryDescription(-1, charging = true))
    }

    // ---- C. 描述去重：槽状态 → 可朗读串集合 ----

    @Test
    fun `普通书名槽可朗读集合仅书名一份`() {
        assertEquals(setOf("红楼梦"), slotAnnounce("红楼梦"))
    }

    @Test
    fun `图标槽可朗读集合仅合并描述一份 裸数字不双读`() {
        val iconText = "${BATTERY_ICON_MARKER}72"
        assertEquals(setOf("电量 72%"), slotAnnounce(iconText))
        assertFalse(slotAnnounce(iconText).contains("72"))
    }

    @Test
    fun `空槽与不可解析槽可朗读集合为空`() {
        assertEquals(emptySet<String>(), slotAnnounce("   "))
        assertEquals(emptySet<String>(), slotAnnounce(""))
        assertEquals(emptySet<String>(), slotAnnounce("${BATTERY_NUMBER_MARKER}abc"))
    }

    @Test
    fun `整行可朗读集合与合并描述片段一一对应 无重复片段`() {
        val slots = ChromeSlotTexts(
            headerLeft = "红楼梦",
            headerMiddle = "第三章",
            headerRight = "14:30",
        )
        val announce = rowAnnounce(slots.headerLeft, slots.headerMiddle, slots.headerRight)
        assertEquals(setOf("红楼梦", "第三章", "14:30"), announce)
        val merged = descOf(headerDescription(slots))
        announce.forEach { assertTrue(merged.contains(it)) }
    }
}
