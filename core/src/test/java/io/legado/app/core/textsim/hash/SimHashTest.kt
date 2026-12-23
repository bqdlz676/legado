package io.legado.app.core.textsim.hash

import io.legado.app.core.textsim.gram.GramBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SimHashTest {

    private fun shinglesOf(text: String) = GramBuilder.build(text, 3)

    @Test
    fun `empty shingles simhash is zero`() {
        assertEquals(0L, SimHash.of(emptyList()))
    }

    @Test
    fun `same input produces deterministic simhash`() {
        val a = SimHash.of(shinglesOf("天地玄黄宇宙洪荒"))
        val b = SimHash.of(shinglesOf("天地玄黄宇宙洪荒"))
        assertEquals(a, b)
    }

    @Test
    fun `identical text has zero hamming distance`() {
        val a = SimHash.of(shinglesOf("床前明月光"))
        val b = SimHash.of(shinglesOf("床前明月光"))
        assertEquals(0, Hamming.distance(a, b))
    }

    @Test
    fun `hamming distance is symmetric`() {
        val a = 0b101010L
        val b = 0b010101L
        assertEquals(Hamming.distance(a, b), Hamming.distance(b, a))
    }

    @Test
    fun `hamming self distance is zero`() {
        assertEquals(0, Hamming.distance(42L, 42L))
    }

    @Test
    fun `hamming counts differing bits`() {
        assertEquals(4, Hamming.distance(0b1100L, 0b0011L)) // 0b1100 xor 0b0011 = 0b1111，四位全异；原写 2 是笔误
    }

    @Test
    fun `jaccard both empty is one`() {
        assertEquals(1f, Jaccard.of(emptySet(), emptySet()), 0f)
    }

    @Test
    fun `jaccard identical sets is one`() {
        assertEquals(1f, Jaccard.of(setOf(1, 2), setOf(1, 2)), 0f)
    }

    @Test
    fun `jaccard disjoint is zero`() {
        assertEquals(0f, Jaccard.of(setOf(1), setOf(2)), 0f)
    }

    @Test
    fun `jaccard partial similarity between zero and one`() {
        val sim = Jaccard.of(setOf(1, 2), setOf(2, 3))
        assertTrue(sim > 0f && sim < 1f)
    }

    @Test
    fun `jaccard result clamped in range`() {
        val sim = Jaccard.of(setOf(1, 2, 3), setOf(2, 3, 4))
        assertTrue(sim >= 0f && sim <= 1f)
    }

    @Test
    fun `fingerprint holds simhash and gram hashes`() {
        val fp = Fingerprint(7L, setOf(1, 2))
        assertEquals(7L, fp.simhash)
        assertEquals(setOf(1, 2), fp.gramHashes)
    }

    @Test
    fun `different text produces nonzero distance`() {
        val a = SimHash.of(shinglesOf("春天不是读书天"))
        val b = SimHash.of(shinglesOf("夏日炎炎正好眠"))
        assertTrue(Hamming.distance(a, b) > 0)
    }

    @Test
    fun `crafted fingerprints distance equals differing bits`() {
        val twoBits = (1L shl 1) or (1L shl 2)
        assertEquals(2, Hamming.distance(0L, twoBits))
    }
}
