package io.legado.app.core.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [QueryNormalizer] 检索词规整单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源生产件口径：全角转半角、繁简高频映射、未收录字留痕、大小写折叠、空白压缩、
 * 首尾裁剪、英文引号短语、中文角括号短语、前缀通配、未闭合引号、空查询、词项超限、
 * 长度超限、短语与词项并存、确定性、短语内部空白不压、空短语拒绝、裸通配拒绝、
 * 中部星号按字面保留、null 兜底；每条用例标注「改坏哪条规则会红」。
 */
class QueryNormalizerTest {

    /** 取 Normalized 分支；非该态直接红，避免空断言。 */
    private fun normalized(result: QueryNormalizeResult): QueryNormalizeResult.Normalized {
        assertEquals(true, result is QueryNormalizeResult.Normalized)
        return result as QueryNormalizeResult.Normalized
    }

    /** 取 SyntaxError 分支；非该态直接红。 */
    private fun syntaxError(result: QueryNormalizeResult): QueryNormalizeResult.SyntaxError {
        assertEquals(true, result is QueryNormalizeResult.SyntaxError)
        return result as QueryNormalizeResult.SyntaxError
    }

    /** 取 Empty 分支；非该态直接红。 */
    private fun empty(result: QueryNormalizeResult): QueryNormalizeResult.Empty {
        assertEquals(true, result is QueryNormalizeResult.Empty)
        return result as QueryNormalizeResult.Empty
    }

    /** 取 Overflow 分支；非该态直接红。 */
    private fun overflow(result: QueryNormalizeResult): QueryNormalizeResult.Overflow {
        assertEquals(true, result is QueryNormalizeResult.Overflow)
        return result as QueryNormalizeResult.Overflow
    }

    /** 取普通词项；非 Term 直接红。 */
    private fun term(entry: QueryEntry): QueryEntry.Term {
        assertEquals(true, entry is QueryEntry.Term)
        return entry as QueryEntry.Term
    }

    /** 取精确短语；非 Phrase 直接红。 */
    private fun phrase(entry: QueryEntry): QueryEntry.Phrase {
        assertEquals(true, entry is QueryEntry.Phrase)
        return entry as QueryEntry.Phrase
    }

    // ---- 字符规整 ----

    /** 全角 ASCII 字母 / 数字 / 全角空格必须压成半角；改坏全角映射会红。 */
    @Test
    fun fullWidthConvertedToHalfWidth() {
        val result = normalized(QueryNormalizer.normalize("ＡＢＣ１２３"))
        assertEquals(1, result.entries.size)
        assertEquals("abc123", term(result.entries.first()).text)
    }

    /** 繁体高频字必须归简体；改坏繁简映射表会红。 */
    @Test
    fun traditionalMappedToSimplified() {
        val result = normalized(QueryNormalizer.normalize("學說 書"))
        assertEquals(listOf("学说", "书"), result.entries.map { it.text })
    }

    /** 繁简表未收录的 CJK 字保留原样，并进入 unmappedChars 留痕；改坏留痕会红。 */
    @Test
    fun unmappedCjkRetainedAndTraced() {
        val result = normalized(QueryNormalizer.normalize("龘"))
        assertEquals("龘", term(result.entries.first()).text)
        assertTrue(result.unmappedChars.contains('龘'))
    }

    /** 英文字母必须折叠为小写；改坏大小写折叠会红。 */
    @Test
    fun caseFoldedToLower() {
        val result = normalized(QueryNormalizer.normalize("Book Title"))
        assertEquals(listOf("book", "title"), result.entries.map { it.text })
    }

    /** 引号外连续空白（含制表 / 换行）压成一个分隔；改坏空白压缩会红。 */
    @Test
    fun consecutiveWhitespaceCompressed() {
        val result = normalized(QueryNormalizer.normalize("a   b\tc\nd"))
        assertEquals(listOf("a", "b", "c", "d"), result.entries.map { it.text })
    }

    /** 首尾空白必须裁掉，不得产生空词项；改坏裁剪会红。 */
    @Test
    fun leadingTrailingWhitespaceTrimmed() {
        val result = normalized(QueryNormalizer.normalize("  红楼梦  "))
        assertEquals(1, result.entries.size)
        assertEquals("红楼梦", term(result.entries.first()).text)
    }

    // ---- 语法识别 ----

    /** 英文双引号包裹为精确短语，整段作为一条目；改坏英文引号识别会红。 */
    @Test
    fun doubleQuoteFormsPhrase() {
        val result = normalized(QueryNormalizer.normalize("\"红楼梦 黛玉\""))
        assertEquals(1, result.entries.size)
        val p = phrase(result.entries.first())
        assertEquals("红楼梦 黛玉", p.text)
        assertEquals(listOf("红楼梦", "黛玉"), p.internalTerms)
    }

    /** 中文角括号「」同样包裹为精确短语；改坏角括号识别会红。 */
    @Test
    fun cornerBracketFormsPhrase() {
        val result = normalized(QueryNormalizer.normalize("「宝玉 宝钗」"))
        val p = phrase(result.entries.first())
        assertEquals("宝玉 宝钗", p.text)
        assertEquals(listOf("宝玉", "宝钗"), p.internalTerms)
    }

    /** 词项结尾 `*` 识别为前缀通配，星号不计入词面；改坏通配识别会红。 */
    @Test
    fun trailingStarIsPrefixWildcard() {
        val result = normalized(QueryNormalizer.normalize("红楼*"))
        val t = term(result.entries.first())
        assertEquals("红楼", t.text)
        assertEquals(true, t.prefixWildcard)
    }

