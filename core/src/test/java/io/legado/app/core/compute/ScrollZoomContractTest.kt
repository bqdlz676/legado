package io.legado.app.core.compute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * [ScrollZoomContract] 卷轴无极缩放决策单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：对数映射单调、锚点不动点换算、松手就近吸附、过程中不吸附、
 * 上下限钳制与回弹幅度、空档 / 零档 / 零增量 / 非有限 / 锚点出界 / 边界倒置分别落显式
 * sealed 分支。每条用例标注「改坏哪条生产规则会让它红」。本文件不改动生产件，不跑编译、
 * 不接渲染层；不量字（W81）、不排节奏（W88）。
 */
class ScrollZoomContractTest {

    private val bounds = ContentBounds(width = 1000f, height = 800f)
    private val anchor = ZoomAnchor(x = 300f, y = 200f, content = bounds)
    private val tiers = listOf(14f, 18f, 22f, 28f)

    private fun context(
        baseScale: Float = 1f,
        minScale: Float = 0.5f,
        maxScale: Float = 2f,
        baseFontSizePx: Float = 18f,
        tiers: List<Float> = this.tiers,
        phase: ZoomPhase = ZoomPhase.ACTIVE,
        currentOffset: AnchorOffset? = null,
    ) = ZoomContext(baseScale, minScale, maxScale, baseFontSizePx, tiers, phase, currentOffset)

    private fun gesture(ratio: Float, anchor: ZoomAnchor = this.anchor) =
        PinchGesture(spanRatio = ratio, anchor = anchor)

    /** 取拒绝原因；非拒绝态交类型断言卡住，不静默兜底。 */
    private fun rejectReason(result: ZoomResult): String = when (result) {
        is ZoomResult.InsufficientData -> result.reason
        else -> error("期望 InsufficientData，实际 $result")
    }

    @Test
    fun `放大增量倍率高于基准`() {
        // 红点：比值 >1 却未抬升倍率，或对数映射把放大压成缩小，本用例红。
        val result = ScrollZoomContract.zoom(gesture(1.5f), context())
        assertTrue(result is ZoomResult.Zoomed)
        assertEquals(1.5f, (result as ZoomResult.Zoomed).scale, 1e-6f)
    }

    @Test
    fun `缩小增量倍率低于基准`() {
        // 红点：比值 <1 却未压低倍率，本用例红。
        val result = ScrollZoomContract.zoom(gesture(2f / 3f), context())
        assertTrue(result is ZoomResult.Zoomed)
        assertEquals(2f / 3f, (result as ZoomResult.Zoomed).scale, 1e-6f)
    }

    @Test
    fun `对数映射等比步进单调`() {
        // 红点：比值递增而倍率未严格递增（对数映射非单调），本用例红。
        val scales = listOf(1.2f, 1.5f, 2.0f).map { ratio ->
            (ScrollZoomContract.zoom(gesture(ratio), context()) as ZoomResult.Zoomed).scale
        }
        assertTrue(scales[0] < scales[1])
        assertTrue(scales[1] < scales[2])
    }

    @Test
    fun `锚点偏移按不动点公式换算`() {
        // 红点：偏移未按 o_new = o_old + p·(s_new − s_old) 换算，锚点会在缩放中漂移，本用例红。
        val result = ScrollZoomContract.zoom(gesture(1.5f), context())
        val zoomed = result as ZoomResult.Zoomed
        assertEquals(anchor.x * 0.5f, zoomed.anchorOffset.dx, 1e-6f)
        assertEquals(anchor.y * 0.5f, zoomed.anchorOffset.dy, 1e-6f)
    }

    @Test
    fun `重排后锚点仍落同一视口点`() {
        // 红点：施加偏移后锚点视口坐标前后不一致（不动点被破坏），本用例红。
        val oldScale = 1f
        val result = ScrollZoomContract.zoom(gesture(1.5f), context())
        val zoomed = result as ZoomResult.Zoomed
        val newScale = zoomed.scale
        val vxOld = anchor.x * oldScale
        val vyOld = anchor.y * oldScale
        val vxNew = anchor.x * newScale - zoomed.anchorOffset.dx
        val vyNew = anchor.y * newScale - zoomed.anchorOffset.dy
        assertEquals(vxOld, vxNew, 1e-6f)
        assertEquals(vyOld, vyNew, 1e-6f)
    }

    @Test
    fun `松手吸附最近字号档`() {
        // 红点：1.25 倍率未就近吸附到 22px 档（22/18 ≈ 1.222），或错吸到 28px 档，本用例红。
        val result = ScrollZoomContract.settle(1.25f, context(phase = ZoomPhase.SETTLED))
        assertTrue(result is ZoomResult.Snapped)
        val snapped = result as ZoomResult.Snapped
        assertEquals(22f / 18f, snapped.scale, 1e-6f)
        assertTrue(snapped.reason.contains("22"))
    }

    @Test
    fun `缩放过程中不吸附档位`() {
        // 红点：进行中预览把 1.25 倍率取整到最近档（1.222），过程中出现跳档，本用例红。
        val result = ScrollZoomContract.zoom(gesture(1.25f), context())
        val zoomed = result as ZoomResult.Zoomed
        assertEquals(1.25f, zoomed.scale, 1e-6f)
        val tierRatios = tiers.map { it / 18f }
        tierRatios.forEach { tierRatio ->
            assertTrue(abs(zoomed.scale - tierRatio) > 1e-3f)
        }
    }

    @Test
    fun `到上限钳制`() {
        // 红点：超上限未夹回 2.0，或到限标记错标 BOTTOM，本用例红。
        val result = ScrollZoomContract.zoom(gesture(3f), context())
        assertTrue(result is ZoomResult.Clamped)
        val clamped = result as ZoomResult.Clamped
        assertEquals(2f, clamped.scale, 1e-6f)
        assertEquals(ZoomLimit.TOP, clamped.atLimit)
    }

