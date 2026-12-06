package io.legado.app.ui2.skin

import io.legado.app.ui2.skin.compose.SkinMissStats
import io.legado.app.ui2.skin.model.SkinMotion
import io.legado.app.ui2.skin.spec.BuiltinSkins
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SkinMotionTest {

    private fun motion(
        stiffness: Float = 300f,
        damping: Float = 0.7f,
        short: Int = 150,
        medium: Int = 250,
        long: Int = 400,
        budget: Int = 64,
        lowBudget: Int = 24,
        blurLow: Boolean = false,
        reduced: Boolean = false,
    ) = SkinMotion(
        springStiffness = stiffness,
        springDamping = damping,
        durationShort = short,
        durationMedium = medium,
        durationLong = long,
        particleBudget = budget,
        particleBudgetLowEnd = lowBudget,
        blurBudgetLowEnd = blurLow,
        reduced = reduced,
    )

    @Test
    fun `builtin short duration is below medium`() {
        BuiltinSkins.all.forEach {
            assertTrue(it.motion.durationShort < it.motion.durationMedium)
        }
    }

    @Test
    fun `builtin medium duration is below long`() {
        BuiltinSkins.all.forEach {
            assertTrue(it.motion.durationMedium < it.motion.durationLong)
        }
    }

    @Test
    fun `builtin low end particle budget is below regular budget`() {
        BuiltinSkins.all.forEach {
            assertTrue(it.motion.particleBudgetLowEnd < it.motion.particleBudget)
        }
    }

    @Test
    fun `reduced motion normalizes all durations to zero`() {
        val normalized = motion(reduced = true).normalized()
        assertEquals(0, normalized.durationShort)
        assertEquals(0, normalized.durationMedium)
        assertEquals(0, normalized.durationLong)
    }

    @Test
    fun `negative stiffness clamps to zero`() {
        assertEquals(0f, motion(stiffness = -40f).normalized().springStiffness, 0f)
    }

    @Test
    fun `negative damping clamps to zero`() {
        assertEquals(0f, motion(damping = -0.2f).normalized().springDamping, 0f)
    }

    @Test
    fun `low end budget coerced below regular budget`() {
        val normalized = motion(budget = 30, lowBudget = 90).normalized()
        assertTrue(normalized.particleBudgetLowEnd <= normalized.particleBudget)
    }

    @Test
    fun `scrambled durations normalize to monotonic order`() {
        val normalized = motion(short = 300, medium = 100, long = 200).normalized()
        assertTrue(normalized.durationShort <= normalized.durationMedium)
        assertTrue(normalized.durationMedium <= normalized.durationLong)
    }

    @Test
    fun `miss stats bump increments snapshot`() {
        val start = SkinMissStats.Zero
        assertEquals(1, start.bump().snapshot())
        assertEquals(2, start.bump().bump().snapshot())
    }

    @Test
    fun `miss stats merge satisfies associativity`() {
        val a = SkinMissStats.Zero.bump().bump()
        val b = SkinMissStats.Zero.bump()
        val c = SkinMissStats.Zero.bump().bump().bump()
        assertEquals(
            (a.merge(b)).merge(c).snapshot(),
            a.merge(b.merge(c)).snapshot(),
        )
    }

    @Test
    fun `zero is identity for merge`() {
        val a = SkinMissStats.Zero.bump().bump().bump()
        assertEquals(a.snapshot(), SkinMissStats.Zero.merge(a).snapshot())
        assertEquals(a.snapshot(), a.merge(SkinMissStats.Zero).snapshot())
    }

    @Test
    fun `merge snapshot equals arithmetic sum`() {
        val a = SkinMissStats.Zero.bump().bump()
        val b = SkinMissStats.Zero.bump().bump().bump()
        assertEquals(a.snapshot() + b.snapshot(), a.merge(b).snapshot())
    }

    @Test
    fun `reduced flag survives normalization`() {
        assertTrue(motion(reduced = true).normalized().reduced)
    }
}
