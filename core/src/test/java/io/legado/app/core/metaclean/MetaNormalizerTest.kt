package io.legado.app.core.metaclean.field

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * field 子包清洗规则验收：规整、别名、类型强转、标签拆分。
 * 仅用 JUnit Assert；不读时钟、不打日志。
 */
class MetaNormalizerTest {

    private fun field(raw: String, key: String = "author", origin: String = "test") =
        MetaField(key, raw, origin)

    @Test
    fun `trim removes leading and trailing whitespace`() {
        assertEquals("abc", MetaNormalizer.normalize(field("  abc ")).rawValue)
    }

    @Test
    fun `fullwidth latin letters convert to halfwidth`() {
        assertEquals("author", MetaNormalizer.normalize(field("ａｕｔｈｏｒ")).rawValue)
    }

    @Test
    fun `fullwidth digits convert to halfwidth`() {
        assertEquals("123", MetaNormalizer.normalize(field("１２３")).rawValue)
    }

    @Test
    fun `fullwidth space becomes halfwidth space`() {
        assertEquals("a b", MetaNormalizer.normalize(field("a　b")).rawValue)
    }

    @Test
    fun `zero width space is removed`() {
        assertEquals("ab", MetaNormalizer.normalize(field("a\u200Bb")).rawValue)
    }

    @Test
    fun `bom zero width is removed`() {
        assertEquals("ab", MetaNormalizer.normalize(field("\uFEFFab")).rawValue)
    }

    @Test
    fun `consecutive whitespace collapses to single space`() {
        assertEquals("a b c", MetaNormalizer.normalize(field("a   b\tc")).rawValue)
    }

    @Test
    fun `alias writer maps to author`() {
        assertEquals("author", MetaAliasMap.canonical("作家"))
    }

    @Test
    fun `alias zhuzhe maps to author`() {
        assertEquals("author", MetaAliasMap.canonical("著者"))
    }

    @Test
    fun `alias fenlei maps to category`() {
        assertEquals("category", MetaAliasMap.canonical("分类"))
    }

    @Test
    fun `alias leibie maps to category`() {
        assertEquals("category", MetaAliasMap.canonical("类别"))
    }

    @Test
    fun `unknown key falls back to lowercase original`() {
        assertEquals("title", MetaAliasMap.canonical("Title"))
    }

    @Test
    fun `splitTags splits chinese comma`() {
        assertEquals(listOf("a", "b"), MetaTypeCoerce.splitTags("a，b"))
    }

    @Test
    fun `splitTags splits semicolon variants and drops empties`() {
        assertEquals(listOf("a", "b", "c"), MetaTypeCoerce.splitTags("a; b；c, ,"))
    }

    @Test
    fun `splitTags empty input yields empty list`() {
        assertTrue(MetaTypeCoerce.splitTags("").isEmpty())
    }

    @Test
    fun `toIntOr parses valid number`() {
        assertEquals(42, MetaTypeCoerce.toIntOr("42", 0))
    }

    @Test
    fun `toIntOr falls back on invalid`() {
        assertEquals(7, MetaTypeCoerce.toIntOr("abc", 7))
    }

    @Test
    fun `toLongOr falls back on invalid`() {
        assertEquals(-1L, MetaTypeCoerce.toLongOr("n/a", -1L))
    }
}
