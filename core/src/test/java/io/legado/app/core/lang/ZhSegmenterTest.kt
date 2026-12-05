package io.legado.app.core.lang

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [ZhSegmenter] 单测（FU-125；纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖规格点名六组：三人名句、混排中英数、全标点、空串、超长串、未登录词。
 * 每条断言都是具体 token 串 / 下标 / 类别；改坏最大匹配、单字回退、拉丁串归并或
 * 类别裁决时对应用例必须红。
 */
class ZhSegmenterTest {

    @Test
    fun `三人名句词典命中三个人名`() {
        // 红点：最大匹配漏一条词典名，对应人名回落单字 OTHER，类别与切片断言同时红。
        val tokens = ZhSegmenter.segment(
            "张三、李四和王五",
            lexicon = setOf("张三", "李四", "王五"),
        )
        assertEquals(
            listOf(
                Token("张三", 0, 2, TokenKind.PERSON),
                Token("、", 2, 3, TokenKind.OTHER),
                Token("李四", 3, 5, TokenKind.PERSON),
                Token("和", 5, 6, TokenKind.OTHER),
                Token("王五", 6, 8, TokenKind.PERSON),
            ),
            tokens,
        )
    }

    @Test
    fun `混排中英数拉丁串合并为一个 OTHER token`() {
        // 红点：拉丁串被按字符拆开，或连字符被当标点切出，切片数与边界断言红。
        val tokens = ZhSegmenter.segment("他读ABC123与A-1笔记")
        assertEquals(
            listOf(
                Token("他", 0, 1, TokenKind.OTHER),
                Token("读", 1, 2, TokenKind.OTHER),
                Token("ABC123", 2, 8, TokenKind.OTHER),
                Token("与", 8, 9, TokenKind.OTHER),
                Token("A-1", 9, 12, TokenKind.OTHER),
                Token("笔", 12, 13, TokenKind.OTHER),
                Token("记", 13, 14, TokenKind.OTHER),
            ),
            tokens,
        )
    }

    @Test
    fun `全标点逐标点出 token 位置不丢`() {
        // 红点：标点被合并成一片或丢下标，切片数与起终点断言红。
        val tokens = ZhSegmenter.segment("。，！？")
        assertEquals(4, tokens.size)
        assertEquals(Token("。", 0, 1, TokenKind.OTHER), tokens[0])
        assertEquals(Token("，", 1, 2, TokenKind.OTHER), tokens[1])
        assertEquals(Token("！", 2, 3, TokenKind.OTHER), tokens[2])
        assertEquals(Token("？", 3, 4, TokenKind.OTHER), tokens[3])
    }

    @Test
    fun `空串返回空表`() {
        // 红点：空串被切出空白 token，本表非空即红。
        assertEquals(emptyList<Token>(), ZhSegmenter.segment(""))
    }

    @Test
    fun `超长十万字符不栈溢出且偏移铺满`() {
        // 红点：实现改递归后十万字符栈溢出；或回退丢字，首尾下标断言红。
        val raw = "字".repeat(100_000)
        val tokens = ZhSegmenter.segment(raw)
        assertEquals(100_000, tokens.size)
        assertEquals(Token("字", 0, 1, TokenKind.OTHER), tokens.first())
        assertEquals(Token("字", 99_999, 100_000, TokenKind.OTHER), tokens.last())
    }

    @Test
    fun `未登录词不被猜成实体一律 OTHER`() {
        // 红点：未登录的「诸葛亮」被标 PERSON，类别断言红；词典外单字必须回退 OTHER。
        val tokens = ZhSegmenter.segment("诸葛亮出山", lexicon = setOf("刘备", "关羽"))
        assertEquals(
            listOf(
                Token("诸", 0, 1, TokenKind.OTHER),
                Token("葛", 1, 2, TokenKind.OTHER),
                Token("亮", 2, 3, TokenKind.OTHER),
                Token("出", 3, 4, TokenKind.OTHER),
                Token("山", 4, 5, TokenKind.OTHER),
            ),
            tokens,
        )
    }
}
