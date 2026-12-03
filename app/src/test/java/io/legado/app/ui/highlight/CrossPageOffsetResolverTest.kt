package io.legado.app.ui.highlight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 跨页续接偏移换算器单测（纯 JVM，零平台依赖）。
 *
 * 覆盖：无夹取直落目标页页首 / 段数恰在上限三页接受 / 越界夹取到页界并记夹取量 / 恰好填满
 * 目标页无残留 / 请求入口与直调同结果 / 重复调用幂等 / 六类拒绝（源页空、目标页空、偏移倒挂、
 * 偏移越界、段数超限、夹取后为空）/ 校验顺序首类命中优先 / 拒绝明细非空 / 夹取区间不越目标页界 /
 * 上限常量锚定 3。断言落到具体目标页区间、夹取量、残留标记、段数回显与原因码。
 */
class CrossPageOffsetResolverTest {

    // ---------- 主路径：换算与续接 ----------

    @Test
    fun `continuation maps onto target page head without clamping`() {
        val result = resolve(
            sourceStart = 4,
            sourceEnd = 10,
            sourceLength = 20,
            targetLength = 12,
            segmentCount = 2,
        )

        val mapped = assertMapped(result)
        assertEquals(0, mapped.targetStart)
        assertEquals(6, mapped.targetEnd)
        assertEquals(4, mapped.sourceStart)
        assertEquals(10, mapped.sourceEnd)
        assertEquals(6, mapped.rawContinuationLength)
        assertEquals(6, mapped.clampedLength)
        assertEquals(0, mapped.clampAmount)
        assertFalse(mapped.continuesToNext)
        assertEquals(2, mapped.segmentCount)
    }

    @Test
    fun `segment count at upper limit three maps accepted`() {
        val result = resolve(
            sourceStart = 0,
            sourceEnd = 5,
            sourceLength = 16,
            targetLength = 9,
            segmentCount = CrossPageOffsetLimits.MAX_CROSS_PAGE_SEGMENTS,
        )

        assertTrue(result is CrossPageOffsetState.Mapped)
        val mapped = result as CrossPageOffsetState.Mapped
        assertEquals(5, mapped.targetEnd)
        assertEquals(3, mapped.segmentCount)
        assertFalse(mapped.continuesToNext)
    }

    @Test
    fun `overflow clamps to target boundary and records trimmed amount`() {
        val result = resolve(
            sourceStart = 0,
            sourceEnd = 10,
            sourceLength = 20,
            targetLength = 6,
            segmentCount = 2,
        )

        val mapped = assertMapped(result)
        assertEquals(0, mapped.targetStart)
        assertEquals(6, mapped.targetEnd)
        assertEquals(10, mapped.rawContinuationLength)
        assertEquals(6, mapped.clampedLength)
        assertEquals(4, mapped.clampAmount)
        assertTrue(mapped.continuesToNext)
    }

    @Test
    fun `exact fit reports no continuation and no clamp`() {
        val result = resolve(
            sourceStart = 2,
            sourceEnd = 10,
            sourceLength = 20,
            targetLength = 8,
            segmentCount = 2,
        )

        val mapped = assertMapped(result)
        assertEquals(8, mapped.targetEnd)
        assertEquals(8, mapped.rawContinuationLength)
        assertEquals(0, mapped.clampAmount)
        assertFalse(mapped.continuesToNext)
    }

    @Test
    fun `request entry delegates to direct resolve with same fields`() {
        val request = CrossPageOffsetRequest(
            sourceStart = 3,
            sourceEnd = 9,
            sourceLength = 18,
            targetLength = 11,
            segmentCount = 2,
        )

        val viaRequest = CrossPageOffsetResolver.resolve(request)
        val direct = CrossPageOffsetResolver.resolve(
            sourceStart = request.sourceStart,
            sourceEnd = request.sourceEnd,
            sourceLength = request.sourceLength,
            targetLength = request.targetLength,
            segmentCount = request.segmentCount,
        )

        assertEquals(direct, viaRequest)
    }

    @Test
    fun `repeated resolve calls are idempotent and field-identical`() {
        val first = resolve(1, 7, 15, 10, 2)
        val second = resolve(1, 7, 15, 10, 2)

        assertEquals(first, second)
        val mapped = assertMapped(first)
        assertEquals(6, mapped.targetEnd)
        assertEquals(0, mapped.clampAmount)
    }

    // ---------- 六类拒绝 ----------

    @Test
    fun `zero source length rejects SOURCE_PAGE_EMPTY`() {
        val result = resolve(0, 3, sourceLength = 0, targetLength = 8, segmentCount = 1)

        assertRejected(result, CrossPageOffsetRejectReason.SOURCE_PAGE_EMPTY)
    }

    @Test
    fun `negative source length rejects SOURCE_PAGE_EMPTY`() {
        val result = resolve(0, 3, sourceLength = -4, targetLength = 8, segmentCount = 1)

        assertRejected(result, CrossPageOffsetRejectReason.SOURCE_PAGE_EMPTY)
    }

