package io.legado.app.help.bubble

import io.legado.app.help.bubble.PrefixResolveResult.Ambiguous
import io.legado.app.help.bubble.PrefixResolveResult.InsufficientData
import io.legado.app.help.bubble.PrefixResolveResult.Matched
import io.legado.app.help.bubble.PrefixResolveResult.NotFound
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * CommonPrefixProvider · 常见词前缀（指称回指）解析验收。
 *
 * 覆盖：唯一命中、前缀 / 词条最长匹配优先、多候选歧义、空前缀、候选超阈值、只有前缀无正文、
 * 界面词冲突、正文不命中、整句无前缀。样例均为合成词条，不引用语料种子条目。
 */
class CommonPrefixProviderTest {

    private fun entry(query: String, display: String = query, kind: String = BubbleKind.WORD) =
        PrefixEntry(query = query, display = display, kind = kind)

    // ---------- 1. 唯一命中 ----------

    @Test
    fun `唯一命中 前缀加正文锁定单条历史词条`() {
        val pool = listOf(entry("论语", "论语（典籍）"))

        val result = CommonPrefixProvider.resolve("上一句的论语", pool)

        assertTrue("应唯一命中：$result", result is Matched)
        result as Matched
        assertEquals("论语", result.entry.query)
        assertEquals("上一句的", result.prefix.token)
        assertEquals("上一句的论语", result.rawQuery)
    }

    // ---------- 2. 最长匹配优先 ----------

    @Test
    fun `最长匹配优先 前缀取最长 词条也取最长`() {
        // 前缀表同时含「前面那个」与「前面的」；词条池同时含「春秋」与更长的「春秋左传」。
        val pool = listOf(entry("春秋"), entry("春秋左传"))

        val result = CommonPrefixProvider.resolve("前面那个春秋", pool)

        assertTrue("应唯一命中：$result", result is Matched)
        result as Matched
        // 前缀最长匹配：不得退到更短的「前面的」。
        assertEquals("前面那个", result.prefix.token)
        // 词条最长匹配：正文「春秋」同时落两条，取裸名更长的「春秋左传」。
        assertEquals("春秋左传", result.entry.query)
    }

    // ---------- 3. 多候选歧义 ----------

    @Test
    fun `多候选歧义 并列候选交用户点选 不默认挑一条`() {
        val pool = listOf(entry("诗经"), entry("诗集"))

        val result = CommonPrefixProvider.resolve("刚才的诗", pool)

        assertTrue("应歧义：$result", result is Ambiguous)
        result as Ambiguous
        assertEquals(2, result.candidates.size)
        assertFalse("两条候选未超阈值", result.overThreshold)
        assertEquals("刚才的", result.prefix.token)
        assertEquals(setOf("诗经", "诗集"), result.candidates.map { it.query }.toSet())
    }

    // ---------- 4. 空前缀 ----------

    @Test
    fun `空前缀 查询纯空白与标点 返回数据不足`() {
        val pool = listOf(entry("论语"))

        val result = CommonPrefixProvider.resolve("　。　", pool)

        assertTrue("应数据不足：$result", result is InsufficientData)
        result as InsufficientData
        assertEquals(InsufficientReason.EMPTY_QUERY, result.reason)
    }

    // ---------- 5. 候选超阈值 ----------

    @Test
    fun `候选超阈值 转歧义并标记超出默认上限`() {
        // MAX_DEFAULT_MATCHES = 3；这里放 4 条同被正文「史」前缀覆盖的词条。
        val pool = listOf(
            entry("史记"),
            entry("史书"),
            entry("史传"),
            entry("史籍"),
        )

        val result = CommonPrefixProvider.resolve("之前那个史", pool)

        assertTrue("应歧义：$result", result is Ambiguous)
        result as Ambiguous
        assertEquals(CommonPrefixProvider.MAX_DEFAULT_MATCHES + 1, result.candidates.size)
        assertTrue("应标记超阈值", result.overThreshold)
    }

    // ---------- 6. 无正文（只有前缀） ----------

    @Test
    fun `无正文 只有前缀没有指代对象 返回数据不足`() {
        val pool = listOf(entry("论语"))

        val result = CommonPrefixProvider.resolve("前面那个", pool)

        assertTrue("应数据不足：$result", result is InsufficientData)
        result as InsufficientData
        assertEquals(InsufficientReason.PREFIX_ONLY_NO_BODY, result.reason)
    }

    // ---------- 7. 界面词冲突 ----------

    @Test
    fun `界面词冲突 正文仍以前缀开头 判冲突不二次回指`() {
        val pool = listOf(entry("论语"))

        val result = CommonPrefixProvider.resolve("前面那个上一句的词", pool)

        assertTrue("应判冲突：$result", result is NotFound)
        result as NotFound
        assertEquals(NotFoundReason.BODY_PREFIX_CONFLICT, result.reason)
    }

    // ---------- 8. 不命中（正文查无词条） ----------

    @Test
    fun `不命中 正文在候选池查无对应词条 返回 NotFound`() {
        val pool = listOf(entry("论语"))

        val result = CommonPrefixProvider.resolve("刚才的楚辞", pool)

        assertTrue("应查无词条：$result", result is NotFound)
        result as NotFound
        assertEquals(NotFoundReason.BODY_NO_MATCH, result.reason)
    }

    // ---------- 9. 整句无可识别前缀 ----------

    @Test
    fun `无前缀 整句不含指称措辞 返回前缀不识`() {
        val pool = listOf(entry("论语"))

        val result = CommonPrefixProvider.resolve("论语是什么", pool)

        assertTrue("应前缀不识：$result", result is NotFound)
        result as NotFound
        assertEquals(NotFoundReason.PREFIX_UNKNOWN, result.reason)
    }

    // ---------- 10. 候选池为空 ----------

    @Test
    fun `候选池为空 无前史词条可回指 返回数据不足`() {
        val result = CommonPrefixProvider.resolve("上一句的论语", emptyList())

        assertTrue("应数据不足：$result", result is InsufficientData)
        result as InsufficientData
        assertEquals(InsufficientReason.CANDIDATE_POOL_EMPTY, result.reason)
    }
}
