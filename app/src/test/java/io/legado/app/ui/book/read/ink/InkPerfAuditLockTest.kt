package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 性能审计锁行为单测（纯 JVM，离线；不触 Android / Compose / ReadBook / ReadTipConfig）。
 *
 * 本批不做性能基准，只把审计结论依赖的纯函数口径锁住：
 *  - 宽度表等分 / 可用性 / 槽宽折 em（审计 Q4 锚点）；
 *  - 电量图标规格解析复用等价性（审计 Q5 锚点）；
 *  - 可读色裁决默认回退 / 低对比回退（审计 Q5 锚点）；
 *  - 预算裁决常规排版返回原实例、降档只 copy 字号（审计 Q1/Q3 缓存键锚点）；
 *  - 截断放得下原样返回（引用等价）、超宽落 code point 边界；
 *  - 配置快照回写门 / 轮询到点判定 / 快照位置敏感。
 */
class InkPerfAuditLockTest {

    private fun baselineSnapshot(): ChromeConfigSnapshot = ChromeConfigSnapshot.snapshotOf(
        headerLeftType = 2,
        headerMiddleType = 1,
        headerRightType = 10,
        footerLeftType = 4,
        footerMiddleType = 5,
        footerRightType = 6,
        headerLeftTemplate = null,
        headerMiddleTemplate = null,
        headerRightTemplate = "{书名}",
        footerLeftTemplate = null,
        footerMiddleTemplate = null,
        footerRightTemplate = "{章节}",
        textSize = 12,
        textColor = 0,
        dividerColor = -1,
        headerMode = 0,
        footerMode = 0,
        headerPaddingLeft = 16,
        headerPaddingTop = 6,
        headerPaddingRight = 16,
        headerPaddingBottom = 6,
        footerPaddingLeft = 16,
        footerPaddingTop = 6,
        footerPaddingRight = 16,
        footerPaddingBottom = 6,
        // 正文四边距取 ReadBookConfig 默认口径（顶 5 / 底 4 / 左右 22），上下未联动；
        // 本用例只钉页眉页脚槽位与回写门，正文距仅作合法基线落位，不参与断言。
        bodyPaddingTop = 5,
        bodyPaddingBottom = 4,
        bodyPaddingLeft = 22,
        bodyPaddingRight = 22,
        topBottomLinked = false,
        showHeaderLine = false,
        showFooterLine = true,
    )

    // ---- Q4：宽度表装配（纯 JVM，Shell 内未 remember，口径须稳定） ----

    @Test
    fun `宽度表三等分 净宽扣左右 padding 槽宽一致`() {
        val widths = InkChromeLayout.rowSlotWidthsDp(
            rowWidthDp = 360f,
            leftPaddingDp = 16f,
            rightPaddingDp = 16f,
        )
        assertEquals(3, widths.size)
        val expected = (360f - 16f - 16f) / 3f
        widths.forEach { w -> assertEquals(expected, w, 0.0001f) }
    }

    @Test
    fun `宽度表非法输入夹零 不产负槽宽`() {
        val widths = InkChromeLayout.rowSlotWidthsDp(
            rowWidthDp = Float.NaN,
            leftPaddingDp = -40f,
            rightPaddingDp = Float.POSITIVE_INFINITY,
        )
        assertEquals(3, widths.size)
        widths.forEach { w -> assertTrue(w >= 0f) }
    }

    @Test
    fun `宽度表可用性 六槽达标为真 短槽或缺槽为假`() {
        val ok = List(6) { 120f }
        assertTrue(InkChromeLayout.widthTableUsable(ok))

        val tooNarrow = List(6) { if (it == 2) 20f else 120f }
        assertFalse(InkChromeLayout.widthTableUsable(tooNarrow))

        val short = List(5) { 120f }
        assertFalse(InkChromeLayout.widthTableUsable(short))

        val empty = emptyList<Float>()
        assertFalse(InkChromeLayout.widthTableUsable(empty))
    }

