package io.legado.app.core.text.layout.squeeze

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 竖排行内挤压 / 整段让行 / 断点回退 / 残余对齐内核单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：挤压四档与非法兜底、让行三档、断点优先级与逐字还原、
 * 残余三档、统计与输入一致。每条用例标注「改坏哪条规则会让它红」。
 * 本文件不改生产件，不跑本地编译；标点身份由 marks 注入，本层不猜。
 */
class SqueezeKernelTest {

    private val marks = setOf('，', '。', '：')

    /** ① 放得下不压：所需宽 ≤ 剩余宽标 Fits，不出压后宽度。 */
    @Test
    fun `fits when content already fits`() {
        // 红点：放得下仍走挤压，或把 Fits 误判成 TooMuch，本用例红。
        assertTrue(Press.press(300.0, 300.0, 100.0, 60.0) is PressVerdict.Fits)
        assertTrue(Press.press(250.0, 300.0, 100.0, 60.0) is PressVerdict.Fits)
    }

    /** ② 压后每字 ≥ 可读下限标 Pressed，并给压后每字宽。 */
    @Test
    fun `pressed keeps per char above readable floor`() {
        // 红点：压后宽算错，或跌破下限仍判 Pressed，本用例红。
        val verdict = Press.press(400.0, 300.0, 100.0, 60.0)
        assertTrue(verdict is PressVerdict.Pressed)
        val pressed = verdict as PressVerdict.Pressed
        assertEquals(100.0, pressed.originalPerCharPx, 1e-9)
        assertEquals(75.0, pressed.pressedPerCharPx, 1e-9)
        assertEquals(4, pressed.charCount)
        assertTrue(pressed.pressedPerCharPx >= 60.0)
    }

    /** ③ 压后低于可读下限判 TooMuch，不许压到不可读。 */
    @Test
    fun `too much when pressed below readable floor`() {
        // 红点：跌破下限仍出 Pressed 宽度，本用例红。
        val verdict = Press.press(400.0, 200.0, 100.0, 60.0)
        assertTrue(verdict is PressVerdict.TooMuch)
    }

    /** ④ 单字宽 / 下限 ≤0 判 Invalid；剩余宽 ≤0 判 NoRoom。 */
    @Test
    fun `invalid dimensions and no room are distinguished`() {
        // 红点：非法宽被当成 NoRoom，或无剩余宽被当成 Invalid，本用例红。
        assertTrue(Press.press(400.0, 300.0, 0.0, 60.0) is PressVerdict.Invalid)
        assertTrue(Press.press(400.0, 300.0, 100.0, 0.0) is PressVerdict.Invalid)
        assertTrue(Press.press(400.0, 0.0, 100.0, 60.0) is PressVerdict.NoRoom)
    }

    /** ⑤ 段长 ≤ 剩余宽标 Inline，留在本行排完。 */
    @Test
    fun `inline when segment within remainder`() {
        // 红点：段短于剩余宽仍判让行，本用例红。
        assertTrue(Give.give(100.0, 120.0, 400.0) is GiveVerdict.Inline)
    }

    /** ⑥ 段长超剩余但 ≤ 一整行标 GiveLine，整段挪下一行。 */
    @Test
    fun `give line when segment over remainder but within whole line`() {
        // 红点：可整段下沉的段被判 MustPress 硬挤，本用例红。
        assertTrue(Give.give(200.0, 120.0, 400.0) is GiveVerdict.GiveLine)
    }

    /** ⑦ 段长超一整行标 MustPress，让行无用只能挤压。 */
    @Test
    fun `must press when segment over whole line`() {
        // 红点：超整行仍判 GiveLine，会陷入行间反复下推，本用例红。
        assertTrue(Give.give(500.0, 120.0, 400.0) is GiveVerdict.MustPress)
        assertTrue(Give.give(500.0, 120.0, 0.0) is GiveVerdict.Invalid)
    }

    /** ⑧ 断点优先级：标点后 > 最后空格 > 硬切。 */
    @Test
    fun `break prefers punctuation then space then hard cut`() {
        val text = "a，b cdef"
        val punct = Break.breakAt(text, 35.0, 10.0, marks)
        assertTrue(punct is BreakVerdict.PunctBreak)
        assertEquals("a，", punct.head)
        assertEquals("b cdef", punct.tail)

        val spaced = Break.breakAt(text, 45.0, 10.0, emptySet())
        assertTrue(spaced is BreakVerdict.SpaceBreak)
        assertEquals("a，b ", spaced.head)
        assertEquals("cdef", spaced.tail)

        val hard = Break.breakAt("abcdef", 35.0, 10.0, marks)
        assertTrue(hard is BreakVerdict.HardBreak)
        assertEquals("abc", hard.head)
        assertEquals("def", hard.tail)
    }

