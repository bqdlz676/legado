package io.legado.app.core.text.layout.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 叠层批语分层内核单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：未知层兜底 COMMENT 双标、空盒不参与叠放、非有限坐标判坏、
 * 负宽高钳 0、按层号升序稳定排队、同层互盖标 clash、跨层按层号判上下留 occluded、
 * 完整包含标 contained、总面积超上限标 dense、三模式让位与失败留原盒、统计逐项对账。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class OverlayKernelTest {

    /** 夹具：10 格单位矩形。 */
    private fun box(layer: Layer, x: Float, y: Float, w: Float, h: Float, assumed: Boolean = false) =
        Box.create(layer, x, y, w, h, assumed)

    @Test
    fun `未知层归 COMMENT 并标 invalid 与 assumed 可识别层不标痕`() {
        // 改坏兜底映射：认不出的层落到别的层或丢标，本用例红。
        val ghost = ZOrder.resolve("ghost-note")
        assertEquals(Layer.COMMENT, ghost.layer)
        assertTrue(ghost.invalid)
        assertTrue(ghost.assumed)

        val none = ZOrder.resolve(null)
        assertEquals(Layer.COMMENT, none.layer)
        assertTrue(none.invalid)
        assertTrue(none.assumed)

        // 大小写与首尾空白不敏感；可识别层不留兜底痕。
        val seal = ZOrder.resolve(" seal ")
        assertEquals(Layer.SEAL, seal.layer)
        assertFalse(seal.invalid)
        assertFalse(seal.assumed)
    }

    @Test
    fun `宽或高为零判 invalid 空盒不参与叠放`() {
        // 改坏空盒裁决：零尺寸盒进叠放序列或被算成交叠，本用例红。
        val zeroW = box(Layer.BODY, 0f, 0f, 0f, 10f)
        val zeroH = box(Layer.BODY, 0f, 0f, 10f, 0f)
        assertTrue(zeroW.invalid)
        assertTrue(zeroH.invalid)

        val result = Stack.stack(listOf(zeroW, zeroH))
        assertTrue(result.ordered.isEmpty())
        assertEquals(0, result.clashCount)
    }

    @Test
    fun `坐标非有限判 invalid`() {
        // 改坏有限性检查：NaN / Inf 进几何会污染交叠面积，本用例红。
        val nan = box(Layer.MARK, Float.NaN, 0f, 10f, 10f)
        val inf = box(Layer.MARK, 0f, Float.POSITIVE_INFINITY, 10f, 10f)
        assertTrue(nan.invalid)
        assertTrue(inf.invalid)
    }

    @Test
    fun `负宽高钳到零并标 clamped`() {
        // 改坏钳制：负值保留原尺寸或丢 clamped 痕，本用例红。
        val b = box(Layer.COMMENT, 1f, 2f, -5f, -3f)
        assertTrue(b.clamped)
        assertTrue(b.invalid)
        assertEquals(0f, b.w, 0.001f)
        assertEquals(0f, b.h, 0.001f)
    }

    @Test
    fun `按层号升序稳定叠放同层保持入参次序`() {
        // 改坏排序：层号次序颠倒或同层次序随遍历漂移，本用例红。
        val seal = box(Layer.SEAL, 0f, 0f, 10f, 10f)
        val body = box(Layer.BODY, 0f, 0f, 10f, 10f)
        val markFirst = box(Layer.MARK, 0f, 0f, 10f, 10f)
        val markSecond = box(Layer.MARK, 20f, 0f, 10f, 10f)

        val result = Stack.stack(listOf(seal, body, markFirst, markSecond))
        assertEquals(
            listOf(Layer.BODY, Layer.MARK, Layer.MARK, Layer.SEAL),
            result.ordered.map { it.box.layer },
        )
        // 稳定：同层两条保持入参先后。
        assertEquals(markFirst.box, result.ordered[1].box)
        assertEquals(markSecond.box, result.ordered[2].box)
    }

    @Test
    fun `同层交叠双方标 sameLayerClash`() {
        // 改坏同层裁决：同层互盖不标 clash 或只标一方，本用例红。
        val c1 = box(Layer.COMMENT, 0f, 0f, 20f, 20f)
        val c2 = box(Layer.COMMENT, 10f, 10f, 20f, 20f)

        val result = Stack.stack(listOf(c1, c2))
        assertEquals(1, result.clashCount)
        assertTrue(result.ordered.all { it.sameLayerClash })
    }

    @Test
    fun `跨层交叠层号小者被压标 occluded 留痕`() {
        // 改坏上下判定：被压方与在上方标反，本用例红。
        val mark = box(Layer.MARK, 0f, 0f, 30f, 30f)
        val comment = box(Layer.COMMENT, 10f, 10f, 20f, 20f)

        val result = Stack.stack(listOf(comment, mark))
        assertEquals(1, result.occludedCount)
        val markRecord = result.ordered.single { it.box.layer == Layer.MARK }
        val commentRecord = result.ordered.single { it.box.layer == Layer.COMMENT }
        assertTrue(markRecord.occluded)
        assertFalse(commentRecord.occluded)
    }

    @Test
    fun `完整包含标 contained`() {
        // 改坏包含判定：包含关系漏标或边界相接误判，本用例红。
        val big = box(Layer.BODY, 0f, 0f, 40f, 40f)
        val small = box(Layer.SMALLNOTE, 10f, 10f, 10f, 10f)

        val result = Stack.stack(listOf(big, small))
        val smallRecord = result.ordered.single { it.box.layer == Layer.SMALLNOTE }
        assertTrue(smallRecord.contained)
        assertEquals(1, result.containedCount)
    }

    @Test
    fun `交叠总面积超上限标 dense`() {
        // 改坏密度判定：超上限不标 dense 或面积合计漏对，本用例红。
        val boxes = (0..3).map { box(Layer.COMMENT, it * 2f, 0f, 20f, 20f) }
        val result = Stack.stack(boxes, maxOverlapArea = 1f)
        assertTrue(result.dense)
        assertTrue(result.totalOverlapArea > 1f)
        assertTrue(result.maxOverlapArea > 0f)
    }

    @Test
    fun `三模式让位各生效失败保留原盒空正文盒判 invalid`() {
        val body = box(Layer.BODY, 0f, 0f, 40f, 40f)

        // SHIFT：外移后与正文不相交。
        val overlap = box(Layer.COMMENT, 20f, 20f, 20f, 20f)
        val shift = Yield.yield(overlap, body, YieldMode.SHIFT)
        assertTrue(shift.succeeded)
        assertFalse(shift.failed)
        assertEquals(0f, shift.box.intersectArea(body), 0.001f)

        // INSET：缩在正文内并留内边距。
        val small = box(Layer.COMMENT, 0f, 0f, 10f, 10f)
        val inset = Yield.yield(small, body, YieldMode.INSET, gap = 2f)
        assertTrue(inset.succeeded)
        assertTrue(body.contains(inset.box))

        // CLIP：越界部分裁掉并标 clipped，留存交集。
        val out = box(Layer.COMMENT, 30f, 30f, 20f, 20f)
        val clip = Yield.yield(out, body, YieldMode.CLIP)
        assertTrue(clip.succeeded)
        assertTrue(clip.clipped)
        assertEquals(10f, clip.box.w, 0.001f)
        assertEquals(10f, clip.box.h, 0.001f)

        // INSET 装不下：判 failed，原批语盒保留，不静默丢。
        val huge = box(Layer.COMMENT, 0f, 0f, 60f, 60f)
        val insetFail = Yield.yield(huge, body, YieldMode.INSET)
        assertTrue(insetFail.failed)
        assertEquals(huge, insetFail.box)

        // CLIP 完全在外无留存：判 failed，原盒保留。
        val away = box(Layer.COMMENT, 100f, 100f, 20f, 20f)
        val clipFail = Yield.yield(away, body, YieldMode.CLIP)
        assertTrue(clipFail.failed)
        assertEquals(away, clipFail.box)

        // 正文盒为空：判 bodyInvalid，原盒直返。
        val emptyBody = box(Layer.BODY, 0f, 0f, 0f, 0f)
        val invalid = Yield.yield(overlap, emptyBody, YieldMode.SHIFT)
        assertTrue(invalid.bodyInvalid)
        assertEquals(overlap, invalid.box)
    }

    @Test
    fun `统计计数与输入叠放让位逐项一致`() {
        // 改坏汇总：任一类计数与输入对不上，本用例红。
        val boxes = listOf(
            box(Layer.BODY, 0f, 0f, 40f, 40f),
            box(Layer.MARK, 5f, 5f, 10f, 10f),
            box(Layer.COMMENT, 0f, 0f, 0f, 10f),
            box(Layer.SEAL, 1f, 1f, 5f, 5f, assumed = true),
            box(Layer.SMALLNOTE, 0f, 0f, -4f, 6f),
        )
        val stack = Stack.stack(boxes)

        val body = box(Layer.BODY, 0f, 0f, 40f, 40f)
        val yields = listOf(
            Yield.yield(box(Layer.COMMENT, 20f, 20f, 20f, 20f), body, YieldMode.SHIFT),
            Yield.yield(box(Layer.COMMENT, 0f, 0f, 10f, 10f), body, YieldMode.INSET),
            Yield.yield(box(Layer.COMMENT, 30f, 30f, 20f, 20f), body, YieldMode.CLIP),
            Yield.yield(box(Layer.COMMENT, 0f, 0f, 60f, 60f), body, YieldMode.INSET),
            Yield.yield(box(Layer.COMMENT, 100f, 100f, 20f, 20f), body, YieldMode.CLIP),
        )

        val stats = OverlayStats.summarize(boxes, stack, yields)
        assertEquals(5, stats.boxCount)
        assertEquals(1, stats.byLayer[Layer.BODY])
        assertEquals(1, stats.byLayer[Layer.MARK])
        assertEquals(1, stats.byLayer[Layer.COMMENT])
        assertEquals(1, stats.byLayer[Layer.SEAL])
        assertEquals(1, stats.byLayer[Layer.SMALLNOTE])
        assertEquals(1, stats.invalidCount)
        assertEquals(1, stats.assumedCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(1, stats.clippedCount)
        assertEquals(2, stats.failedCount)
        assertEquals(3, stats.commentYieldSuccessCount)
        assertEquals(stack.maxOverlapArea, stats.maxOverlapArea, 0.001f)
        assertEquals(stack.occludedBoxCount, stats.occludedBoxCount)
    }
}
