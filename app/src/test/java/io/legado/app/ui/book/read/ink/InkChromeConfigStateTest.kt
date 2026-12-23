package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 配置快照状态件纯 JVM 单测（H12：离线，不触 Android / Compose / ReadTipConfig / ReadBookConfig）。
 *
 * 既有覆盖：快照工厂逐字段位置映射、`snapshotDiffers` 同值 false / 任一项变 true、
 * 八边距值独立性、边距位置敏感、模板 null 与空串区分、字号夹取口径不变、
 * 文字颜色 / 分隔线颜色 / 两模式 / 两开关透传、六槽类型与模板落位、快照转绑定装配。
 *
 * 本轮新增覆盖：事件到达是否回写（同值不回 / 任一变回）、回写门连续三次变化只回末次、
 * 同值到达不覆盖已有候选、轮询到点判定、兜底间隔常量口径、模板 null vs 空串不误判。
 *
 * patch252-w59-snap 追加：状态栏可见性入快照——字段透传、只差一位 equals 不等且
 * 触发回写、同值相等不回写。
 */
class InkChromeConfigStateTest {

    private fun baseline(): ChromeConfigSnapshot = ChromeConfigSnapshot.snapshotOf(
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
        // 本用例断言的是页眉页脚八边距与回写门，正文距仅作合法基线落位。
        bodyPaddingTop = 5,
        bodyPaddingBottom = 4,
        bodyPaddingLeft = 22,
        bodyPaddingRight = 22,
        topBottomLinked = false,
        showHeaderLine = false,
        showFooterLine = true,
        statusBarVisible = true,
    )

    @Test
    fun `快照工厂逐字段位置映射 输入原值落位`() {
        val s = baseline()
        assertEquals(2, s.headerLeftType)
        assertEquals(1, s.headerMiddleType)
        assertEquals(10, s.headerRightType)
        assertEquals(4, s.footerLeftType)
        assertEquals(5, s.footerMiddleType)
        assertEquals(6, s.footerRightType)
        assertEquals(null, s.headerLeftTemplate)
        assertEquals(null, s.headerMiddleTemplate)
        assertEquals("{书名}", s.headerRightTemplate)
        assertEquals(null, s.footerLeftTemplate)
        assertEquals(null, s.footerMiddleTemplate)
        assertEquals("{章节}", s.footerRightTemplate)
        assertEquals(12, s.textSize)
        assertEquals(0, s.textColor)
        assertEquals(-1, s.dividerColor)
        assertEquals(0, s.headerMode)
        assertEquals(0, s.footerMode)
        assertEquals(16, s.headerPaddingLeft)
        assertEquals(6, s.headerPaddingTop)
        assertEquals(16, s.headerPaddingRight)
        assertEquals(6, s.headerPaddingBottom)
        assertEquals(16, s.footerPaddingLeft)
        assertEquals(6, s.footerPaddingTop)
        assertEquals(16, s.footerPaddingRight)
        assertEquals(6, s.footerPaddingBottom)
        assertFalse(s.showHeaderLine)
        assertTrue(s.showFooterLine)
        assertTrue(s.statusBarVisible)
    }

    @Test
    fun `同值两次快照 equals 且 differs 为 false`() {
        val first = baseline()
        val second = baseline()
        assertEquals(first, second)
        assertFalse(snapshotDiffers(first, second))
    }

    @Test
    fun `任一字段变化 differs 为 true`() {
        val base = baseline()
        val mutated = listOf(
            base.copy(headerLeftType = 3),
            base.copy(headerMiddleType = 9),
            base.copy(headerRightType = 11),
            base.copy(footerLeftType = 8),
            base.copy(footerMiddleType = 9),
            base.copy(footerRightType = 12),
            base.copy(headerLeftTemplate = "{时间}"),
            base.copy(headerRightTemplate = "{章节}"),
            base.copy(footerRightTemplate = "{进度}"),
            base.copy(textSize = 18),
            base.copy(textColor = 0xFF884422.toInt()),
            base.copy(dividerColor = 0xFFCCCCCC.toInt()),
            base.copy(headerMode = 2),
            base.copy(footerMode = 1),
            base.copy(headerPaddingLeft = 20),
            base.copy(headerPaddingTop = 10),
            base.copy(headerPaddingRight = 20),
            base.copy(headerPaddingBottom = 10),
            base.copy(footerPaddingLeft = 20),
            base.copy(footerPaddingTop = 10),
            base.copy(footerPaddingRight = 20),
            base.copy(footerPaddingBottom = 10),
            base.copy(showHeaderLine = true),
            base.copy(showFooterLine = false),
            base.copy(statusBarVisible = false),
        )
        mutated.forEach { changed ->
            assertNotEquals(base, changed)
            assertTrue(snapshotDiffers(base, changed))
        }
    }

