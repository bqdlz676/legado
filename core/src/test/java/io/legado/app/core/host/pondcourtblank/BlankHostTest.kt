package io.legado.app.core.host.pondcourtblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * pondcourtblank 单测：六种异常输入各命中确定类别，回收对象非 null、不崩；空态汇总兜底。
 */
class BlankHostTest {

    private val host = BlankHost()
    private val stats = BlankStats()

    @Test
    fun empty_scene_classified_as_empty() {
        val v = host.classify(host.emptyScene())
        assertEquals(BlankCode.EMPTY, v.code)
    }

    @Test
    fun zero_water_scene_classified() {
        val v = host.classify(host.zeroWaterScene())
        assertEquals(BlankCode.ZERO_WATER, v.code)
    }

    @Test
    fun negative_corridor_recovered_to_zero() {
        val v = host.classify(host.negCorridorScene())
        assertEquals(BlankCode.NEG_CORRIDOR, v.code)
        assertEquals(0.0, v.recovered.corridorLength, 1e-12)
    }

    @Test
    fun all_nan_scene_classified() {
        val v = host.classify(host.allNanScene())
        assertEquals(BlankCode.ALL_NAN, v.code)
    }

    @Test
    fun huge_scene_classified_and_capped() {
        val v = host.classify(host.hugeScene())
        assertEquals(BlankCode.HUGE, v.code)
        assertTrue(v.recovered.water <= BlankConstants.HUGE_DOUBLE)
    }

    @Test
    fun tiny_scene_normalized_to_zero() {
        val v = host.classify(host.tinyScene())
        assertEquals(BlankCode.TINY, v.code)
        assertEquals(0.0, v.recovered.water, 1e-12)
    }

    @Test
    fun normal_scene_is_ok() {
        val v = host.classify(BlankScene(8, 6.0, 15.0, 12.0, 30.0))
        assertEquals(BlankCode.OK, v.code)
        assertFalse(v.isDefective)
    }

    @Test
    fun recovered_scene_fields_are_nonnull() {
        val v = host.classify(host.allNanScene())
        assertNotNull(v.recovered)
        assertNotNull(v.recovered.depth)
    }

    @Test
    fun six_fixtures_hit_their_own_category() {
        assertEquals(BlankCode.EMPTY, host.classify(host.emptyScene()).code)
        assertEquals(BlankCode.ZERO_WATER, host.classify(host.zeroWaterScene()).code)
        assertEquals(BlankCode.NEG_CORRIDOR, host.classify(host.negCorridorScene()).code)
        assertEquals(BlankCode.ALL_NAN, host.classify(host.allNanScene()).code)
        assertEquals(BlankCode.HUGE, host.classify(host.hugeScene()).code)
        assertEquals(BlankCode.TINY, host.classify(host.tinyScene()).code)
    }

    @Test
    fun classify_is_idempotent() {
        val scene = host.negCorridorScene()
        val a = host.classify(scene)
        val b = host.classify(scene)
        assertEquals(a.code, b.code)
        assertEquals(a.recovered.stones, b.recovered.stones)
    }

    @Test
    fun stats_empty_list_is_safe() {
        val tally = stats.tally(emptyList())
        assertEquals(0, tally.total)
        assertEquals(0.0, tally.defectRate, 1e-12)
    }

    @Test
    fun negative_stones_recovered_to_zero() {
        val v = host.classify(BlankScene(-3, 4.0, 5.0, 6.0, 7.0))
        assertEquals(0, v.recovered.stones)
    }

    @Test
    fun nan_values_recovered_to_zero() {
        val v = host.classify(BlankScene(3, Double.NaN, 4.0, Double.NaN, 5.0))
        assertEquals(0.0, v.recovered.water, 1e-12)
        assertEquals(0.0, v.recovered.depth, 1e-12)
    }

    @Test
    fun tiny_value_normalized_to_zero_in_recover() {
        val scene = BlankScene(2, 1.0e-10, 3.0, 4.0, 5.0)
        val recovered = host.recover(scene)
        assertEquals(0.0, recovered.water, 1e-12)
    }

    @Test
    fun all_recovered_scenes_are_safe() {
        val verdicts = listOf(
            host.classify(host.emptyScene()),
            host.classify(host.negCorridorScene()),
            host.classify(host.allNanScene()),
            host.classify(host.hugeScene()),
            host.classify(host.tinyScene())
        )
        assertTrue(stats.allRecoveredSafe(verdicts))
    }

    @Test
    fun defect_rate_counts_only_defective() {
        val verdicts = listOf(
            host.classify(host.zeroWaterScene()),
            host.classify(host.negCorridorScene()),
            host.classify(host.allNanScene())
        )
        val tally = stats.tally(verdicts)
        assertEquals(2, tally.defectiveCount)
        assertTrue(tally.defectRate > 0.0)
    }
}
