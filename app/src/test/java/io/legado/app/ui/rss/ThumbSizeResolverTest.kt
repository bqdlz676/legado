package io.legado.app.ui.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ThumbSizeResolver] 与 [ThumbSizeState] / [ThumbSizeRequest] 纯状态机单测。
 *
 * 覆盖：三档默认长边、档名大小写 / 空白解析、档位未知拒绝、源图宽 / 高非正拒绝、显式目标边长
 * 非正与超 4096 拒绝、横宽 / 竖长极端比例拒绝、恰 16:1 临界不夹取、源图低于最小档拒绝、
 * 上采样超限拒绝、放大比限内放行、裁切比约分、正方形 1:1、竖图宽高比、显式边长覆盖档默认、
 * 拒绝态回源实测尺寸、幂等、留痕事件序列。
 * 每个 sealed 分支与每条拒绝码至少一条断言；本件不跑编译，红绿只认云端 CI；断言均为可失败断言。
 */
class ThumbSizeResolverTest {

    private fun resolvedOf(state: ThumbSizeState): ThumbSizeState.Resolved =
        state as ThumbSizeState.Resolved

    private fun rejectedOf(state: ThumbSizeState): ThumbSizeState.Rejected =
        state as ThumbSizeState.Rejected

    @Test
    fun `small tier resolves to small long edge`() {
        val state = ThumbSizeResolver.resolve("small", 240, 160)

        val resolved = resolvedOf(state)
        assertEquals(ThumbSizeTier.SMALL, resolved.tier)
        assertEquals(120, resolved.targetLongEdge)
        assertEquals(80, resolved.targetShortEdge)
        assertEquals(0.5f, resolved.upscaleRatio, 1e-6f)
    }

    @Test
    fun `medium tier resolves to medium long edge`() {
        val state = ThumbSizeResolver.resolve("medium", 480, 320)

        val resolved = resolvedOf(state)
        assertEquals(ThumbSizeTier.MEDIUM, resolved.tier)
        assertEquals(240, resolved.targetLongEdge)
        assertEquals(160, resolved.targetShortEdge)
    }

    @Test
    fun `large tier resolves to large long edge`() {
        val state = ThumbSizeResolver.resolve("large", 960, 640)

        val resolved = resolvedOf(state)
        assertEquals(ThumbSizeTier.LARGE, resolved.tier)
        assertEquals(480, resolved.targetLongEdge)
        assertEquals(320, resolved.targetShortEdge)
    }

    @Test
    fun `tier name case and spacing insensitive`() {
        val state = ThumbSizeResolver.resolve("  Medium ", 320, 240)

        val resolved = resolvedOf(state)
        assertEquals(ThumbSizeTier.MEDIUM, resolved.tier)
        assertEquals(240, resolved.targetLongEdge)
    }

    @Test
    fun `blank tier name rejected as unknown tier`() {
        val state = ThumbSizeResolver.resolve("   ", 240, 160)

        val rejected = rejectedOf(state)
        assertEquals(ThumbSizeRejectReason.UNKNOWN_TIER, rejected.reason)
        assertEquals(240, rejected.sourceWidth)
        assertEquals(160, rejected.sourceHeight)
    }

    @Test
    fun `unknown tier name rejected as unknown tier`() {
        val state = ThumbSizeResolver.resolve("huge", 240, 160)

        val rejected = rejectedOf(state)
        assertEquals(ThumbSizeRejectReason.UNKNOWN_TIER, rejected.reason)
        assertTrue(rejected.detail.contains("档位"))
    }

    @Test
    fun `zero source width rejected as source non positive`() {
        val state = ThumbSizeResolver.resolve("small", 0, 160)

        val rejected = rejectedOf(state)
        assertEquals(ThumbSizeRejectReason.SOURCE_NON_POSITIVE, rejected.reason)
    }

    @Test
    fun `negative source height rejected as source non positive`() {
        val state = ThumbSizeResolver.resolve("small", 240, -5)

        val rejected = rejectedOf(state)
        assertEquals(ThumbSizeRejectReason.SOURCE_NON_POSITIVE, rejected.reason)
    }

    @Test
    fun `explicit target edge zero rejected as target non positive`() {
        val state = ThumbSizeResolver.resolve(
            tier = ThumbSizeTier.SMALL,
            sourceWidth = 240,
            sourceHeight = 160,
            targetEdgePx = 0,
        )

        val rejected = rejectedOf(state)
        assertEquals(ThumbSizeRejectReason.TARGET_NON_POSITIVE, rejected.reason)
    }

    @Test
    fun `explicit target edge negative rejected as target non positive`() {
        val state = ThumbSizeResolver.resolve(
            tier = ThumbSizeTier.SMALL,
            sourceWidth = 240,
            sourceHeight = 160,
            targetEdgePx = -10,
        )

        val rejected = rejectedOf(state)
        assertEquals(ThumbSizeRejectReason.TARGET_NON_POSITIVE, rejected.reason)
    }

    @Test
    fun `explicit target edge over max side rejected as target non positive`() {
        val state = ThumbSizeResolver.resolve(
            tier = ThumbSizeTier.SMALL,
            sourceWidth = 240,
            sourceHeight = 160,
            targetEdgePx = ThumbSizeLimits.MAX_SIDE_PX + 1,
        )

        val rejected = rejectedOf(state)
        assertEquals(ThumbSizeRejectReason.TARGET_NON_POSITIVE, rejected.reason)
    }

    @Test
    fun `extreme wide ratio rejected`() {
        val state = ThumbSizeResolver.resolve("small", 1000, 50)

        val rejected = rejectedOf(state)
        assertEquals(ThumbSizeRejectReason.EXTREME_RATIO, rejected.reason)
    }

