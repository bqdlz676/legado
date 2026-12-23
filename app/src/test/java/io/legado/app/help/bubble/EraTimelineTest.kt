package io.legado.app.help.bubble

import io.legado.app.help.chrono.Chronology
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 年号对照时间轴验收（切片-02 §3 年号行 + §升格段「鲁隐公元年 = 前722 = 周平王49 =
 * 郑庄公22，还能左右切到同一年各诸侯」）。
 *
 * 锁定口径：
 *  - 前 722 = 己未；辛酉是前 720（隐公三年），禁止回退契约错值；
 *  - 同年多政权行由 [Chronology.timelineReport] 主表 + 春秋早期公版种子合并，按《春秋》次序排；
 *  - 左右切两条轴：focusNext/focusPrev 同年诸侯循环，adjacent 前后翻年并保留聚焦国。
 */
class EraTimelineTest {

    private fun entry(snap: EraTimelineSnapshot, state: String): EraTimelineEntry? =
        snap.entries.firstOrNull { it.state == state }

    // ---------- 1. 鲁隐公元年：前722 三政权对照 + 干支己未 ----------

    @Test
    fun `前722 对照 鲁隐公元年 周平王49 郑庄公22 干支己未`() {
        val snap = EraTimeline.forYear(-722, focusState = "鲁")

        assertEquals(-722, snap.year)
        assertEquals("己未", snap.ganzhi)
        assertTrue("对照行不得为空", snap.entries.isNotEmpty())

        val lu = entry(snap, "鲁")
        val zhou = entry(snap, "周")
        val zheng = entry(snap, "郑")
        assertNotNull("应有鲁国行", lu)
        assertNotNull("应有周王行", zhou)
        assertNotNull("应有郑国行", zheng)

        assertEquals("隐公", lu!!.ruler)
        assertEquals(1, lu.nth)
        assertEquals("平王", zhou!!.ruler)
        assertEquals(49, zhou.nth)
        assertEquals("庄公", zheng!!.ruler)
        assertEquals(22, zheng.nth)

        assertEquals("鲁", snap.focused?.state)
        assertEquals("周", snap.entries.first().state)
    }

    // ---------- 2. 干支防错值：前722 己未，前720 辛酉 ----------

    @Test
    fun `干支口径 前722 己未 前720 辛酉 不回退错值`() {
        assertEquals("己未", Chronology.yearGanzhi(-722))
        assertEquals("辛酉", Chronology.yearGanzhi(-720))
        assertEquals(-722, Chronology.timelineReport(-722).year)
        assertEquals("己未", Chronology.timelineReport(-722).ganzhi)
    }

    // ---------- 3. 同年诸侯左右切循环 ----------

    @Test
    fun `focusNext focusPrev 在同年诸侯间循环 首尾相接`() {
        val snap = EraTimeline.forYear(-722, focusState = "鲁")
        val size = snap.entries.size
        assertTrue("对照行至少 3 条才可验收循环", size >= 3)

        val nextOnce = EraTimeline.focusNext(snap)
        assertEquals((snap.focusIndex + 1) % size, nextOnce.focusIndex)

        val nextTwice = EraTimeline.focusNext(nextOnce)
        assertEquals((snap.focusIndex + 2) % size, nextTwice.focusIndex)

        val prevOnce = EraTimeline.focusPrev(snap)
        assertEquals((snap.focusIndex - 1 + size) % size, prevOnce.focusIndex)

        // 右切到底再左切回到原聚焦行。
        val back = EraTimeline.focusPrev(EraTimeline.focusNext(snap))
        assertEquals(snap.focusIndex, back.focusIndex)
        assertEquals(snap.focused?.state, back.focused?.state)
    }

    // ---------- 4. 前后翻年：年份推进，聚焦国尽量保留 ----------

    @Test
    fun `adjacent 前后翻一年 聚焦国在新年份仍在册则保留`() {
        val snap = EraTimeline.forYear(-722, focusState = "鲁")

        val nextYear = EraTimeline.adjacent(snap, 1)
        assertEquals(-721, nextYear.year)
        assertEquals("鲁", nextYear.focused?.state)

        val prevYear = EraTimeline.adjacent(snap, -1)
        assertEquals(-723, prevYear.year)
        // -723 尚在隐公即位前，鲁国行不在册；聚焦回退首行，不残留上一场的国君。
        assertTrue(prevYear.entries.none { it.state == "鲁" })
    }

    // ---------- 5. 行展示标签 ----------

    @Test
    fun `条目标签 国·称号 第几年 汉字年序`() {
        val snap = EraTimeline.forYear(-722, focusState = "鲁")
        val zhou = entry(snap, "周")!!
        assertEquals("周·平王 第四十九年", zhou.label)
    }
}
