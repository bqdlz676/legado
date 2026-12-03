package io.legado.app.core.text.layout.hyphen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [Syllable] 音节候选断点单测：单音节 / 空串标 noBreak；多音节断点 ≥1 且落在元音核之间；
 * 非拉丁片段不给断点；非 ASCII 拉丁元音按同类归核。
 *
 * 用例名即行为口径；每条注释标注改坏哪条生产规则会让它红。
 */
class SyllableTest {

    private val plainVowels = setOf('a', 'e', 'i', 'o', 'u', 'y', 'A', 'E', 'I', 'O', 'U', 'Y')

    /** ①单音节词与空串：返空断点列表并标 noBreak（首尾辅音不构成核间断点）。 */
    @Test
    fun `monosyllabic and empty words yield noBreak`() {
        assertEquals(true, Syllable.breaks("book").isNoBreak)
        assertEquals(true, Syllable.breaks("strength").isNoBreak)
        assertTrue(Syllable.breaks("").isNoBreak)
        assertTrue(Syllable.breaks("bcdf").isNoBreak)
    }

    /** ②多音节词：断点数 ≥1，每个断点两侧都有元音核，且断点两侧不相邻两个元音。 */
    @Test
    fun `multi syllable breaks fall between vowel nuclei`() {
        val result = Syllable.breaks("computer")
        assertTrue(result.breaks.isNotEmpty())
        assertEquals(listOf(3, 5), result.breaks)
        for (cut in result.breaks) {
            val left = "computer".substring(0, cut)
            val right = "computer".substring(cut)
            assertTrue("左侧应有元音核", left.any { it in plainVowels })
            assertTrue("右侧应有元音核", right.any { it in plainVowels })
            val prev = "computer"[cut - 1]
            val cur = "computer"[cut]
            assertTrue("断点不得在两个元音之间", !(prev in plainVowels && cur in plainVowels))
        }
    }

    /** 边界：夹非拉丁字符时只在拉丁片段内部给断点，汉字位置不给。片段区间 [0,5) 与 [7,15)。 */
    @Test
    fun `breaks only inside latin fragments mixed with cjk`() {
        val word = "inter中文national"
        val result = Syllable.breaks(word)
        assertTrue(result.breaks.isNotEmpty())
        val latinRanges = listOf(0 until 5, 7 until word.length)
        for (cut in result.breaks) {
            assertTrue("断点两侧须落在拉丁片段内", latinRanges.any { cut - 1 in it && cut in it })
        }
    }

    /** 边界：非 ASCII 拉丁元音（é/ü）与基础元音同类归核，照样切出断点。 */
    @Test
    fun `accented latin vowels form nuclei`() {
        assertEquals(listOf(2), Syllable.breaks("café").breaks)
        assertEquals(listOf(2, 4), Syllable.breaks("résumé").breaks)
    }

    /** 边界：纯非拉丁输入不给任何断点。 */
    @Test
    fun `pure non latin input yields noBreak`() {
        assertTrue(Syllable.breaks("论语").isNoBreak)
        assertTrue(Syllable.breaks("λόγος").isNoBreak)
    }
}
