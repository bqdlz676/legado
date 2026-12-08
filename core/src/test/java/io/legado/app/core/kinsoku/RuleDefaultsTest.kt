package io.legado.app.core.kinsoku

import io.legado.app.core.kinsoku.rule.CharClass
import io.legado.app.core.kinsoku.rule.RuleDefaults
import io.legado.app.core.kinsoku.rule.RuleMerge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 禁则集合层测试：码点分类、默认禁则成员、合并并集不丢原规则。 */
class RuleDefaultsTest {

    @Test
    fun `码点分类覆盖各类`() {
        assertEquals(CharClass.CJK, CharClass.of('中'.code))
        assertEquals(CharClass.CJK, CharClass.of('文'.code))
        assertEquals(CharClass.LATIN, CharClass.of('a'.code))
        assertEquals(CharClass.LATIN, CharClass.of('Z'.code))
        assertEquals(CharClass.DIGIT, CharClass.of('7'.code))
        assertEquals(CharClass.OPEN_PUNCT, CharClass.of('「'.code))
        assertEquals(CharClass.CLOSE_PUNCT, CharClass.of('」'.code))
        assertEquals(CharClass.SPACE, CharClass.of(' '.code))
        assertEquals(CharClass.OTHER, CharClass.of('%'.code))
    }

    @Test
    fun `默认禁则成员齐全`() {
        val rule = RuleDefaults.cjk()
        assertEquals(14, rule.noLineStart.size)
        assertEquals(5, rule.noLineEnd.size)
        assertTrue(rule.noLineStart.contains('，'.code))
        assertTrue(rule.noLineStart.contains('。'.code))
        assertTrue(rule.noLineStart.contains('—'.code))
        assertTrue(rule.noLineEnd.contains('（'.code))
        assertTrue(rule.noLineEnd.contains('《'.code))
    }

    @Test
    fun `合并并集不丢原规则`() {
        val a = RuleDefaults.cjk()
        val b = a.copy(
            noLineStart = setOf('％'.code),
            noLineEnd = setOf('〉'.code)
        )
        val merged = RuleMerge.merge(a, b)
        assertTrue(merged.noLineStart.contains('，'.code))
        assertTrue(merged.noLineStart.contains('％'.code))
        assertTrue(merged.noLineEnd.contains('《'.code))
        assertTrue(merged.noLineEnd.contains('〉'.code))
        assertEquals(a.noLineStart.size + 1, merged.noLineStart.size)
        assertEquals(a.noLineEnd.size + 1, merged.noLineEnd.size)
    }
}
