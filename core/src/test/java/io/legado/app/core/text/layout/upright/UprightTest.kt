package io.legado.app.core.text.layout.upright

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 竖排中西文 / 数字旋转与占格单测（纯 JVM，只用 org.junit）。
 *
 * 夹具列距 40px；每条用例标注改坏哪条生产规则会让它红。
 */
class UprightTest {

    private val pitch: Float = 40f

    /** ① 未知字符判 invalid，归 PUNCT 并标 assumed。 */
    @Test
    fun `unknown char falls back to punct invalid assumed`() {
        // 改坏：未知符号被自造类别或漏标 invalid/assumed → 本用例红。
        val result = Classify.classify("😀", pitch)
        assertEquals(1, result.runs.size)
        val run = result.runs.first()
        assertEquals(RunKind.PUNCT, run.kind)
        assertTrue(run.invalid)
        assertTrue(run.assumed)
    }

    /** ② 空文本判 invalid 跳过：工厂返回 null，不进片段序列。 */
    @Test
    fun `empty text is skipped`() {
        // 改坏：空串仍造片段或抛错 → 本用例红。
        val run = Run.create("", RunKind.PUNCT, 10f, pitch, halfWidth = false)
        assertNull(run)
    }

    /** ③ lengthPx ≤0 回落字符数 × 列距，并标 assumed。 */
    @Test
    fun `missing length falls back to count times pitch`() {
        // 改坏：缺测宽度保留 0 / 负宽，或不标 assumed → 本用例红。
        val run = assertNotNull(Run.create("abc", RunKind.LATIN, 0f, pitch, halfWidth = true))
        assertEquals(120f, run.lengthPx, 1e-6f)
        assertTrue(run.assumed)
        assertFalse(run.invalid)

        val negative = assertNotNull(Run.create("漢", RunKind.HAN, -1f, pitch, halfWidth = false))
        assertEquals(40f, negative.lengthPx, 1e-6f)
        assertTrue(negative.assumed)
    }

    /** ④ 切出同 kind 连续片段，全角与半角分开。 */
    @Test
    fun `classify splits same kind and separates full half width`() {
        // 改坏：全半角合并成一段，或相邻不同类未切开 → 本用例红。
        val result = Classify.classify("A１漢！", pitch)
        assertEquals(4, result.runs.size)
        assertEquals(
            listOf(RunKind.LATIN, RunKind.DIGIT, RunKind.HAN, RunKind.PUNCT),
            result.runs.map { it.kind },
        )
        assertEquals(
            listOf(true, false, false, false),
            result.runs.map { it.halfWidth },
        )

        // 同类全半角相邻也必须切开：半角 A 与全角 ａ 各成一段。
        val mixed = Classify.classify("Aａ", pitch)
        assertEquals(2, mixed.runs.size)
        assertTrue(mixed.runs[0].halfWidth)
        assertFalse(mixed.runs[1].halfWidth)
    }

    /** ⑤ 片段数超上限标 overCap，但仍切完所有片段。 */
    @Test
    fun `over cap is marked but splitting finishes`() {
        // 改坏：超上限截断片段，或漏标 overCap → 本用例红。
        val result = Classify.classify("A１漢！", pitch, cap = 2)
        assertTrue(result.overCap)
        assertEquals(4, result.runs.size)
    }

    /** ⑥ UPRIGHT 口径全部直立。 */
    @Test
    fun `upright mode keeps everything upright`() {
        // 改坏：UPRIGHT 下任何片段被标 rotated → 本用例红。
        val samples = listOf(
            assertNotNull(Run.create("Ab", RunKind.LATIN, 80f, pitch, halfWidth = true)),
            assertNotNull(Run.create("12", RunKind.DIGIT, 80f, pitch, halfWidth = true)),
            assertNotNull(Run.create("漢", RunKind.HAN, 40f, pitch, halfWidth = false)),
        )
        samples.forEach { run ->
            assertFalse(Rotate.rotate(run, RotateMode.UPRIGHT).rotated)
        }
    }

    /** ⑦ ROTATE90 只转半角 LATIN / DIGIT，汉字与全角、标点直立。 */
    @Test
    fun `rotate90 lays down only half latin and digit`() {
        // 改坏：汉字 / 全角 / 标点被转，或半角西文数字没转 → 本用例红。
        val halfLatin = assertNotNull(Run.create("Ab", RunKind.LATIN, 80f, pitch, halfWidth = true))
        val halfDigit = assertNotNull(Run.create("12", RunKind.DIGIT, 80f, pitch, halfWidth = true))
        val han = assertNotNull(Run.create("漢", RunKind.HAN, 40f, pitch, halfWidth = false))
        val fullDigit = assertNotNull(Run.create("１", RunKind.DIGIT, 40f, pitch, halfWidth = false))
        val punct = assertNotNull(Run.create("！", RunKind.PUNCT, 40f, pitch, halfWidth = false))

        assertTrue(Rotate.rotate(halfLatin, RotateMode.ROTATE90).rotated)
        assertTrue(Rotate.rotate(halfDigit, RotateMode.ROTATE90).rotated)
        assertFalse(Rotate.rotate(han, RotateMode.ROTATE90).rotated)
        assertFalse(Rotate.rotate(fullDigit, RotateMode.ROTATE90).rotated)
        assertFalse(Rotate.rotate(punct, RotateMode.ROTATE90).rotated)
    }

