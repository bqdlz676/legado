package io.legado.app.core.text.layout.punctpress

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 标点挤压与行末悬挂内核单测（纯 JVM，只用 org.junit；不读资产、不联网、不依赖兄弟包）。
 *
 * 断言回源生产件口径：七类归类、缺省比与注入覆写、越界钳制、同级连击叠格与溢出、
 * 行末悬挂三分支、统计与输入一致、挤压后总宽不超过原总宽。每条用例标注「改坏哪条
 * 规则会让它红」。本文件不改生产件，不跑本地编译；避头尾禁则不在本层，不重复测。
 */
class PunctPressKernelTest {

    private val fullWidth = 100.0

    /** ① 全角标点占满格：破折号 / 省略号 / 全角空格归 FULL_WIDTH，比 1.0、宽满格。 */
    @Test
    fun `full width punctuation occupies one full grid`() {
        // 红点：全角被压成半格，或归类串到半挤，本用例红。
        listOf('—', '…', '　').forEach { ch ->
            assertEquals(PunctClass.FULL_WIDTH, PunctClass.classify(ch))
        }
        val w = PressTable().widthOf(PunctClass.FULL_WIDTH, fullWidth)
        assertEquals(1.0, w.ratio, 1e-9)
        assertEquals(fullWidth, w.widthPx, 1e-9)
        assertFalse(w.clamped)
    }

    /** ② 半挤 / 全挤占位比正确：逗号句号顿号 0.5，叹号问号分号冒号 0.4。 */
    @Test
    fun `half press and full press ratios are correct`() {
        // 红点：两类比颠倒，或缺省比被改，本用例红。
        assertEquals(PunctClass.HALF_PRESS, PunctClass.classify('，'))
        assertEquals(PunctClass.HALF_PRESS, PunctClass.classify('。'))
        assertEquals(PunctClass.HALF_PRESS, PunctClass.classify('、'))
        assertEquals(PunctClass.FULL_PRESS, PunctClass.classify('！'))
        assertEquals(PunctClass.FULL_PRESS, PunctClass.classify('？'))

        val half = PressTable().widthOf(PunctClass.HALF_PRESS, fullWidth)
        val full = PressTable().widthOf(PunctClass.FULL_PRESS, fullWidth)
        assertEquals(0.5, half.ratio, 1e-9)
        assertEquals(50.0, half.widthPx, 1e-9)
        assertEquals(0.4, full.ratio, 1e-9)
        assertEquals(40.0, full.widthPx, 1e-9)
    }

    /** ③ 未知字符归普通：字母 / 数字 / 汉字 / 符号落 PLAIN，不抛异常。 */
    @Test
    fun `unknown characters fall back to plain without throwing`() {
        // 红点：未知字被误判成标点，或分类抛异常，本用例红。
        listOf('A', '5', '中', '#', '「', ' ').forEach { ch ->
            assertEquals(PunctClass.PLAIN, PunctClass.classify(ch))
        }
        val plain = PressTable().widthOf(PunctClass.PLAIN, fullWidth)
        assertEquals(1.0, plain.ratio, 1e-9)
        assertFalse(plain.clamped)
    }

    /** ④ 占位比越界钳制并标 clamped：>1.5 钳到 1.5，≤0 钳到 0。 */
    @Test
    fun `out of range ratio clamps and marks clamped`() {
        // 红点：越界比原样放行，或漏标 clamped，本用例红。
        val over = PressTable(mapOf(PunctClass.FULL_PRESS to 2.0))
        val overW = over.widthOf(PunctClass.FULL_PRESS, fullWidth)
        assertTrue(overW.clamped)
        assertEquals(1.5, overW.ratio, 1e-9)
        assertEquals(150.0, overW.widthPx, 1e-9)

        val under = PressTable(mapOf(PunctClass.HALF_PRESS to -1.0))
        val underW = under.widthOf(PunctClass.HALF_PRESS, fullWidth)
        assertTrue(underW.clamped)
        assertEquals(0.0, underW.ratio, 1e-9)
        assertEquals(0.0, underW.widthPx, 1e-9)
    }

    /** ⑤ 连续三个同级标点合并成一格：三叹号叠一格，merged=true、无溢出。 */
    @Test
    fun `three consecutive same class punctuation merge into one cell`() {
        // 红点：连击未叠格（仍出三格），或合并标记丢失，本用例红。
        val run = PressRun().press("！！！".toList(), fullWidth)
        assertEquals(3, run.charCount)
        assertEquals(1, run.entries.size)
        val cell = run.entries.single()
        assertTrue(cell.merged)
        assertFalse(cell.overflow)
        assertEquals(3, cell.chars.size)
    }

    /** ⑥ 连击超上限标 overflow：上限 2、四叹号头部叠格，尾部两字单列溢出。 */
    @Test
    fun `combo beyond limit marks overflow`() {
        // 红点：超限部分继续叠格，或漏标 overflow，本用例红。
        val run = PressRun(comboLimit = 2).press("！！！！".toList(), fullWidth)
        assertEquals(4, run.charCount)
        assertEquals(3, run.entries.size)
        val head = run.entries.first()
        assertTrue(head.merged)
        assertFalse(head.overflow)
        val tail = run.entries.drop(1)
        assertEquals(2, tail.size)
        assertTrue(tail.all { it.overflow && !it.merged })
        assertEquals(2, run.entries.count { it.overflow })
    }

