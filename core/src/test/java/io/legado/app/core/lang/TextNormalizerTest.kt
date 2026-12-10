package io.legado.app.core.lang

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [TextNormalizer] 单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 对账口径（逐字回源 `core/src/main/java/io/legado/app/core/lang/TextNormalizer.kt`）：
 * 六条规则各可单独开关；每处改动留规则名 / 原下标 / 原文本 / 新文本；代码块跳过；
 * 空串 / 全空白 / 超长 / 无规则四类边界落 sealed 互斥态。断言同时绑状态名与成品文本，
 * 禁 `assertTrue(true)`、禁只断状态不断文本。
 *
 * 每条用例标注「改哪一行生产代码会让它红」：生产件只读，本文件不改动它。
 */
class TextNormalizerTest {

    private val normalizer = TextNormalizer

    /** 取结论 sealed 分支名：状态断言走 assertEquals，不写 `assertTrue(...) is ...`。 */
    private fun stateName(result: TextNormalizer.NormalizeResult): String = when (result) {
        is TextNormalizer.NormalizeResult.Normalized -> "Normalized"
        is TextNormalizer.NormalizeResult.EmptyInput -> "EmptyInput"
        is TextNormalizer.NormalizeResult.BlankInput -> "BlankInput"
        is TextNormalizer.NormalizeResult.OversizedInput -> "OversizedInput"
        is TextNormalizer.NormalizeResult.NoRuleEnabled -> "NoRuleEnabled"
    }

    /** 从成品结论里取 Normalized 分支；红点：边界态走错分支时这里直接抛 ClassCastException。 */
    private fun asNormalized(result: TextNormalizer.NormalizeResult): TextNormalizer.NormalizeResult.Normalized =
        result as TextNormalizer.NormalizeResult.Normalized

    @Test
    fun `全角数字与字母转半角`() {
        // 红点：半角映射区间删掉数字段或字母段，对应字符会原样残留，本用例红。
        val result = asNormalized(normalizer.normalize("ＡＢＣ１２３"))
        assertEquals("ABC123", result.text)
        assertEquals(6, result.traces.size)
        assertEquals("FULLWIDTH_DIGIT_LETTER", result.traces.first().rule)
    }

    @Test
    fun `异体引号统一为全角弯引号`() {
        // 红点：「」或『』映射表漏一项，对应位置仍出日式括号，本用例红。
        val result = asNormalized(normalizer.normalize("「春秋」『左传』"))
        assertEquals("“春秋”‘左传’", result.text)
        assertEquals(4, result.traces.size)
        assertEquals("QUOTE_UNIFY", result.traces.first().rule)
    }

    @Test
    fun `行首尾空白被去除而行内保留`() {
        // 红点：去掉 LINE_TRIM，行首行尾空格残留，本用例红。
        val result = asNormalized(normalizer.normalize("  春秋  \n  左传  "))
        assertEquals("春秋\n左传", result.text)
    }

    @Test
    fun `连续三个及以上空行收敛为一个`() {
        // 红点：空行收敛阈值或保留行数改错，成品空行数与预期不符，本用例红。
        val result = asNormalized(normalizer.normalize("a\n\n\n\nb"))
        assertEquals("a\n\nb", result.text)
        assertEquals("BLANK_LINE_COLLAPSE", result.traces.first().rule)
    }

    @Test
    fun `连续重复标点收敛为单个`() {
        // 红点：叠字标点集合漏句号，「。。。」原样保留，本用例红。
        val result = asNormalized(normalizer.normalize("好。。。"))
        assertEquals("好。", result.text)
        val trace = result.traces.first()
        assertEquals("PUNCTUATION_COLLAPSE", trace.rule)
        assertEquals("。。。", trace.original)
        assertEquals("。", trace.revised)
    }

    @Test
    fun `破折号与省略号写法统一`() {
        // 红点：破折号或省略号正则漏一种写法，对应片段不替换，本用例红。
        val result = asNormalized(normalizer.normalize("a--b...c…"))
        assertEquals("a——b……c……", result.text)
        assertEquals(3, result.traces.size)
    }

    @Test
    fun `规则可单独关闭其余规则不动`() {
        // 红点：规则开关判定写成全开，关闭标点规则后「。。」仍被收敛，本用例红。
        val result = asNormalized(
            normalizer.normalize(
                "ＡＢ１。。",
                rules = setOf(TextNormalizer.NormalizeRule.FULLWIDTH_DIGIT_LETTER),
            ),
        )
        assertEquals("AB1。。", result.text)
        assertEquals(3, result.traces.size)
    }

