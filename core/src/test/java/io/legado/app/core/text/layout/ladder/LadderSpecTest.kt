package io.legado.app.core.text.layout.ladder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阶梯规格单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单③阶梯字号按步长递增；④step <0 判 invalid 回落默认；⑤相邻差小于阈值钳制标 indistinct。
 * 夹具节档基准字号 16px。
 */
class LadderSpecTest {

    private fun tier(spec: LadderSpec, level: HeadingLevel) =
        spec.tiers.first { it.level == level }

    @Test
    fun `阶梯字号按步长逐级递增`() {
        // 改坏：字号倒挂、相邻差不等于步长，即红。
        val spec = LadderSpec.ladder(baseSizePx = 16f, sizeStepPx = 4f, gapStepPx = 8f, ruleStepPx = 1f)
        assertFalse(spec.invalid)
        assertFalse(spec.indistinct)

        assertEquals(16f, tier(spec, HeadingLevel.SECTION).fontSizePx, 0.001f)
        assertEquals(20f, tier(spec, HeadingLevel.CHAPTER).fontSizePx, 0.001f)
        assertEquals(24f, tier(spec, HeadingLevel.BOOK).fontSizePx, 0.001f)
        assertEquals(28f, tier(spec, HeadingLevel.VOLUME).fontSizePx, 0.001f)

        assertEquals(4f, tier(spec, HeadingLevel.BOOK).fontSizePx -
            tier(spec, HeadingLevel.CHAPTER).fontSizePx, 0.001f)
        assertEquals(4f, spec.sizeStepPx, 0.001f)
    }

    @Test
    fun `任一步长小于零判 invalid 并回落默认步长`() {
        // 改坏：负步长未判 invalid，或回落后仍用负步长，即红。
        val spec = LadderSpec.ladder(baseSizePx = 16f, sizeStepPx = -1f, gapStepPx = -2f, ruleStepPx = -3f)
        assertTrue(spec.invalid)

        // 默认回落：字号步 4、间距步 8、线宽步 1。
        assertEquals(LadderSpec.DEFAULT_SIZE_STEP, spec.sizeStepPx, 0.001f)
        assertEquals(24f, tier(spec, HeadingLevel.VOLUME).topGapPx, 0.001f)
        assertEquals(4f, tier(spec, HeadingLevel.VOLUME).ruleWidthPx, 0.001f)
    }

    @Test
    fun `相邻字号差小于阈值钳到阈值并标 indistinct`() {
        // 改坏：低于阈值不钳、不标 indistinct，即红。
        val spec = LadderSpec.ladder(
            baseSizePx = 16f,
            sizeStepPx = 1f,
            gapStepPx = 8f,
            ruleStepPx = 1f,
            minSizeDiffPx = 2f,
        )
        assertTrue(spec.indistinct)
        assertFalse(spec.invalid)
        assertEquals(2f, spec.sizeStepPx, 0.001f)
        assertEquals(2f, tier(spec, HeadingLevel.BOOK).fontSizePx -
            tier(spec, HeadingLevel.CHAPTER).fontSizePx, 0.001f)
    }
}
