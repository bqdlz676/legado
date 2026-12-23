package io.legado.app.core.textsim.gram

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GramBuilderTest {

    @Test
    fun `empty text yields empty shingles`() {
        assertTrue(GramBuilder.build("", 3).isEmpty())
    }

    @Test
    fun `window nonpositive falls back to three`() {
        // window<=0 兜底 3：6 字符应切出 6-3+1=4 个 shingle
        val zero = GramBuilder.build("abcdef", 0)
        val neg = GramBuilder.build("abcdef", -1)
        assertEquals(4, zero.size)
        assertEquals(4, neg.size)
    }

    @Test
    fun `text shorter than window yields single shingle`() {
        val single = GramBuilder.build("ab", 5)
        assertEquals(1, single.size)
        assertEquals(0, single.first().position)
    }

    @Test
    fun `hash is stable across repeated builds`() {
        val first = GramBuilder.build("legado", 3)
        val second = GramBuilder.build("legado", 3)
        assertEquals(first.size, second.size)
        assertEquals(first.first().hash, second.first().hash)
        assertEquals(first, second)
    }

    @Test
    fun `different text yields different hash`() {
        val left = GramBuilder.build("甲", 1)
        val right = GramBuilder.build("乙", 1)
        assertFalse(left.first().hash == right.first().hash)
    }

    @Test
    fun `window one yields one shingle per char`() {
        assertEquals(3, GramBuilder.build("abc", 1).size)
    }

    @Test
    fun `normalizer strips whitespace and punctuation`() {
        assertEquals("你好世界ab", GramNormalizer.normalize("你好，世界！ a,b。"))
    }

    @Test
    fun `normalizer halfwidths fullwidth and lowercases`() {
        assertEquals("ab12", GramNormalizer.normalize("ＡＢ１２"))
    }

    @Test
    fun `normalizer keeps letters digits cjk`() {
        assertEquals("a1中", GramNormalizer.normalize("a1中#￥"))
    }

    @Test
    fun `quota within limit returns original`() {
        val shingles = GramBuilder.build("abcdef", 2)
        assertEquals(shingles, GramQuota.limit(shingles, 100))
    }

    @Test
    fun `quota nonpositive max returns original`() {
        val shingles = GramBuilder.build("abcdef", 2)
        assertEquals(shingles, GramQuota.limit(shingles, 0))
        assertEquals(shingles, GramQuota.limit(shingles, -3))
    }

    @Test
    fun `quota sample never exceeds max`() {
        val shingles = GramBuilder.build("abcdefghij", 1)
        val kept = GramQuota.limit(shingles, 4)
        assertTrue(kept.size <= 4)
        assertEquals(0, kept.first().position)
    }

    @Test
    fun `quota even sampling keeps order`() {
        val shingles = GramBuilder.build("abcdefghij", 1)
        val kept = GramQuota.limit(shingles, 4)
        val positions = kept.map { it.position }
        assertEquals(positions.sorted(), positions)
    }
}