    @Test
    fun `槽宽取值 空表越界非正回 null`() {
        val widths = InkChromeLayout.rowSlotWidthsDp(360f, 16f, 16f, slotCount = 6)
        assertEquals(widths[3], requireNotNull(InkChromeLayout.slotWidthDpAt(widths, InkChromeLayout.ORDINAL_FOOTER_LEFT)), 0.0001f)
        assertNull(InkChromeLayout.slotWidthDpAt(emptyList(), 0))
        assertNull(InkChromeLayout.slotWidthDpAt(widths, 9))
        val nonPositive = listOf(100f, 0f, 100f, 100f, 100f, 100f)
        assertNull(InkChromeLayout.slotWidthDpAt(nonPositive, 1))
    }

    @Test
    fun `槽宽折 em 倍率收缩 非正输入落零`() {
        assertEquals(10f, InkChromeLayout.slotWidthEm(120f, 12f, 1f), 0.0001f)
        assertEquals(120f / (12f * 1.2f), InkChromeLayout.slotWidthEm(120f, 12f, 1.2f), 0.0001f)
        assertEquals(0f, InkChromeLayout.slotWidthEm(0f, 12f, 1f), 0.0001f)
        assertEquals(0f, InkChromeLayout.slotWidthEm(120f, 0f, 1f), 0.0001f)
        assertEquals(0f, InkChromeLayout.slotWidthEm(120f, 12f, 0f), 0.0001f)
    }

    // ---- Q5：电量图标规格解析（标记槽复用时等价） ----

    @Test
    fun `图标规格 标记命中解析百分比与填充比`() {
        val spec = batteryIconSpecOfSlotText('\u0001' + "85")
        assertNotNull(spec)
        assertEquals(85, spec?.percent)
        assertEquals(0.85f, spec?.fillRatio ?: -1f, 0.0001f)
        assertFalse(spec?.showBolt ?: true)
    }

    @Test
    fun `图标规格 非标记非整数负电量均回 null`() {
        assertNull(batteryIconSpecOfSlotText("12:30"))
        assertNull(batteryIconSpecOfSlotText('\u0001' + "abc"))
        assertNull(batteryIconSpecOfSlotText('\u0001' + "-5"))
        assertNull(batteryIconSpecOfSlotText(""))
    }

    // ---- Q5：可读色裁决（默认回退不跑对比，低对比显式色回退） ----

    @Test
    fun `可读色 默认色直取兜底 不跑对比度计算`() {
        val style = ChromeTextStyle(fontSizeSp = 12f, colorArgb = 0)
        val result = InkChromeStyles.readableColor(
            style = style,
            backgroundArgb = 0xFFF7F1E6.toInt(),
            fallbackArgb = 0xFF5C4F3A.toInt(),
        )
        assertEquals(0xFF5C4F3A.toInt(), result)
    }

    @Test
    fun `可读色 低对比显式色回退 高对比保留原色`() {
        val bg = 0xFFF7F1E6.toInt()
        val fallback = 0xFF5C4F3A.toInt()
        val nearBg = 0xFFF2EBDD.toInt()
        val lowContrast = ChromeTextStyle(colorArgb = nearBg)
        // 旧路径（strictContrast = false）锚点：不达标直接回退兜底，不做端点插值（W84 起默认路径改 4.5 插值）。
        assertEquals(fallback, InkChromeStyles.readableColor(lowContrast, bg, fallback, strictContrast = false))

        val dark = 0xFF1A1410.toInt()
        val highContrast = ChromeTextStyle(colorArgb = dark)
        assertEquals(dark, InkChromeStyles.readableColor(highContrast, bg, fallback))
    }

    // ---- Q1/Q3：预算裁决缓存键锚点（常规排版原实例；降档只 copy 字号） ----

