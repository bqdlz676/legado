package io.legado.app.core.text.layout.hyphen

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [Insert] 连字符插入单测：cut 越界判 invalid 返原词；插入后摘 mark 逐字还原原词；
 * 邻接已有连字符判 dupMark 就地合并不叠写。
 */
class InsertTest {

    /** ⑦cut ≤0 或 ≥词长判 invalid，原词原样返回不许插入。 */
    @Test
    fun `out of range cut verdict invalid and keeps original`() {
        val word = "computer"
        assertEquals(word, Insert.insert(word, cut = 0).word)
        assertEquals(Insert.Result.INVALID, Insert.insert(word, cut = 0).status)
        assertEquals(word, Insert.insert(word, cut = word.length).word)
        assertEquals(Insert.Result.INVALID, Insert.insert(word, cut = word.length).status)
        assertEquals(word, Insert.insert(word, cut = -1).word)
        assertEquals(Insert.Result.INVALID, Insert.insert(word, cut = -1).status)
    }

    /** ⑧插入后按断点摘回 mark，逐字还原原词；硬连字符与软连字符同一口径。 */
    @Test
    fun `inserted mark restores original verbatim`() {
        val word = "computer"
        val out = Insert.insert(word, cut = 3, mark = Insert.DEFAULT_MARK)
        assertEquals(Insert.Result.OK, out.status)
        assertEquals("com-puter", out.word)
        assertEquals(word, out.word.substring(0, 3) + out.word.substring(3 + Insert.DEFAULT_MARK.length))

        val soft = Insert.insert(word, cut = 3, mark = Insert.SOFT_HYPHEN)
        assertEquals(Insert.Result.OK, soft.status)
        assertEquals(word, soft.word.substring(0, 3) + soft.word.substring(3 + Insert.SOFT_HYPHEN.length))
    }

    /** ⑨重复插入 / 邻接已有 mark 产生连续连字符：判 dupMark 就地合并，词形不叠第二个 mark。 */
    @Test
    fun `adjacent mark merged in place verdict dupMark`() {
        val once = Insert.insert("computer", cut = 3)
        assertEquals(Insert.Result.OK, once.status)
        val again = Insert.insert(once.word, cut = 3)
        assertEquals(Insert.Result.DUP_MARK, again.status)
        assertEquals(once.word, again.word)
        assertEquals(1, again.word.count { it == '-' })
    }

    /** 边界：mark 为空串判 invalid，原词不动。 */
    @Test
    fun `empty mark verdict invalid`() {
        val word = "computer"
        assertEquals(Insert.Result.INVALID, Insert.insert(word, cut = 3, mark = "").status)
        assertEquals(word, Insert.insert(word, cut = 3, mark = "").word)
    }
}