    /** ⑧ AUTO 按长度阈值取舍，取舍片段标 autoChosen。 */
    @Test
    fun `auto chooses by threshold and marks autoChosen`() {
        // 改坏：阈值两侧取舍颠倒，或 autoChosen 漏标 → 本用例红。
        val short = assertNotNull(Run.create("1", RunKind.DIGIT, 40f, pitch, halfWidth = true))
        val long = assertNotNull(Run.create("12", RunKind.DIGIT, 80f, pitch, halfWidth = true))
        val han = assertNotNull(Run.create("漢", RunKind.HAN, 40f, pitch, halfWidth = false))

        val shortDecision = Rotate.rotate(short, RotateMode.AUTO)
        assertFalse(shortDecision.rotated)
        assertTrue(shortDecision.autoChosen)

        val longDecision = Rotate.rotate(long, RotateMode.AUTO)
        assertTrue(longDecision.rotated)
        assertTrue(longDecision.autoChosen)

        val hanDecision = Rotate.rotate(han, RotateMode.AUTO)
        assertFalse(hanDecision.rotated)
        assertFalse(hanDecision.autoChosen)
    }

    /** ⑨ 汉字被要求旋转判 invalid，拒绝并保持直立。 */
    @Test
    fun `han rotation request is refused upright`() {
        // 改坏：汉字被标 rotated，或拒绝漏标 invalid → 本用例红。
        val han = assertNotNull(Run.create("漢", RunKind.HAN, 40f, pitch, halfWidth = false))
        val refused = Rotate.rotate(han, RotateMode.ROTATE90, forceRotate = true)
        assertTrue(refused.invalid)
        assertFalse(refused.rotated)
    }

    /** ⑩ fit 给 oneColumn；超列标 overColumn 且切点落在码点边界；avail ≤0 判 invalid 不切。 */
    @Test
    fun `fit reports one column over column cut boundary and invalid availability`() {
        // 改坏：单列漏标、超列漏标、切点劈进代理对、可用列数 ≤0 仍造切点 → 本用例红。
        val shortLatin = Rotate.rotate(
            assertNotNull(Run.create("Ab", RunKind.LATIN, 30f, pitch, halfWidth = true)),
            RotateMode.ROTATE90,
        )
        val oneCol = Fit.fit(shortLatin, availColsPx = 3, colPitchPx = pitch)
        assertEquals(1, oneCol.cols)
        assertTrue(oneCol.oneColumn)
        assertFalse(oneCol.overColumn)
        assertNull(oneCol.cutAt)

        val upright = Rotate.rotate(
            assertNotNull(Run.create("abcde", RunKind.LATIN, 200f, pitch, halfWidth = true)),
            RotateMode.UPRIGHT,
        )
        val over = Fit.fit(upright, availColsPx = 2, colPitchPx = pitch)
        assertEquals(5, over.cols)
        assertTrue(over.overColumn)
        assertEquals(2, over.cutAt)
        assertEquals("ab", "abcde".substring(0, Fit.offsetAt("abcde", assertNotNull(over.cutAt))))

        // 含代理对：切点取 1 个码点，UTF-16 偏移不得落到代理对中间。
        val emoji = Rotate.rotate(
            assertNotNull(Run.create("a😀b", RunKind.LATIN, 120f, pitch, halfWidth = true)),
            RotateMode.UPRIGHT,
        )
        val emojiOver = Fit.fit(emoji, availColsPx = 1, colPitchPx = pitch)
        assertTrue(emojiOver.overColumn)
        assertEquals(1, emojiOver.cutAt)
        assertEquals(1, Fit.offsetAt("a😀b", assertNotNull(emojiOver.cutAt)))
        assertEquals("a", "a😀b".substring(0, Fit.offsetAt("a😀b", assertNotNull(emojiOver.cutAt))))

        val invalid = Fit.fit(upright, availColsPx = 0, colPitchPx = pitch)
        assertTrue(invalid.invalid)
        assertFalse(invalid.overColumn)
        assertNull(invalid.cutAt)
    }

    /** ⑪ 统计口径与输入逐项一致。 */
    @Test
    fun `stats snapshot matches inputs`() {
        // 改坏：任一计数漏记 / 串类，或平均、极值算错 → 本用例红。
        val stats = UprightStats()
        val classified = Classify.classify("Ab12漢！", pitch)
        classified.runs.forEach { stats.recordRun(it) }
        if (classified.overCap) stats.recordOverCap()

        val rotated = classified.runs.map { Rotate.rotate(it, RotateMode.AUTO) }
        rotated.forEach { stats.recordRotate(it) }
        rotated.forEach { stats.recordFit(Fit.fit(it, availColsPx = 2, colPitchPx = pitch)) }

        val snap = stats.snapshot()
        assertEquals(classified.runs.size, snap.totalRuns)
        assertEquals(1, snap.hanRuns)
        assertEquals(1, snap.latinRuns)
        assertEquals(1, snap.digitRuns)
        assertEquals(1, snap.punctRuns)
        assertEquals(0, snap.overCap)
        assertEquals(classified.runs.count { it.assumed }, snap.assumed)
        assertTrue(snap.autoChosen >= 1)
        assertTrue(snap.rotatedCount >= 1)
        assertEquals(2, snap.maxCols)
        assertEquals(1.5, snap.avgCols, 1e-9)
    }
}