    @Test
    fun `八边值相互独立 改一值其余七值不变`() {
        val base = baseline()
        fun ChromeConfigSnapshot.paddings(): List<Int> = listOf(
            headerPaddingLeft, headerPaddingTop, headerPaddingRight, headerPaddingBottom,
            footerPaddingLeft, footerPaddingTop, footerPaddingRight, footerPaddingBottom,
        )
        val mutations: List<Pair<(ChromeConfigSnapshot) -> ChromeConfigSnapshot, Int>> = listOf(
            { s: ChromeConfigSnapshot -> s.copy(headerPaddingLeft = 20) } to 0,
            { s: ChromeConfigSnapshot -> s.copy(headerPaddingTop = 10) } to 1,
            { s: ChromeConfigSnapshot -> s.copy(headerPaddingRight = 20) } to 2,
            { s: ChromeConfigSnapshot -> s.copy(headerPaddingBottom = 10) } to 3,
            { s: ChromeConfigSnapshot -> s.copy(footerPaddingLeft = 20) } to 4,
            { s: ChromeConfigSnapshot -> s.copy(footerPaddingTop = 10) } to 5,
            { s: ChromeConfigSnapshot -> s.copy(footerPaddingRight = 20) } to 6,
            { s: ChromeConfigSnapshot -> s.copy(footerPaddingBottom = 10) } to 7,
        )
        mutations.forEach { (mutate, changedIndex) ->
            val changed = mutate(base)
            assertTrue(snapshotDiffers(base, changed))
            val before = base.paddings()
            val after = changed.paddings()
            before.forEachIndexed { index, value ->
                if (index == changedIndex) {
                    assertNotEquals(value, after[index])
                } else {
                    assertEquals(value, after[index])
                }
            }
        }
    }

    @Test
    fun `边距左右错位互换 位置敏感判不同`() {
        val base = baseline()
        val swapped = base.copy(headerPaddingLeft = 16, headerPaddingRight = 16)
        val leftEight = base.copy(headerPaddingLeft = 8)
        val rightEight = base.copy(headerPaddingRight = 8)
        assertNotEquals(leftEight, rightEight)
        assertTrue(snapshotDiffers(leftEight, rightEight))
        assertEquals(base, swapped)
    }

    @Test
    fun `模板 null 与空串严格区分`() {
        val nullTemplate = baseline()
        val emptyTemplate = nullTemplate.copy(headerLeftTemplate = "")
        assertNotEquals(nullTemplate, emptyTemplate)
        assertTrue(snapshotDiffers(nullTemplate, emptyTemplate))
        assertEquals(null, nullTemplate.headerLeftTemplate)
        assertEquals("", emptyTemplate.headerLeftTemplate)
    }

    @Test
    fun `字号夹取口径经快照不变`() {
        // 与 InkChromeStyleTest 同界：5..50 夹取，0 / 负兜底 12f；快照只透传，不改夹取口径。
        assertEquals(18f, InkChromeStyles.from(baseline().copy(textSize = 18).textSize, 0).fontSizeSp, 0.0001f)
        assertEquals(50f, InkChromeStyles.from(baseline().copy(textSize = 80).textSize, 0).fontSizeSp, 0.0001f)
        assertEquals(5f, InkChromeStyles.from(baseline().copy(textSize = 3).textSize, 0).fontSizeSp, 0.0001f)
        assertEquals(12f, InkChromeStyles.from(baseline().copy(textSize = 0).textSize, 0).fontSizeSp, 0.0001f)
        assertEquals(12f, InkChromeStyles.from(baseline().copy(textSize = -7).textSize, 0).fontSizeSp, 0.0001f)
    }

    @Test
    fun `文字颜色原样透传 0 为默认色`() {
        val base = baseline()
        assertEquals(0, base.textColor)
        val explicit = base.copy(textColor = 0xFF5C4F3A.toInt())
        assertEquals(0xFF5C4F3A.toInt(), explicit.textColor)
        assertEquals(0, InkChromeStyles.from(base.textSize, base.textColor).colorArgb)
        assertEquals(0xFF5C4F3A.toInt(), InkChromeStyles.from(explicit.textSize, explicit.textColor).colorArgb)
    }

