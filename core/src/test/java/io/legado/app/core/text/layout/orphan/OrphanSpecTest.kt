package io.legado.app.core.text.layout.orphan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 孤行规格裁决单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单①pageLines ≤0 判 invalid 回落默认；②minHead/minTail <1 钳 1 标 clamped；
 * ③两下限之和超页行数判 impossible 并各降半。每条用例标注「改坏哪条生产规则会让它红」。
 */
class OrphanSpecTest {

    @Test
    fun `pageLines 非正判 invalid 并回落默认档`() {
        // 改坏：页行数坏配置不回落、或仍按原值裁决，即红。
        val zero = OrphanSpec.of(minHeadLines = 2, minTailLines = 2, pageLines = 0)
        assertEquals(SpecStatus.INVALID, zero.status)
        assertEquals(OrphanSpec.DEFAULT_MIN_HEAD, zero.minHeadLines)
        assertEquals(OrphanSpec.DEFAULT_MIN_TAIL, zero.minTailLines)
        assertEquals(OrphanSpec.DEFAULT_PAGE_LINES, zero.pageLines)

        val negative = OrphanSpec.of(minHeadLines = 3, minTailLines = 3, pageLines = -4)
        assertEquals(SpecStatus.INVALID, negative.status)
        assertEquals(OrphanSpec.DEFAULT_PAGE_LINES, negative.pageLines)
    }

    @Test
    fun `下限小于 1 钳到 1 并标 clamped`() {
        // 改坏：零 / 负值漏钳，或钳了不标 clamped，即红。
        val clamped = OrphanSpec.of(minHeadLines = 0, minTailLines = -1, pageLines = 20)
        assertEquals(SpecStatus.CLAMPED, clamped.status)
        assertEquals(1, clamped.minHeadLines)
        assertEquals(1, clamped.minTailLines)
        assertEquals(20, clamped.pageLines)

        val good = OrphanSpec.of(minHeadLines = 2, minTailLines = 2, pageLines = 20)
        assertEquals(SpecStatus.VALID, good.status)
    }

    @Test
    fun `两下限之和超页行数判 impossible 并各降半`() {
        // 改坏：超页不降半、降半跌破 1、或不标 impossible，即红。
        val crowded = OrphanSpec.of(minHeadLines = 5, minTailLines = 5, pageLines = 8)
        assertEquals(SpecStatus.IMPOSSIBLE, crowded.status)
        assertEquals(4, crowded.minHeadLines)
        assertEquals(4, crowded.minTailLines)
        assertTrue(crowded.minHeadLines + crowded.minTailLines <= 8)

        val tinyPage = OrphanSpec.of(minHeadLines = 3, minTailLines = 3, pageLines = 4)
        assertEquals(SpecStatus.IMPOSSIBLE, tinyPage.status)
        assertEquals(2, tinyPage.minHeadLines)
        assertEquals(2, tinyPage.minTailLines)
        assertTrue(tinyPage.minHeadLines >= 1)
    }
}
