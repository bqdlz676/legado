package io.legado.app.core.a2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ZhSegmenter] 单测（FU-125；纯 JVM，只用 org.junit，不引 Android / ui）。
 *
 * 覆盖：正例 3 组（中文词典最大匹配 / 拉丁数字串 / TIME 规则）、边界 3 组
 * （空输入 / 超长 / 全标点）、反例 1 组（未登录词不得判成实体）。每条断言
 * 都是具体值；改坏最大匹配、单字回退或类别归并时对应用例必须红。
 */
class ZhSegmenterTest {

    private fun tokenizer(lexicon: Map<String, TokenKind> = emptyMap()) =
        ZhSegmenter(lexicon)

    /** 正例①：中文词典最大匹配命中 PERSON/PLACE/ORG，未登录汉字单字回退 OTHER。 */
    @Test
    fun `cjk max match tags dict entities and falls back to single chars`() {
        val lexicon = mapOf(
            "李大钊" to TokenKind.PERSON,
            "北京" to TokenKind.PLACE,
            "共产党" to TokenKind.ORG,
        )
        val text = "李大钊在北京加入共产党。"
        val tokens = tokenizer(lexicon).tokenize(text)

        val expected = listOf(
            Token("李大钊", 0, 3, TokenKind.PERSON),
            Token("在", 3, 4, TokenKind.OTHER),
            Token("北京", 4, 6, TokenKind.PLACE),
            Token("加", 6, 7, TokenKind.OTHER),
            Token("入", 7, 8, TokenKind.OTHER),
            Token("共产党", 8, 11, TokenKind.ORG),
            Token("。", 11, 12, TokenKind.OTHER),
        )
        assertEquals(expected, tokens)
        // 确定性：同一输入两次分词逐字段一致。
        assertEquals(expected, tokenizer(lexicon).tokenize(text))
    }

    /** 正例②：拉丁字母与数字连续成串；整串命中词典时按词典类别。 */
    @Test
    fun `latin digit runs merge and dict hit tags the whole run`() {
        val lexicon = mapOf("bar" to TokenKind.ORG)
        val tokens = tokenizer(lexicon).tokenize("foo123 bar")

        assertEquals(
            listOf(
                Token("foo123", 0, 6, TokenKind.OTHER),
                Token(" ", 6, 7, TokenKind.OTHER),
                Token("bar", 7, 10, TokenKind.ORG),
            ),
            tokens,
        )
    }

    /** 正例③：TIME 规则判数字日期与数字时刻；其余汉字单字 OTHER。 */
    @Test
    fun `time rule tags date and clock patterns`() {
        val tokens = tokenizer().tokenize("1949年10月1日 12:30 抵达")

        assertEquals(
            listOf(
                Token("1949年10月1日", 0, 10, TokenKind.TIME),
                Token(" ", 10, 11, TokenKind.OTHER),
                Token("12:30", 11, 16, TokenKind.TIME),
                Token(" ", 16, 17, TokenKind.OTHER),
                Token("抵", 17, 18, TokenKind.OTHER),
                Token("达", 18, 19, TokenKind.OTHER),
            ),
            tokens,
        )
    }

    /** 边界①：空输入返回空列表，不抛、不补造 Token。 */
    @Test
    fun `empty input yields empty list`() {
        assertTrue(tokenizer().tokenize("").isEmpty())
    }

    /** 边界②：超长文本（10000 字）不丢字、不越界，偏移铺满全长。 */
    @Test
    fun `very long text tiles offsets without dropping chars`() {
        val text = "的".repeat(10_000)
        val tokens = tokenizer().tokenize(text)

        assertEquals(10_000, tokens.size)
        assertEquals(0, tokens.first().start)
        assertEquals(10_000, tokens.last().end)
        assertTrue(tokens.all { it.kind == TokenKind.OTHER })
    }

    /** 边界③：全标点 / 空白合并为 OTHER 切片，偏移仍铺满。 */
    @Test
    fun `all punctuation merges into one other slice`() {
        val tokens = tokenizer().tokenize("，。！？、")

        assertEquals(1, tokens.size)
        assertEquals(Token("，。！？、", 0, 5, TokenKind.OTHER), tokens.first())
    }

    /** 反例：未登录词不得被猜成 PERSON；词典外汉字一律单字 OTHER。 */
    @Test
    fun `unknown word is never tagged as entity`() {
        val lexicon = mapOf("李大钊" to TokenKind.PERSON)
        val tokens = tokenizer(lexicon).tokenize("张三丰在喝茶")

        assertEquals(
            listOf(
                Token("张", 0, 1, TokenKind.OTHER),
                Token("三", 1, 2, TokenKind.OTHER),
                Token("丰", 2, 3, TokenKind.OTHER),
                Token("在", 3, 4, TokenKind.OTHER),
                Token("喝", 4, 5, TokenKind.OTHER),
                Token("茶", 5, 6, TokenKind.OTHER),
            ),
            tokens,
        )
        assertTrue(tokens.none { it.kind == TokenKind.PERSON })
        assertTrue(tokens.none { it.kind == TokenKind.PLACE })
        assertTrue(tokens.none { it.kind == TokenKind.ORG })
    }
}