    @Test
    fun `zero target length rejects TARGET_PAGE_EMPTY`() {
        val result = resolve(0, 3, sourceLength = 10, targetLength = 0, segmentCount = 1)

        assertRejected(result, CrossPageOffsetRejectReason.TARGET_PAGE_EMPTY)
    }

    @Test
    fun `negative target length rejects TARGET_PAGE_EMPTY`() {
        val result = resolve(0, 3, sourceLength = 10, targetLength = -2, segmentCount = 1)

        assertRejected(result, CrossPageOffsetRejectReason.TARGET_PAGE_EMPTY)
    }

    @Test
    fun `reversed offsets reject OFFSET_REVERSED`() {
        val result = resolve(sourceStart = 8, sourceEnd = 4, sourceLength = 20, targetLength = 9, segmentCount = 2)

        assertRejected(result, CrossPageOffsetRejectReason.OFFSET_REVERSED)
    }

    @Test
    fun `negative start rejects OFFSET_OUT_OF_SOURCE`() {
        val result = resolve(sourceStart = -1, sourceEnd = 3, sourceLength = 10, targetLength = 8, segmentCount = 2)

        assertRejected(result, CrossPageOffsetRejectReason.OFFSET_OUT_OF_SOURCE)
    }

    @Test
    fun `end beyond source length rejects OFFSET_OUT_OF_SOURCE`() {
        val result = resolve(sourceStart = 2, sourceEnd = 11, sourceLength = 10, targetLength = 8, segmentCount = 2)

        assertRejected(result, CrossPageOffsetRejectReason.OFFSET_OUT_OF_SOURCE)
    }

    @Test
    fun `segment count over limit rejects SEGMENT_OVER_LIMIT`() {
        val result = resolve(0, 4, sourceLength = 12, targetLength = 10, segmentCount = 4)

        assertRejected(result, CrossPageOffsetRejectReason.SEGMENT_OVER_LIMIT)
    }

    @Test
    fun `empty source segment rejects EMPTY_AFTER_CLAMP`() {
        val result = resolve(sourceStart = 4, sourceEnd = 4, sourceLength = 20, targetLength = 12, segmentCount = 2)

        assertRejected(result, CrossPageOffsetRejectReason.EMPTY_AFTER_CLAMP)
    }

    // ---------- 校验顺序与边界 ----------

    @Test
    fun `first invalid reason wins in fixed validation order`() {
        // 同时触发：源页空、目标页空、倒挂、越界、段数超限；按固定顺序首类应为源页空。
        val result = CrossPageOffsetResolver.resolve(
            sourceStart = -3,
            sourceEnd = 999,
            sourceLength = 0,
            targetLength = 0,
            segmentCount = 9,
        )

        assertRejected(result, CrossPageOffsetRejectReason.SOURCE_PAGE_EMPTY)
    }

    @Test
    fun `rejected state carries non-empty human detail`() {
        val result = resolve(0, 5, sourceLength = 8, targetLength = 8, segmentCount = 4)

        val rejected = assertRejected(result, CrossPageOffsetRejectReason.SEGMENT_OVER_LIMIT)
        assertTrue(rejected.detail.isNotEmpty())
    }

    @Test
    fun `clamped interval never exceeds target page length`() {
        val targets = listOf(3, 6, 9, 12)
        for (targetLength in targets) {
            val result = resolve(0, 20, sourceLength = 30, targetLength = targetLength, segmentCount = 2)
            val mapped = assertMapped(result)
            assertTrue(mapped.targetEnd <= targetLength)
            assertEquals(mapped.targetEnd, mapped.clampedLength)
        }
    }

    @Test
    fun `upper limit constant anchors at three`() {
        assertEquals(3, CrossPageOffsetLimits.MAX_CROSS_PAGE_SEGMENTS)
    }

    // ---------- 夹具 ----------

    private fun resolve(
        sourceStart: Int,
        sourceEnd: Int,
        sourceLength: Int,
        targetLength: Int,
        segmentCount: Int,
    ): CrossPageOffsetState = CrossPageOffsetResolver.resolve(
        sourceStart = sourceStart,
        sourceEnd = sourceEnd,
        sourceLength = sourceLength,
        targetLength = targetLength,
        segmentCount = segmentCount,
    )

    private fun assertMapped(result: CrossPageOffsetState): CrossPageOffsetState.Mapped {
        assertTrue(result is CrossPageOffsetState.Mapped)
        return result as CrossPageOffsetState.Mapped
    }

    private fun assertRejected(
        result: CrossPageOffsetState,
        reason: CrossPageOffsetRejectReason,
    ): CrossPageOffsetState.Rejected {
        assertTrue(result is CrossPageOffsetState.Rejected)
        val rejected = result as CrossPageOffsetState.Rejected
        assertEquals(reason, rejected.reason)
        return rejected
    }
}
