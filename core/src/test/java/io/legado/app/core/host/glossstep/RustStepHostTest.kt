package io.legado.app.core.host.glossstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 锈蚀判级 Host 测试。
 * 覆盖：五阶正常落阶、四条分界等值归属、上界 1.0、NaN/负值/超界、幂等、空态。
 */
class RustStepHostTest {

    private val host = RustStepHost()

    @Test
    fun degreeZero_goesToNew() {
        val model = host.classify(0.0)
        assertEquals(StepLevel.NEW, model.level)
        assertTrue(model.isValid)
    }

    @Test
    fun boundaryOneFifteen_belongsToMild() {
        // 等值归属：0.15 是微阶下界，等于 0.15 落“微”而不是“新”。
        val model = host.classify(0.15)
        assertEquals(StepLevel.MILD, model.level)
        assertEquals(0.15, model.lowerBound, 1e-9)
    }

    @Test
    fun boundaryThirtyFive_belongsToSpotted() {
        val model = host.classify(0.35)
        assertEquals(StepLevel.SPOTTED, model.level)
    }

    @Test
    fun boundarySixty_belongsToHeavy() {
        val model = host.classify(0.60)
        assertEquals(StepLevel.HEAVY, model.level)
    }

    @Test
    fun boundaryEightyFive_belongsToEroded() {
        val model = host.classify(0.85)
        assertEquals(StepLevel.ERODED, model.level)
    }

    @Test
    fun degreeOne_goesToEroded() {
        // 蚀阶上界含 1.0，等于 1.0 仍落蚀阶。
        val model = host.classify(1.0)
        assertEquals(StepLevel.ERODED, model.level)
        assertEquals(1.0, model.upperBound, 1e-9)
    }

    @Test
    fun mildRange_sampleGoesToMild() {
        val model = host.classify(0.20)
        assertEquals(StepLevel.MILD, model.level)
    }

    @Test
    fun spottedRange_sampleGoesToSpotted() {
        val model = host.classify(0.50)
        assertEquals(StepLevel.SPOTTED, model.level)
    }

    @Test
    fun heavyRange_sampleGoesToHeavy() {
        val model = host.classify(0.70)
        assertEquals(StepLevel.HEAVY, model.level)
    }

    @Test
    fun freshRange_sampleGoesToNew() {
        val model = host.classify(0.07)
        assertEquals(StepLevel.NEW, model.level)
    }

    @Test
    fun NaN_returnsNanCode_noThrow() {
        val model = host.classify(Double.NaN)
        assertEquals(StepCode.NAN_INPUT, model.code)
        assertTrue(!model.isValid)
    }

    @Test
    fun negativeDegree_returnsNegativeCode() {
        val model = host.classify(-0.2)
        assertEquals(StepCode.NEGATIVE, model.code)
    }

    @Test
    fun overflowDegree_returnsOverflowCode() {
        val model = host.classify(1.3)
        assertEquals(StepCode.OVERFLOW, model.code)
    }

    @Test
    fun classify_isIdempotent() {
        val first = host.classify(0.42)
        val second = host.classify(0.42)
        assertEquals(first, second)
    }

    @Test
    fun labelAndBoundaryNote_nonEmpty() {
        val model = host.classify(0.55)
        assertNotNull(model.label)
        assertTrue(model.boundaryNote.isNotBlank())
    }

    @Test
    fun levelIndex_monotonicWithDegree() {
        // 分数升高，等级索引不降：校验阶梯方向没有写反。
        val low = host.classify(0.10)
        val high = host.classify(0.90)
        assertTrue(high.levelIndex >= low.levelIndex)
    }

    @Test
    fun emptyBatch_returnsEmptyList() {
        assertTrue(host.classifyAll(emptyList()).isEmpty())
    }
}