    @Test
    fun `extreme tall ratio rejected`() {
        val state = ThumbSizeResolver.resolve("small", 50, 1000)

        val rejected = rejectedOf(state)
        assertEquals(ThumbSizeRejectReason.EXTREME_RATIO, rejected.reason)
    }

    @Test
    fun `ratio exactly sixteen to one passes extreme guard`() {
        val state = ThumbSizeResolver.resolve("small", 320, 20)

        val resolved = resolvedOf(state)
        assertEquals(16.0f, resolved.aspectRatio, 1e-6f)
        assertEquals(120, resolved.targetLongEdge)
        assertEquals(8, resolved.targetShortEdge)
    }

    @Test
    fun `source below minimum tier rejected`() {
        val state = ThumbSizeResolver.resolve("small", 100, 80)

        val rejected = rejectedOf(state)
        assertEquals(ThumbSizeRejectReason.SOURCE_BELOW_MIN_TIER, rejected.reason)
    }

    @Test
    fun `upscale exceeded rejected`() {
        val state = ThumbSizeResolver.resolve("large", 120, 90)

        val rejected = rejectedOf(state)
        assertEquals(ThumbSizeRejectReason.UPSCALE_EXCEEDED, rejected.reason)
    }

    @Test
    fun `upscale within limit passes`() {
        val state = ThumbSizeResolver.resolve("medium", 200, 150)

        val resolved = resolvedOf(state)
        assertEquals(240, resolved.targetLongEdge)
        assertEquals(180, resolved.targetShortEdge)
        assertTrue(resolved.upscaleRatio <= ThumbSizeLimits.MAX_UPSCALE_RATIO)
    }

    @Test
    fun `crop ratio reduced to coprime pair`() {
        val state = ThumbSizeResolver.resolve("small", 800, 600)

        val resolved = resolvedOf(state)
        assertEquals(4, resolved.ratioWidth)
        assertEquals(3, resolved.ratioHeight)
        assertEquals(800f / 600f, resolved.aspectRatio, 1e-6f)
    }

    @Test
    fun `square image ratio one to one`() {
        val state = ThumbSizeResolver.resolve("medium", 300, 300)

        val resolved = resolvedOf(state)
        assertEquals(1, resolved.ratioWidth)
        assertEquals(1, resolved.ratioHeight)
        assertEquals(1f, resolved.aspectRatio, 1e-6f)
    }

    @Test
    fun `vertical image keeps aspect below one`() {
        val state = ThumbSizeResolver.resolve("small", 160, 240)

        val resolved = resolvedOf(state)
        assertTrue(resolved.aspectRatio < 1f)
        assertEquals(120, resolved.targetLongEdge)
        assertEquals(80, resolved.targetShortEdge)
    }

    @Test
    fun `explicit target edge honored over tier default`() {
        val state = ThumbSizeResolver.resolve(
            tier = ThumbSizeTier.SMALL,
            sourceWidth = 400,
            sourceHeight = 300,
            targetEdgePx = 200,
        )

        val resolved = resolvedOf(state)
        assertEquals(200, resolved.targetLongEdge)
        assertEquals(150, resolved.targetShortEdge)
    }

    @Test
    fun `rejected state keeps measured source dims`() {
        val state = ThumbSizeResolver.resolve(
            request = ThumbSizeRequest(
                tier = ThumbSizeTier.MEDIUM,
                sourceWidth = 0,
                sourceHeight = 0,
                targetEdgePx = null,
            ),
        )

        val rejected = rejectedOf(state)
        assertEquals(ThumbSizeRejectReason.SOURCE_NON_POSITIVE, rejected.reason)
        assertEquals(0, rejected.sourceWidth)
        assertEquals(0, rejected.sourceHeight)
        assertFalse(rejected.detail.isBlank())
    }

    @Test
    fun `resolve is idempotent across calls`() {
        val first = ThumbSizeResolver.resolve("medium", 320, 240)
        val second = ThumbSizeResolver.resolve("medium", 320, 240)

        val a = resolvedOf(first)
        val b = resolvedOf(second)
        assertEquals(a.targetLongEdge, b.targetLongEdge)
        assertEquals(a.targetShortEdge, b.targetShortEdge)
        assertEquals(a.ratioWidth, b.ratioWidth)
        assertEquals(a.ratioHeight, b.ratioHeight)
    }

    @Test
    fun `resolved path records request edges and recorded events`() {
        val request = ThumbSizeRequest(
            tier = ThumbSizeTier.LARGE,
            sourceWidth = 640,
            sourceHeight = 480,
            targetEdgePx = null,
        )

        val (state, events) = ThumbSizeResolver.resolveWithEvents(request)

        assertTrue(state is ThumbSizeState.Resolved)
        assertNotNull(events.firstOrNull { it is ThumbSizeEvent.Requested })
        assertNotNull(events.firstOrNull { it is ThumbSizeEvent.EdgesComputed })
        assertNotNull(events.firstOrNull { it is ThumbSizeEvent.Recorded })
        assertEquals(3, events.size)
    }

    @Test
    fun `rejected path records request and recorded events`() {
        val request = ThumbSizeRequest(
            tier = ThumbSizeTier.LARGE,
            sourceWidth = 10,
            sourceHeight = 10,
            targetEdgePx = null,
        )

        val (state, events) = ThumbSizeResolver.resolveWithEvents(request)

        assertTrue(state is ThumbSizeState.Rejected)
        assertNotNull(events.firstOrNull { it is ThumbSizeEvent.Requested })
        assertNotNull(events.firstOrNull { it is ThumbSizeEvent.Recorded })
        assertFalse(events.any { it is ThumbSizeEvent.EdgesComputed })
    }
}
