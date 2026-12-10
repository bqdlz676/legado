package io.legado.app.core.a2.fold2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * fold2 三件（Folder2 / Model / FoldStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：管线顺序固定为全半角 → 大小写 → 兼容简化；
 * 工序留痕；空白压实成归一键；表外私用码点透传记 ASSUMED；超长截断记 CLAMPED；
 * 空串记 INVALID；统计分项对账。
 */
class Fold2Test {

    /** 正常：ASCII 大写折成小写，工序留 CASE_FOLD。 */
    @Test
    fun asciiCaseFold() {
        val token = Folder2.fold("AbC")
        assertEquals("abc", token.folded)
        assertTrue(FoldStep2.CASE_FOLD in token.steps)
        assertEquals(FoldMark2.PLAIN, token.mark)
    }

    /** 正常：ß 大小写折叠展开为 ss。 */
    @Test
    fun sharpSToSs() {
        assertEquals("ss", Folder2.caseFold("ß"))
        assertEquals("ss", Folder2.fold("ß").folded)
    }

    /** 正常：全角数字 １２ 归一为半角 12，工序留 WIDTH_NORM。 */
    @Test
    fun fullwidthDigitToHalf() {
        assertEquals("12", Folder2.normalizeWidth("１２"))
        val token = Folder2.fold("１２")
        assertEquals("12", token.folded)
        assertTrue(FoldStep2.WIDTH_NORM in token.steps)
    }

    /** 正常：全角字母 Ａ 先折半角成 A，再小写化为 a。 */
    @Test
    fun fullwidthLetterToHalf() {
        assertEquals("a", Folder2.fold("Ａ").folded)
    }

    /** 边界：表意空格 U+3000 折成普通半角空格。 */
    @Test
    fun ideographicSpaceToAscii() {
        assertEquals("中 文", Folder2.normalizeWidth("中　文"))
    }

    /** 正常：连字 ﬁ（U+FB01）兼容分解展开为 fi，工序留 COMPAT_SIMPLIFY。 */
    @Test
    fun ligatureFiToFi() {
        assertEquals("fi", Folder2.compatSimplify("ﬁ"))
        val token = Folder2.fold("ﬁ")
        assertEquals("fi", token.folded)
        assertTrue(FoldStep2.COMPAT_SIMPLIFY in token.steps)
    }

    /** 边界：不换行空格 U+00A0 归位为普通空格。 */
    @Test
    fun nbspToSpace() {
        assertEquals("a b", Folder2.compatSimplify("a\u00A0b"))
    }

    /** 正常：ＡｂＣ 走完整管线归一成 abc。 */
    @Test
    fun combinedPipeline() {
        assertEquals("abc", Folder2.fold("ＡｂＣ").folded)
    }

    /** 边界：归一键把连续空白压实为单空格并去首尾。 */
    @Test
    fun whitespaceCollapseKey() {
        val key = Folder2.foldKey("a  b\tc")
        assertEquals("a b c", key.key)
    }

    /** 正常：归一键码点序列回源断言 [97, 98]。 */
    @Test
    fun keyCodepoints() {
        val key = Folder2.foldKey("Ab")
        assertEquals(listOf(97, 98), key.codepoints)
    }

    /** 正常：工序序列按管线先后排列，只留实际改动的步骤。 */
    @Test
    fun tokenStepsTrackStages() {
        val token = Folder2.fold("ＡｂＣ")
        assertEquals(listOf(FoldStep2.WIDTH_NORM, FoldStep2.CASE_FOLD), token.steps)
    }

    /** 边界：私用区 U+E000 落在折叠表之外，原样透传，记 ASSUMED。 */
    @Test
    fun passthroughPrivateUseAssumed() {
        val token = Folder2.fold("\uE000")
        assertEquals("\uE000", token.folded)
        assertEquals(FoldMark2.ASSUMED, token.mark)
    }

    /** 非法：空串不生成折叠键，回执记 INVALID。 */
    @Test
    fun emptyInvalid() {
        assertEquals(FoldMark2.INVALID, Folder2.fold("").mark)
        val key = Folder2.foldKey("")
        assertEquals("", key.key)
        assertEquals(FoldMark2.INVALID, key.mark)
    }

    /** 边界：折叠结果超出长度上限，截断到上限长度，记 CLAMPED。 */
    @Test
    fun keyLengthClamped() {
        val token = Folder2.fold("abcdef", maxKeyLength = 3)
        assertEquals("abc", token.folded)
        assertEquals(FoldMark2.CLAMPED, token.mark)
    }

    /** 边界：累加器对账工序分项 / 三态分桶；Empty 基线等值。 */
    @Test
    fun snapshotRecorderAndEmpty() {
        val recorder = FoldStats2Recorder()
        recorder.recordToken(Folder2.fold("中文"))
        recorder.recordToken(Folder2.fold(""))
        recorder.recordToken(Folder2.fold("\uE000"))
        val stats = recorder.snapshot()
        assertEquals(3, stats.rounds)
        assertEquals(3, stats.charCount)
        assertEquals(1, stats.assumedCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(0, stats.clampedCount)
        assertEquals(FoldStats2.Empty, FoldStats2.snapshot(0, 0, 0, 0, 0, 0, 0, 0))
    }
}
