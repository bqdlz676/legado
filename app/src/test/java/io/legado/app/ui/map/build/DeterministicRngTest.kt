package io.legado.app.ui.map.build

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class DeterministicRngTest {

    @Test
    fun `same seed produces identical long sequence`() {
        val a = DeterministicRng(42L)
        val b = DeterministicRng(42L)
        repeat(20) { assertEquals(a.nextLong(), b.nextLong()) }
    }

    @Test
    fun `different seeds produce different sample sequence`() {
        val a = DeterministicRng(1L)
        val b = DeterministicRng(2L)
        val seqA = List(10) { a.nextLong() }
        val seqB = List(10) { b.nextLong() }
        assertFalse(seqA == seqB)
    }

    @Test
    fun `nextInt stays within bound`() {
        val rng = DeterministicRng(7L)
        repeat(500) {
            val v = rng.nextInt(16)
            assertTrue(v in 0 until 16)
        }
    }

    @Test
    fun `nextInt rejects zero and negative bound`() {
        val rng = DeterministicRng(7L)
        try {
            rng.nextInt(0)
            fail("bound=0 应抛 IllegalArgumentException")
        } catch (e: IllegalArgumentException) {
            // 边界安全：预期拒绝
        }
        try {
            rng.nextInt(-3)
            fail("bound=-3 应抛 IllegalArgumentException")
        } catch (e: IllegalArgumentException) {
            // 边界安全：预期拒绝
        }
    }

    @Test
    fun `nextFloat and nextDouble stay in half-open range`() {
        val rng = DeterministicRng(11L)
        repeat(300) {
            val f = rng.nextFloat()
            assertTrue(f >= 0f && f < 1f)
            val d = rng.nextDouble()
            assertTrue(d >= 0.0 && d < 1.0)
        }
    }
}