    @Test
    fun `预算裁决 常规排版返回原实例 不新建 copy`() {
        val preferred = ChromeTextStyle(fontSizeSp = 12f, colorArgb = 0xFF5C4F3A.toInt())
        val result = InkChromeBudget.fitStyleFor(
            fontSizeSp = 20f,
            preferred = preferred,
            viewHeightDp = 800f,
            headerTopDp = 6f,
            headerBottomDp = 6f,
            footerTopDp = 6f,
            footerBottomDp = 6f,
        )
        assertSame(preferred, result)
        assertEquals(12f, result.fontSizeSp, 0.0001f)
    }

    @Test
    fun `预算裁决 超小屏大字号降档触底 仅 copy 字号`() {
        val preferred = ChromeTextStyle(fontSizeSp = 50f, colorArgb = 0xFF5C4F3A.toInt())
        val result = InkChromeBudget.fitStyleFor(
            fontSizeSp = 50f,
            preferred = preferred,
            viewHeightDp = 140f,
            headerTopDp = 0f,
            headerBottomDp = 0f,
            footerTopDp = 0f,
            footerBottomDp = 0f,
        )
        assertNotSame(preferred, result)
        assertEquals(9f, result.fontSizeSp, 0.0001f)
        assertEquals(preferred.colorArgb, result.colorArgb)
        assertEquals(preferred.maxLines, result.maxLines)
        assertEquals(preferred.overflowEllipsis, result.overflowEllipsis)
    }

    // ---- 截断等价性：放得下原样返回；超宽落 code point 边界 ----

    @Test
    fun `截断 放得下原样返回 引用等价不新建串`() {
        val text = "今日章节标题"
        val result = InkChromeLayout.preTruncatedText(
            text = text,
            slotWidthDp = 160f,
            fontSizeSp = 12f,
            overflowEllipsis = true,
        )
        assertSame(text, result)
    }

    @Test
    fun `截断 超宽保留 code point 前缀并拼省略号 宽度不超槽`() {
        val text = "一二三四五六七八九十"
        val result = InkChromeTextWidth.truncateToWidth(text, maxEm = 6f)
        assertTrue(result.endsWith(InkChromeTextWidth.ELLIPSIS))
        assertTrue(InkChromeTextWidth.textWidthEm(result) <= 6f + 0.0001f)
        assertTrue(result.length < text.length)
    }

    // ---- Q2：配置回写门 / 轮询判定 / 快照位置敏感 ----

    @Test
    fun `回写门 同值不记候选 任一变记候选并提交末次`() {
        val base = baselineSnapshot()
        val gate = ConfigSyncGate(base)
        gate.offer(base)
        assertFalse(gate.hasPending)
        assertEquals(base, gate.committedSnapshot)

        val changed = base.copy(headerMode = 2)
        gate.offer(changed)
        assertTrue(gate.hasPending)
        assertEquals(changed, gate.pending)

        val third = base.copy(textSize = 18)
        gate.offer(third)
        gate.commit()
        assertEquals(third, gate.committedSnapshot)
    }

    @Test
    fun `轮询到点判定 边界到点为真 未到点负差非正间隔为假`() {
        assertFalse(shouldPollRead(nowMs = 200, lastReadMs = 0, intervalMs = 300))
        assertTrue(shouldPollRead(nowMs = 300, lastReadMs = 0, intervalMs = 300))
        assertTrue(shouldPollRead(nowMs = 900, lastReadMs = 600, intervalMs = 300))
        assertFalse(shouldPollRead(nowMs = 500, lastReadMs = 600, intervalMs = 300))
        assertFalse(shouldPollRead(nowMs = 1000, lastReadMs = 0, intervalMs = 0))
    }

    @Test
    fun `快照差值 边距左右互换位置敏感 同值相等`() {
        val base = baselineSnapshot()
        val swapped = base.copy(headerPaddingLeft = 16, headerPaddingRight = 16)
        assertFalse(snapshotDiffers(base, swapped))
        val leftEight = base.copy(headerPaddingLeft = 8)
        val rightEight = base.copy(headerPaddingRight = 8)
        assertTrue(snapshotDiffers(leftEight, rightEight))
    }
}