    @Test
    fun `分隔线颜色归一交 spec 口径不变`() {
        val base = baseline()
        val defaultLine = InkChromeDividers.spec(
            showHeaderLine = base.showHeaderLine,
            showFooterLine = base.showFooterLine,
            tipDividerColor = base.dividerColor,
            headerVisible = true,
            footerVisible = true,
        )
        assertEquals(0, defaultLine.colorArgb)
        assertEquals(false, defaultLine.headerLineVisible)
        assertEquals(true, defaultLine.footerLineVisible)

        val explicit = base.copy(dividerColor = 0xFFCCCCCC.toInt())
        val explicitLine = InkChromeDividers.spec(
            showHeaderLine = explicit.showHeaderLine,
            showFooterLine = explicit.showFooterLine,
            tipDividerColor = explicit.dividerColor,
            headerVisible = true,
            footerVisible = true,
        )
        assertEquals(0xFFCCCCCC.toInt(), explicitLine.colorArgb)

        val zeroColor = base.copy(dividerColor = 0)
        val zeroLine = InkChromeDividers.spec(
            showHeaderLine = zeroColor.showHeaderLine,
            showFooterLine = zeroColor.showFooterLine,
            tipDividerColor = zeroColor.dividerColor,
            headerVisible = true,
            footerVisible = true,
        )
        assertEquals(0, zeroLine.colorArgb)
    }

    @Test
    fun `页眉页脚两模式字段透传`() {
        val base = baseline()
        assertEquals(0, base.headerMode)
        assertEquals(0, base.footerMode)
        val headerHidden = base.copy(headerMode = 2)
        val footerHidden = base.copy(footerMode = 1)
        assertEquals(2, headerHidden.headerMode)
        assertEquals(0, headerHidden.footerMode)
        assertEquals(0, footerHidden.headerMode)
        assertEquals(1, footerHidden.footerMode)
    }

    @Test
    fun `两条分隔线开关字段透传`() {
        val base = baseline()
        assertFalse(base.showHeaderLine)
        assertTrue(base.showFooterLine)
        val bothOn = base.copy(showHeaderLine = true, showFooterLine = true)
        assertTrue(bothOn.showHeaderLine)
        assertTrue(bothOn.showFooterLine)
        val bothOff = base.copy(showHeaderLine = false, showFooterLine = false)
        assertFalse(bothOff.showHeaderLine)
        assertFalse(bothOff.showFooterLine)
    }

    @Test
    fun `六槽类型与模板按槽位落位 互换可检出`() {
        val base = baseline()
        assertEquals(2, base.headerLeftType)
        assertEquals(6, base.footerRightType)
        val swappedTypes = base.copy(headerLeftType = 6, footerRightType = 2)
        assertNotEquals(base, swappedTypes)
        assertTrue(snapshotDiffers(base, swappedTypes))

        val swappedTemplates = base.copy(headerRightTemplate = "{章节}", footerRightTemplate = "{书名}")
        assertNotEquals(base, swappedTemplates)
        assertTrue(snapshotDiffers(base, swappedTemplates))
    }

    @Test
    fun `快照转六槽绑定 顺序为页眉左中右后页脚左中右`() {
        val bindings = baseline().toBindings()
        assertEquals(6, bindings.size)
        assertEquals(
            listOf(
                ChromeRegion.Header to ChromeSlot.Left,
                ChromeRegion.Header to ChromeSlot.Middle,
                ChromeRegion.Header to ChromeSlot.Right,
                ChromeRegion.Footer to ChromeSlot.Left,
                ChromeRegion.Footer to ChromeSlot.Middle,
                ChromeRegion.Footer to ChromeSlot.Right,
            ),
            bindings.map { it.region to it.slot },
        )
    }

    @Test
    fun `快照转六槽绑定 类型与模板逐槽落位 空串与 null 区分`() {
        val base = baseline()
        val bindings = base.toBindings()
        assertEquals(base.headerLeftType, bindings[0].legacyType)
        assertEquals(base.footerRightType, bindings[5].legacyType)
        assertEquals(base.headerRightTemplate, bindings[2].customTemplate)
        val blank = base.copy(headerLeftTemplate = "")
        assertEquals("", blank.toBindings()[0].customTemplate)
        val nulled = base.copy(headerLeftTemplate = null)
        assertNull(nulled.toBindings()[0].customTemplate)
    }

    @Test
    fun `换一份快照即换一套绑定 装配层不再回读配置`() {
        val a = baseline().toBindings().map { it.legacyType }
        val b = baseline().copy(headerLeftType = 9).toBindings().map { it.legacyType }
        assertNotEquals(a, b)
        assertEquals(9, b[0])
        assertEquals(a.drop(1), b.drop(1))
    }

    // ── 本轮新增：事件 / 轮询触发判定与回写门 ─────────────────────────────────────

    @Test
    fun `事件到达同值不触发回写 回写门无待提交`() {
        val base = baseline()
        val same = baseline()
        assertFalse(shouldRefreshOnEvent(same, base))

        val gate = ConfigSyncGate(base)
        gate.offer(same)
        assertFalse(gate.hasPending)
        assertEquals(base, gate.committedSnapshot)
    }