    /** 星号出现在词面中部按普通字符保留，不视为通配；改坏会红。 */
    @Test
    fun midStarKeptLiteral() {
        val result = normalized(QueryNormalizer.normalize("a*b"))
        val t = term(result.entries.first())
        assertEquals("a*b", t.text)
        assertEquals(false, t.prefixWildcard)
    }

    /** 普通词项不是前缀通配；改坏通配标记会红。 */
    @Test
    fun plainTermNotWildcard() {
        val result = normalized(QueryNormalizer.normalize("黛玉"))
        assertEquals(false, term(result.entries.first()).prefixWildcard)
    }

    // ---- 边界四态 ----

    /** 未闭合英文双引号落语法错误态，带回溯下标；不猜意图补全。 */
    @Test
    fun unclosedDoubleQuoteIsSyntaxError() {
        val err = syntaxError(QueryNormalizer.normalize("\"红楼梦"))
        assertEquals(0, err.openingIndex)
        assertTrue(err.message.contains("双引号"))
    }

    /** 未闭合中文角括号落语法错误态，带回溯下标；改坏角括号闭合检测会红。 */
    @Test
    fun unclosedCornerBracketIsSyntaxError() {
        val err = syntaxError(QueryNormalizer.normalize("「宝玉"))
        assertEquals(0, err.openingIndex)
        assertTrue(err.message.contains("角括号"))
    }

    /** 空串输入落空查询态并带原因，不返回空 list。 */
    @Test
    fun emptyStringIsEmptyQuery() {
        val e = empty(QueryNormalizer.normalize(""))
        assertTrue(e.reason.isNotEmpty())
    }

    /** 纯空白输入（含全角空格）落空查询态；改坏空白判定会红。 */
    @Test
    fun whitespaceOnlyIsEmptyQuery() {
        val e = empty(QueryNormalizer.normalize("  　\t "))
        assertTrue(e.reason.isNotEmpty())
    }

    /** `null` 输入按空查询处理，结论字段不出现 null。 */
    @Test
    fun nullInputIsEmptyQuery() {
        val e = empty(QueryNormalizer.normalize(null))
        assertTrue(e.reason.isNotEmpty())
    }

    /** 17 个词项超 16 上限落超限态，不做静默截断。 */
    @Test
    fun termCountOverflow() {
        val raw = (1..17).joinToString(" ") { "词$it" }
        val o = overflow(QueryNormalizer.normalize(raw))
        assertEquals(OverflowKind.TERM_COUNT, o.kind)
        assertTrue(o.detail.contains("17"))
    }

    /** 原始串超 256 字符落长度超限态；改坏长度闸会红。 */
    @Test
    fun rawLengthOverflow() {
        val raw = "a".repeat(257)
        val o = overflow(QueryNormalizer.normalize(raw))
        assertEquals(OverflowKind.RAW_LENGTH, o.kind)
        assertTrue(o.detail.contains("257"))
    }

    /** 空短语（成对引号内无内容）落语法错误态；改坏空短语拒绝会红。 */
    @Test
    fun emptyPhraseIsSyntaxError() {
        val err = syntaxError(QueryNormalizer.normalize("\"\""))
        assertTrue(err.message.contains("空短语"))
    }

    /** 裸 `*` 构不成检索词，落语法错误态；改坏裸通配拒绝会红。 */
    @Test
    fun bareStarIsSyntaxError() {
        val err = syntaxError(QueryNormalizer.normalize("*"))
        assertTrue(err.message.contains("通配"))
    }

    // ---- 并存关系与确定性 ----

    /** 短语与词项并存：序列两条目，命中关系显式标 AnyOf（任一即中）。 */
    @Test
    fun phraseAndTermsCoexistWithAnyOfPolicy() {
        val result = normalized(QueryNormalizer.normalize("\"红楼梦\" 宝玉"))
        assertEquals(2, result.entries.size)
        assertTrue(phrase(result.entries[0]).internalTerms.contains("红楼梦"))
        assertEquals("宝玉", term(result.entries[1]).text)
        assertEquals(MatchPolicy.AnyOf, result.policy)
    }

    /** 短语内部空白不压缩：两个空格原样保留；改坏短语内空白保护会红。 */
    @Test
    fun phraseInternalWhitespacePreserved() {
        val result = normalized(QueryNormalizer.normalize("\"a  b\""))
        val p = phrase(result.entries.first())
        assertEquals("a  b", p.text)
    }

    /** 同输入两次结论逐字段一致（纯函数确定性）；引入随机 / 可变状态会红。 */
    @Test
    fun repeatedCallIsDeterministic() {
        val first = QueryNormalizer.normalize("\"红楼*\" 黛玉 ＡＢ")
        val second = QueryNormalizer.normalize("\"红楼*\" 黛玉 ＡＢ")
        assertEquals(first, second)
    }

    /** 混合规整：全角 + 繁体 + 大小写 + 空白压缩一次走完。 */
    @Test
    fun mixedNormalizationInOnePass() {
        val result = normalized(QueryNormalizer.normalize("  Ａ學  說Ｂ "))
        assertEquals(listOf("a学", "说b"), result.entries.map { it.text })
    }

    /** 多条短语并列：顺序保持用户输入顺序，各自独立成条。 */
    @Test
    fun multiplePhrasesKeepOrder() {
        val result = normalized(QueryNormalizer.normalize("\"甲\" 「乙」"))
        assertEquals(2, result.entries.size)
        assertEquals("甲", phrase(result.entries[0]).text)
        assertEquals("乙", phrase(result.entries[1]).text)
    }
}