    /** ⑦ 行末闭括号可悬挂标 hung：行内放得下，收尾 ）贴右沿悬挂。 */
    @Test
    fun `trailing close bracket hangs at line end`() {
        // 红点：闭括号未标 hung，或开括号被误判可挂，本用例红。
        val chars = "甲）".toList()
        val widths = listOf(100.0, 50.0)
        val hang = HangOut().hang(chars, widths, lineWidthPx = 150.0)
        assertEquals(1, hang.hungCount)
        assertEquals(0, hang.pushbackCount)
        assertTrue(hang.entries.last().hung)
        assertFalse(hang.entries.first().hung)
    }

    /** ⑧ 悬挂量上限注入生效：上限放宽到后缀宽即可挂，收紧到挂不动则不挂。 */
    @Test
    fun `injected hang cap takes effect`() {
        // 红点：注入上限被忽略，始终按缺省挂，本用例红。
        val chars = "甲乙）".toList()
        val widths = listOf(100.0, 100.0, 50.0)
        // 放宽：挂掉 50 后 200 ≤ 220，闭括号可挂。
        val loose = HangOut(maxHangPx = 50.0).hang(chars, widths, lineWidthPx = 220.0)
        assertEquals(1, loose.hungCount)
        // 收紧：只让挂 10，挂完 240 仍超 220，闭括号不挂。
        val tight = HangOut(maxHangPx = 10.0).hang(chars, widths, lineWidthPx = 220.0)
        assertEquals(0, tight.hungCount)
    }

    /** ⑨ 不可悬挂回退标 pushback：悬挂量不足时上一字回退下行。 */
    @Test
    fun `insufficient hang falls back with pushback on previous char`() {
        // 红点：挂不动时未标 pushback，或回退标到闭括号自身，本用例红。
        val chars = "甲乙）".toList()
        val widths = listOf(100.0, 100.0, 50.0)
        val hang = HangOut(maxHangPx = 10.0).hang(chars, widths, lineWidthPx = 220.0)
        assertEquals(0, hang.hungCount)
        assertEquals(1, hang.pushbackCount)
        val pushback = hang.entries.single { it.pushback }
        assertEquals(1, pushback.index)
        assertEquals('乙', pushback.char)
    }

    /** ⑩ 统计与输入一致：字数 / 原始宽 / 挤压宽 / 节省宽 / 四类次数逐项对账。 */
    @Test
    fun `stats match the input run and hang result`() {
        // 红点：统计计数与条目实际标记对不上，或节省宽算错，本用例红。
        val run = PressRun().press("甲，！".toList(), fullWidth)
        val hang = HangOut().hang("甲，！".toList(), listOf(100.0, 50.0, 40.0), lineWidthPx = 300.0)
        val stats = PressStats.assemble(run, hang)

        assertEquals(3, stats.charCount)
        assertEquals(300.0, stats.originalWidthPx, 1e-9)
        assertEquals(190.0, stats.squeezedWidthPx, 1e-9)
        assertEquals(110.0, stats.savedWidthPx, 1e-9)
        assertEquals(0, stats.clampedCount)
        assertEquals(0, stats.overflowCount)
        assertEquals(0, stats.hungCount)
        assertEquals(0, stats.pushbackCount)
    }

    /** ⑪ 挤压后总宽不超过原总宽：混合句读行挤压宽 ≤ 原始宽。 */
    @Test
    fun `squeezed total width never exceeds original total`() {
        // 红点：挤压后反而更宽（比表配错或叠格口径错），本用例红。
        val line = "甲乙，。！？；：".toList()
        val run = PressRun().press(line, fullWidth)
        assertTrue(run.squeezedWidthPx <= run.originalWidthPx)
        val stats = PressStats.assemble(run, HangOut().hang(line, emptyList(), lineWidthPx = 1000.0))
        assertTrue(stats.squeezedWidthPx <= stats.originalWidthPx)
        assertTrue(stats.savedWidthPx >= 0.0)
    }

    /** 附：空行不崩，统计归零；连击上限 ≤0 回落缺省 3。 */
    @Test
    fun `empty line and non positive combo limit stay safe`() {
        // 红点：空行抛异常，或 ≤0 上限把叠格关死，本用例红。
        val empty = PressRun().press(emptyList(), fullWidth)
        assertEquals(0, empty.charCount)
        assertEquals(0.0, empty.squeezedWidthPx, 1e-9)
        val emptyHang = HangOut().hang(emptyList(), emptyList(), lineWidthPx = 100.0)
        assertEquals(0, emptyHang.hungCount)
        assertEquals(0, emptyHang.pushbackCount)

        val fallback = PressRun(comboLimit = 0).press("！！！".toList(), fullWidth)
        assertEquals(1, fallback.entries.size)
    }
}