    @Test
    fun `任一项变化触发回写 回写门记候选`() {
        val base = baseline()
        val changed = base.copy(headerMode = 2)
        assertTrue(shouldRefreshOnEvent(changed, base))
        assertNotEquals(base, changed)

        val gate = ConfigSyncGate(base)
        gate.offer(changed)
        assertTrue(gate.hasPending)
        assertEquals(changed, gate.pending)
    }

    @Test
    fun `快速连续三次变化 只回写最后一次`() {
        val a = baseline()
        val b = a.copy(textSize = 14)
        val c = a.copy(textSize = 16)
        val d = a.copy(textSize = 18)

        val gate = ConfigSyncGate(a)
        gate.offer(b)
        gate.offer(c)
        gate.offer(d)

        assertTrue(gate.hasPending)
        assertEquals(d, gate.pending)

        gate.commit()
        assertEquals(d, gate.committedSnapshot)
        assertNotEquals(b, gate.committedSnapshot)
        assertNotEquals(c, gate.committedSnapshot)
    }

    @Test
    fun `回写门同值到达不覆盖已有候选`() {
        val a = baseline()
        val b = a.copy(textSize = 14)

        val gate = ConfigSyncGate(a)
        gate.offer(b)
        gate.offer(a)

        assertTrue(gate.hasPending)
        assertEquals(b, gate.pending)

        gate.commit()
        assertEquals(b, gate.committedSnapshot)
    }

    @Test
    fun `轮询到点判定 未到点 false 到点 true 负差与非正间隔不触发`() {
        assertFalse(shouldPollRead(nowMs = 200, lastReadMs = 0, intervalMs = 300))
        assertTrue(shouldPollRead(nowMs = 300, lastReadMs = 0, intervalMs = 300))
        assertTrue(shouldPollRead(nowMs = 900, lastReadMs = 600, intervalMs = 300))
        assertFalse(shouldPollRead(nowMs = 500, lastReadMs = 600, intervalMs = 300))
        assertFalse(shouldPollRead(nowMs = 1000, lastReadMs = 0, intervalMs = 0))
    }

    @Test
    fun `兜底间隔常量口径 300ms 内每秒约 3·3 次`() {
        assertEquals(300L, CONFIG_SYNC_INTERVAL_MS)
        assertTrue(CONFIG_SYNC_INTERVAL_MS > 0)
        assertTrue(CONFIG_SYNC_INTERVAL_MS <= 500L)
        val readsPerSecond = 1000.0 / CONFIG_SYNC_INTERVAL_MS
        assertTrue(readsPerSecond >= 3.0)
        assertTrue(readsPerSecond <= 4.0)
    }

    @Test
    fun `模板 null 与空串判定不误判 互不等值且同值相等`() {
        val nullT = baseline()
        val emptyT = nullT.copy(headerLeftTemplate = "")
        val nullAgain = nullT.copy(headerLeftTemplate = null)

        assertTrue(snapshotDiffers(nullT, emptyT))
        assertFalse(snapshotDiffers(nullT, nullAgain))
        assertFalse(snapshotDiffers(emptyT, emptyT.copy(headerLeftTemplate = "")))

        assertTrue(shouldRefreshOnEvent(emptyT, nullT))
        assertFalse(shouldRefreshOnEvent(nullT, nullAgain))
        assertFalse(shouldRefreshOnEvent(emptyT, emptyT.copy(headerLeftTemplate = "")))
    }

    // ── 状态栏可见性入快照（patch252-w59-snap） ──────────────────────────────────

    @Test
    fun `状态栏可见性字段透传 显式值落位`() {
        val base = baseline()
        assertTrue(base.statusBarVisible)
        val hidden = base.copy(statusBarVisible = false)
        assertFalse(hidden.statusBarVisible)
        assertEquals(base, baseline())
    }

    @Test
    fun `快照只差状态栏一位 equals 不等 回写判定不同`() {
        val visible = baseline()
        val hidden = visible.copy(statusBarVisible = false)

        assertNotEquals(visible, hidden)
        assertTrue(snapshotDiffers(visible, hidden))
        assertTrue(shouldRefreshOnEvent(hidden, visible))

        val gate = ConfigSyncGate(visible)
        gate.offer(hidden)
        assertTrue(gate.hasPending)
        assertEquals(hidden, gate.pending)
    }

    @Test
    fun `状态栏同值两次快照 equals 相等 不触发回写`() {
        val first = baseline()
        val second = baseline()
        assertEquals(first, second)
        assertFalse(snapshotDiffers(first, second))
        assertFalse(shouldRefreshOnEvent(second, first))

        val gate = ConfigSyncGate(first)
        gate.offer(second)
        assertFalse(gate.hasPending)
        assertEquals(first, gate.committedSnapshot)
    }
}