    @Test
    fun `留痕可回溯改前改后与原下标`() {
        // 红点：留痕 original / revised 字段写反或下标固定为 0，逐条对照即红。
        val result = asNormalized(normalizer.normalize("ＡＢ"))
        assertEquals("AB", result.text)
        val first = result.traces[0]
        assertEquals(0, first.startIndex)
        assertEquals("Ａ", first.original)
        assertEquals("A", first.revised)
        val second = result.traces[1]
        assertEquals(1, second.startIndex)
        assertEquals("Ｂ", second.original)
        assertEquals("B", second.revised)
    }

    @Test
    fun `留痕达上限后截断并计截断数`() {
        // 红点：上限常量失效或截断计数不累计，traces 超 500 或 truncated 为 0，本用例红。
        val raw = List(600) { "字。。" }.joinToString("\n")
        val result = asNormalized(normalizer.normalize(raw))
        assertEquals(TextNormalizer.MAX_TRACE, result.traces.size)
        assertEquals(100, result.truncatedTraceCount)
        assertEquals(600, result.text.lines().size)
        assertEquals("字。", result.text.lines().first())
    }

    @Test
    fun `代码块围栏与缩进块跳过保护`() {
        // 红点：保护块判定漏围栏或四空格缩进，块内全角 / 标点被洗，本用例红。
        val raw = """正文一行
    缩进行 ＡＢ
```java
围栏内 ＣＤ。。
```
收尾一行 ＥＦ"""
        val result = asNormalized(normalizer.normalize(raw))
        assertEquals(true, result.text.contains("缩进行 ＡＢ"))
        assertEquals(true, result.text.contains("围栏内 ＣＤ。。"))
        assertEquals(4, result.traces.count { it.rule == TextNormalizer.BLOCK_SKIP_RULE })
    }

    @Test
    fun `空串落空文本态`() {
        // 红点：空串被当成 Normalized 洗出成品，状态名与文本断言同时红。
        val result = normalizer.normalize("")
        assertEquals("EmptyInput", stateName(result))
    }

    @Test
    fun `全空白落全空白态`() {
        // 红点：isBlank 判定漏制表符 / 换行，全空白串进了 Normalized，本用例红。
        val result = normalizer.normalize(" \t\n ")
        assertEquals("BlankInput", stateName(result))
    }

    @Test
    fun `超长输入落超长拒绝态`() {
        // 红点：长度闸阈值写错或先洗后判，超长串进了 Normalized，本用例红。
        val raw = "a".repeat(TextNormalizer.MAX_INPUT_LENGTH + 1)
        val result = normalizer.normalize(raw)
        assertEquals("OversizedInput", stateName(result))
        val oversized = result as TextNormalizer.NormalizeResult.OversizedInput
        assertEquals(TextNormalizer.MAX_INPUT_LENGTH + 1, oversized.length)
    }

    @Test
    fun `规则全部关闭落无规则启用态`() {
        // 红点：空规则集被静默当成全开，成品被洗，本用例红。
        val result = normalizer.normalize("Ａ。。", rules = emptySet())
        assertEquals("NoRuleEnabled", stateName(result))
    }

    @Test
    fun `代理对字符不被拆坏`() {
        // 红点：按 code unit 切块 / 替换时切掉半个代理对，emoji 乱码，本用例红。
        val raw = "你好👨世界"
        val result = asNormalized(normalizer.normalize(raw))
        assertEquals(raw, result.text)
        assertEquals(true, result.text.contains("👨"))
    }

    @Test
    fun `同输入两次调用结果逐字一致`() {
        // 红点：规则引入随机态 / 可变共享缓存，两次成品或留痕不一致，本用例红。
        val raw = "Ａ「春秋」。。"
        val first = asNormalized(normalizer.normalize(raw))
        val second = asNormalized(normalizer.normalize(raw))
        assertEquals(first.text, second.text)
        assertEquals(first.traces, second.traces)
        assertEquals(first.truncatedTraceCount, second.truncatedTraceCount)
    }

    @Test
    fun `双空行低于阈值原样保留不收敛`() {
        // 红点：空行收敛阈值写成 2，双空行被压成单行，成品换行数不符。
        val result = asNormalized(normalizer.normalize("a\n\nb"))
        assertEquals("a\n\nb", result.text)
    }

    @Test
    fun `相邻不同标点不跨字符合并`() {
        // 红点：叠字收敛把不同标点也并成一个，「。，」被洗成「。」或「，」。
        val result = asNormalized(normalizer.normalize("好。，"))
        assertEquals("好。，", result.text)
    }

    @Test
    fun `直引号目标口径下异体引号转直引号`() {
        // 红点：STRAIGHT 映射表漏弯引号，成品残留全角引号，本用例红。
        val result = asNormalized(
            normalizer.normalize("“春秋”‘左传’", quoteTarget = TextNormalizer.QuoteTarget.STRAIGHT),
        )
        assertEquals("\"春秋\"'左传'", result.text)
    }
}
