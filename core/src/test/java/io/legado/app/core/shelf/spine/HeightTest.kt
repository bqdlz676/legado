package io.legado.app.core.shelf.spine

import io.legado.app.core.shelf.spine.height.SpineHeightBook
import io.legado.app.core.shelf.spine.height.SpineHeightCalculator
import io.legado.app.core.shelf.spine.height.SpineHeightConstants
import io.legado.app.core.shelf.spine.height.SpineHeightResult
import io.legado.app.core.shelf.spine.height.SpineHeightTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SpineHeightCalculator] 书脊高度单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：空书给最小高、页数优先字数折算、对数压平、上下限钳制、
 * 分档、非法闸、确定性；每条用例标注「改坏哪条规则会让它红」。浮点比较带容差 1e-6。
 */
class HeightTest {

    private fun book(
        id: String,
        pageCount: Int = 0,
        charCount: Long = 0L,
        blank: Boolean = false,
    ) = SpineHeightBook(id = id, pageCount = pageCount, charCount = charCount, blank = blank)

    private fun computed(result: SpineHeightResult) = result as SpineHeightResult.Computed

    @Test
    fun `blank book falls back to minimum spine height`() {
        // 红点：空书被推进对数推演出零高 / 负高，或最小高常量被改，高度与标记断言会红。
        val result = SpineHeightCalculator.compute(book("a", blank = true))
        assertTrue(result is SpineHeightResult.Computed)
        val value = computed(result).value
        assertEquals(SpineHeightConstants.MIN_SPINE_HEIGHT, value.spineHeight, 1e-6f)
        assertTrue(value.blank)
        assertEquals(SpineHeightTier.LOW, value.tier)
        assertEquals(0f, value.effectivePages, 1e-6f)
    }

    @Test
    fun `zero pages and zero chars without blank flag also get minimum height`() {
        // 红点：零体量被当成有效书参与对数曲线，高度断言会红。
        val result = SpineHeightCalculator.compute(book("a"))
        val value = computed(result).value
        assertEquals(SpineHeightConstants.MIN_SPINE_HEIGHT, value.spineHeight, 1e-6f)
        assertTrue(value.blank)
    }

    @Test
    fun `page count takes priority over char count for effective pages`() {
        // 红点：字数覆盖页数口径，effectivePages 断言会红。
        val result = SpineHeightCalculator.compute(book("a", pageCount = 10, charCount = 1_000_000L))
        val value = computed(result).value
        assertEquals(10f, value.effectivePages, 1e-6f)
    }

    @Test
    fun `missing page count falls back to char count divided by chars per page`() {
        // 红点：字数未按每页字数折算，或折算除数被改，effectivePages 断言会红。
        val result = SpineHeightCalculator.compute(book("a", pageCount = 0, charCount = 1200L))
        val value = computed(result).value
        assertEquals(1f, value.effectivePages, 1e-6f)
    }

    @Test
    fun `taller book gets taller spine height monotonically`() {
        // 红点：对数压平后高度不随体量单调上升，大小比较断言会红。
        val small = computed(SpineHeightCalculator.compute(book("s", pageCount = 5))).value
        val large = computed(SpineHeightCalculator.compute(book("l", pageCount = 200))).value
        assertTrue(large.spineHeight > small.spineHeight)
    }

    @Test
    fun `oversized book spine height clamps to maximum`() {
        // 红点：超长书脊高突破上限，MAX 钳制断言会红。
        val result = SpineHeightCalculator.compute(book("a", pageCount = 100_000))
        val value = computed(result).value
        assertEquals(SpineHeightConstants.MAX_SPINE_HEIGHT, value.spineHeight, 1e-6f)
        assertEquals(SpineHeightTier.TALL, value.tier)
    }

    @Test
    fun `reference pages map to maximum height and tall tier`() {
        // 红点：满档锚点算不出满档高，高度 / 档位断言会红。
        val result = SpineHeightCalculator.compute(book("a", pageCount = 800))
        val value = computed(result).value
        assertEquals(SpineHeightConstants.MAX_SPINE_HEIGHT, value.spineHeight, 1e-6f)
        assertEquals(SpineHeightTier.TALL, value.tier)
    }

    @Test
    fun `tiny book stays in low tier above minimum`() {
        // 红点：低档分界判定错位，档位断言会红。
        val result = SpineHeightCalculator.compute(book("a", pageCount = 2))
        val value = computed(result).value
        assertTrue(value.spineHeight > SpineHeightConstants.MIN_SPINE_HEIGHT)
        assertEquals(SpineHeightTier.LOW, value.tier)
    }

    @Test
    fun `negative page count goes to insufficient data branch`() {
        // 红点：负页数被钳成 0 页静默兜底，分支断言会红。
        val result = SpineHeightCalculator.compute(book("a", pageCount = -3))
        assertTrue(result is SpineHeightResult.InsufficientData)
    }

    @Test
    fun `negative char count goes to insufficient data branch`() {
        // 红点：负字数被钳成 0 字静默兜底，分支断言会红。
        val result = SpineHeightCalculator.compute(book("a", charCount = -1L))
        assertTrue(result is SpineHeightResult.InsufficientData)
    }

    @Test
    fun `computed spine height always lies within min max closed interval`() {
        // 红点：双钳制失效导致高度越界，区间断言会红。
        val samples = listOf(book("a", pageCount = 1), book("b", pageCount = 800), book("c", blank = true))
        samples.forEach { input ->
            val value = computed(SpineHeightCalculator.compute(input)).value
            assertTrue(value.spineHeight >= SpineHeightConstants.MIN_SPINE_HEIGHT)
            assertTrue(value.spineHeight <= SpineHeightConstants.MAX_SPINE_HEIGHT)
        }
    }

    @Test
    fun `same input twice yields bitwise identical result deterministically`() {
        // 红点：推演混入随机 / 时间抖动导致两次结果发散，相等断言会红。
        val input = book("a", pageCount = 120, charCount = 5000L)
        assertEquals(SpineHeightCalculator.compute(input), SpineHeightCalculator.compute(input))
    }

    @Test
    fun `computeAll keeps input order and equal length`() {
        // 红点：批量结果丢条目或乱序，长度 / 次序断言会红。
        val inputs = listOf(book("a", pageCount = 30), book("b", blank = true), book("c", pageCount = 300))
        val results = SpineHeightCalculator.computeAll(inputs)
        assertEquals(3, results.size)
        assertEquals("a", computed(results[0]).value.id)
        assertEquals("b", computed(results[1]).value.id)
        assertEquals("c", computed(results[2]).value.id)
    }
}
