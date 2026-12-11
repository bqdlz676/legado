package io.legado.app.core.textsim.dup

import io.legado.app.core.textsim.hash.Fingerprint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DupDetectorTest {

    private fun fp(simhash: Long) = Fingerprint(simhash, emptySet())

    @Test
    fun `identical fingerprints pair with score one`() {
        val pairs = DupDetector.detect(listOf(fp(5L), fp(5L)))
        assertEquals(1, pairs.size)
        assertEquals(0, pairs.first().a)
        assertEquals(1, pairs.first().b)
        assertEquals(1f, pairs.first().score, 0f)
    }

    @Test
    fun `within hamming threshold is suspected`() {
        val threeBits = (1L shl 1) or (1L shl 2) or (1L shl 3)
        val pairs = DupDetector.detect(listOf(fp(0L), fp(threeBits)), maxHamming = 3)
        assertEquals(1, pairs.size)
    }

    @Test
    fun `beyond hamming threshold excluded`() {
        val fourBits = (1L shl 1) or (1L shl 2) or (1L shl 3) or (1L shl 4)
        val pairs = DupDetector.detect(listOf(fp(0L), fp(fourBits)), maxHamming = 3)
        assertTrue(pairs.isEmpty())
    }

    @Test
    fun `score equals one minus distance over sixty four`() {
        val twoBits = (1L shl 1) or (1L shl 2)
        val pairs = DupDetector.detect(listOf(fp(0L), fp(twoBits)))
        assertEquals(1f - 2f / 64f, pairs.first().score, 1e-6f)
    }

    @Test
    fun `pairs sorted by score descending`() {
        val bits1 = 1L shl 1
        val bits3 = (1L shl 1) or (1L shl 2) or (1L shl 3)
        val items = listOf(fp(0L), fp(bits3), fp(bits1), fp(0L))
        val pairs = DupDetector.detect(items, maxHamming = 63, maxPairs = 0)
        assertEquals(1f, pairs[0].score, 0f)
        assertTrue(pairs[1].score >= pairs[2].score)
    }

    @Test
    fun `tie broken by a then b ascending`() {
        val items = listOf(fp(0L), fp(0L), fp(0L))
        val pairs = DupDetector.detect(items)
        assertEquals(DupPair(0, 1, 1f), pairs[0])
        assertEquals(DupPair(0, 2, 1f), pairs[1])
        assertEquals(DupPair(1, 2, 1f), pairs[2])
    }

    @Test
    fun `maxPairs cuts result size`() {
        val items = (0 until 5).map { fp(0L) }
        val pairs = DupDetector.detect(items, maxPairs = 3)
        assertEquals(3, pairs.size)
    }

    @Test
    fun `nonpositive maxPairs does not cut`() {
        val items = (0 until 5).map { fp(0L) }
        val all = DupDetector.detect(items, maxPairs = 0)
        assertEquals(10, all.size)
        val neg = DupDetector.detect(items, maxPairs = -1)
        assertEquals(10, neg.size)
    }

    @Test
    fun `verdict exact near weak tiers`() {
        assertEquals(DupVerdict.EXACT, DupVerdict.classify(DupPair(0, 1, 0.99f)))
        assertEquals(DupVerdict.NEAR, DupVerdict.classify(DupPair(0, 1, 0.9f)))
        assertEquals(DupVerdict.WEAK, DupVerdict.classify(DupPair(0, 1, 0.89f)))
    }

    @Test
    fun `report keeps score two decimals`() {
        val pair = DupPair(0, 1, 0.973f)
        val lines = DupReport.describe(listOf(pair))
        assertEquals(1, lines.size)
        assertTrue(lines.first().contains("0.97"))
    }

    @Test
    fun `report numbers chapters one based`() {
        val lines = DupReport.describe(listOf(DupPair(2, 4, 1f)))
        assertEquals("第3章 ≈ 第5章 (1.00 EXACT)", lines.first())
    }

    @Test
    fun `report empty yields empty`() {
        assertTrue(DupReport.describe(emptyList()).isEmpty())
    }

    @Test
    fun `no self pairs`() {
        val items = listOf(fp(9L))
        assertTrue(DupDetector.detect(items).isEmpty())
    }
}