    /** ⑨ 断点两段拼接逐字等于原文，断点位置等于首段长度。 */
    @Test
    fun `break splice equals original verbatim`() {
        // 红点：断点丢字 / 添字 / 空格错位，拼接不等原文，本用例红。
        val cases = listOf(
            "关关雎鸠，在河之洲。窈窕淑女",
            "plain words with spaces inside",
            "无空格无标点的一串汉字",
            "短",
        )
        for (text in cases) {
            for (room in listOf(15.0, 35.0, 95.0)) {
                val verdict = Break.breakAt(text, room, 10.0, marks)
                assertTrue(verdict !is BreakVerdict.Empty || text.isEmpty())
                assertEquals(text, verdict.head + verdict.tail)
                assertEquals(verdict.head.length, verdict.at)
            }
        }
        // 一行放不下一个字：整段下沉，不出断点。
        assertTrue(Break.breakAt("字", 5.0, 10.0, marks) is BreakVerdict.Empty)
    }

    /** ⑩ 残余小于容差标 Flush；压过标 Spread；未压标 Ragged。 */
    @Test
    fun `residue flush spread ragged by tolerance and press state`() {
        // 红点：容差内残余被拉匀，或未压末行被强行撑满，本用例红。
        assertTrue(
            Residue.residue(PressVerdict.Fits, ResidueSpec(0.2)) is ResidueVerdict.Flush
        )
        val spread = Residue.residue(
            PressVerdict.Pressed(100.0, 75.0, 4), ResidueSpec(2.0),
        )
        assertTrue(spread is ResidueVerdict.Spread)
        assertEquals(2.0, (spread as ResidueVerdict.Spread).residuePx, 1e-9)

        val ragged = Residue.residue(PressVerdict.Fits, ResidueSpec(2.0))
        assertTrue(ragged is ResidueVerdict.Ragged)
        assertEquals(2.0, (ragged as ResidueVerdict.Ragged).residuePx, 1e-9)
    }

    /** ⑪ 统计与录入一致：各档次数、平均压缩量、被让行段数、硬断次数。 */
    @Test
    fun `stats match recorded verdicts`() {
        // 红点：某档计数漂移，平均压缩量被未压行稀释，或让行 / 硬断数漏记，本用例红。
        val stats = SqueezeStats()
        stats.record(
            PressVerdict.Pressed(100.0, 75.0, 4),
            GiveVerdict.GiveLine,
            BreakVerdict.PunctBreak("a，", "b", 2),
            ResidueVerdict.Spread(2.0),
        )
        stats.record(
            PressVerdict.Fits,
            GiveVerdict.Inline,
            BreakVerdict.SpaceBreak("a ", "b", 2),
            ResidueVerdict.Flush,
        )
        stats.record(
            PressVerdict.TooMuch,
            GiveVerdict.MustPress,
            BreakVerdict.HardBreak("abc", "def", 3),
            ResidueVerdict.Ragged(2.0),
        )

        val snap = stats.snapshot()
        assertEquals(3, snap.lineCount)
        assertEquals(1, snap.fitsCount)
        assertEquals(1, snap.pressedCount)
        assertEquals(1, snap.tooMuchCount)
        assertEquals(0, snap.noRoomCount)
        assertEquals(0, snap.invalidCount)
        assertEquals(1, snap.inlineCount)
        assertEquals(1, snap.giveLineCount)
        assertEquals(1, snap.mustPressCount)
        assertEquals(1, snap.punctBreakCount)
        assertEquals(1, snap.spaceBreakCount)
        assertEquals(1, snap.hardBreakCount)
        assertEquals(0, snap.emptyCount)
        assertEquals(1, snap.flushCount)
        assertEquals(1, snap.spreadCount)
        assertEquals(1, snap.raggedCount)
        assertEquals(25.0, snap.averageCompressPx, 1e-9)
        assertEquals(1, snap.givenLineCount)
        assertEquals(1, snap.hardBreakCount)
    }
}