    @Test
    fun `到下限钳制`() {
        // 红点：破下限未夹回 0.5，或到限标记错标 TOP，本用例红。
        val result = ScrollZoomContract.zoom(gesture(0.25f), context())
        assertTrue(result is ZoomResult.Clamped)
        val clamped = result as ZoomResult.Clamped
        assertEquals(0.5f, clamped.scale, 1e-6f)
        assertEquals(ZoomLimit.BOTTOM, clamped.atLimit)
    }

    @Test
    fun `回弹幅度随超限量且封顶`() {
        // 红点：回弹幅度未按超限量 × 系数换算，或超量过大未触封顶，本用例红。
        val overshoot = ScrollZoomContract.zoom(gesture(4f), context()) as ZoomResult.Clamped
        assertEquals(ScrollZoomContract.MAX_REBOUND_AMPLITUDE, overshoot.reboundAmplitude, 1e-6f)

        val mild = ScrollZoomContract.zoom(gesture(2.4f), context()) as ZoomResult.Clamped
        val expected = (2.4f - 2f) * ScrollZoomContract.REBOUND_FACTOR
        assertEquals(expected, mild.reboundAmplitude, 1e-6f)
        assertTrue(mild.reboundAmplitude < ScrollZoomContract.MAX_REBOUND_AMPLITUDE)
    }

    @Test
    fun `档位为空拒绝`() {
        // 红点：空档位表被猜默认档兜底，或未落 InsufficientData，本用例红。
        val result = ScrollZoomContract.zoom(gesture(1.2f), context(tiers = emptyList()))
        assertTrue(result is ZoomResult.InsufficientData)
        assertTrue(rejectReason(result).isNotBlank())
    }

    @Test
    fun `字号档零拒绝`() {
        // 红点：含 0px 档位被当作合法档参与就近吸附，本用例红。
        val result = ScrollZoomContract.zoom(gesture(1.2f), context(tiers = listOf(0f, 18f)))
        assertTrue(result is ZoomResult.InsufficientData)
        assertTrue(rejectReason(result).contains("0"))
    }

    @Test
    fun `同输入结果确定性`() {
        // 红点：同规格两次决策倍率 / 偏移不一致（混入随机量或状态泄漏），本用例红。
        val first = ScrollZoomContract.zoom(gesture(1.5f), context()) as ZoomResult.Zoomed
        val second = ScrollZoomContract.zoom(gesture(1.5f), context()) as ZoomResult.Zoomed
        assertEquals(first.scale, second.scale, 1e-6f)
        assertEquals(first.anchorOffset.dx, second.anchorOffset.dx, 1e-6f)
        assertEquals(first.anchorOffset.dy, second.anchorOffset.dy, 1e-6f)
    }

    @Test
    fun `增量为零拒绝`() {
        // 红点：跨度比 1（无形变）仍产出缩放决策，本用例红。
        val result = ScrollZoomContract.zoom(gesture(1f), context())
        assertTrue(result is ZoomResult.InsufficientData)
        assertTrue(rejectReason(result).contains("0"))
    }

    @Test
    fun `非有限增量拒绝`() {
        // 红点：NaN / 无穷跨度比未被拦截，流入对数映射产生 NaN 倍率，本用例红。
        val result = ScrollZoomContract.zoom(gesture(Float.NaN), context())
        assertTrue(result is ZoomResult.InsufficientData)
        assertTrue(rejectReason(result).isNotBlank())
    }

    @Test
    fun `锚点在内容外拒绝`() {
        // 红点：锚点投影到内容边界之外仍作不动点换算，本用例红。
        val outside = ZoomAnchor(x = 1200f, y = 200f, content = bounds)
        val result = ScrollZoomContract.zoom(gesture(1.2f), context())
        val resultWithOutside = ScrollZoomContract.zoom(gesture(1.2f).copy(anchor = outside), context())
        assertTrue(result is ZoomResult.Zoomed)
        assertTrue(resultWithOutside is ZoomResult.InsufficientData)
        assertTrue(rejectReason(resultWithOutside).contains("之外"))
    }

    @Test
    fun `进行中锁定翻页且不重排落定解锁可重排`() {
        // 红点：进行中允许翻页 / 触发重排，或落定后仍锁翻页 / 禁重排，本用例红。
        assertTrue(ScrollZoomContract.pageTurnLocked(ZoomPhase.ACTIVE))
        assertFalse(ScrollZoomContract.shouldRelayout(ZoomPhase.ACTIVE))
        assertFalse(ScrollZoomContract.pageTurnLocked(ZoomPhase.SETTLED))
        assertTrue(ScrollZoomContract.shouldRelayout(ZoomPhase.SETTLED))
    }

    @Test
    fun `落定倍率非正拒绝`() {
        // 红点：0 倍率进入就近吸附，产生除零或负档位倍率，本用例红。
        val result = ScrollZoomContract.settle(0f, context(phase = ZoomPhase.SETTLED))
        assertTrue(result is ZoomResult.InsufficientData)
        assertTrue(rejectReason(result).isNotBlank())
    }

    @Test
    fun `上下限倒置拒绝`() {
        // 红点：下限大于上限的非法边界未被拦截，钳制分支无从成立，本用例红。
        val result = ScrollZoomContract.zoom(gesture(1.2f), context(minScale = 2f, maxScale = 0.5f))
        assertTrue(result is ZoomResult.InsufficientData)
        assertTrue(rejectReason(result).contains("倒置"))
    }
}
