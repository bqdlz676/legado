package io.legado.app.core.text.layout.hyphen

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [Rule] 断点裁决单测：两侧不足下限判 tooShort；首字母大写 cut==1 判 capGuard；
 * 自带连字符处断标 native 且优先；上一行已断再断判 doubleBreak；合法位置放行。
 */
class RuleTest {

    private val spec = Rule.Spec()

    /** ③任一侧字母数低于下限（默认 2）判 tooShort；越界 cut 同样归 tooShort。 */
    @Test
    fun `side letters below floor verdict tooShort`() {
        assertEquals(Rule.Verdict.TOO_SHORT, Rule.allowed("ab", cut = 1, spec))
        assertEquals(Rule.Verdict.TOO_SHORT, Rule.allowed("computer", cut = 0, spec))
        assertEquals(Rule.Verdict.TOO_SHORT, Rule.allowed("computer", cut = 8, spec))
    }

    /** ④cut==1 且首字母大写判 capGuard：专名起首不许被孤在断点一侧。 */
    @Test
    fun `capital initial at cut one verdict capGuard`() {
        assertEquals(Rule.Verdict.CAP_GUARD, Rule.allowed("Apple", cut = 1, spec))
    }

    /** ⑤自带连字符处断标 native；即便左侧不足下限，native 仍优先于音节规则与 tooShort。 */
    @Test
    fun `native hyphen break verdict and priority`() {
        assertEquals(Rule.Verdict.NATIVE, Rule.allowed("well-known", cut = 5, spec))
        // x-ray：左侧仅单字母，按下限本应 tooShort；复合词固有断点优先，仍判 native。
        assertEquals(Rule.Verdict.NATIVE, Rule.allowed("x-ray", cut = 2, spec))
    }

    /** ⑥上一行已断时本行再断判 doubleBreak；上一行未断的同位置放行。 */
    @Test
    fun `consecutive line break verdict doubleBreak`() {
        assertEquals(Rule.Verdict.ALLOW, Rule.allowed("computer", cut = 3, spec, prevLineBroke = false))
        assertEquals(Rule.Verdict.DOUBLE_BREAK, Rule.allowed("computer", cut = 3, spec, prevLineBroke = true))
    }

    /** 边界：下限可配置；抬高到 3 后左侧两字母的断点照样判 tooShort。 */
    @Test
    fun `floor is configurable via spec`() {
        val strict = Rule.Spec(minSide = 3)
        assertEquals(Rule.Verdict.TOO_SHORT, Rule.allowed("computer", cut = 2, strict))
    }
}
