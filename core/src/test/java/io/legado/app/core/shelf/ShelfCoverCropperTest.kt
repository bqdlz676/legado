package io.legado.app.core.shelf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架封面等比裁切与圆角收窄计算器单测（纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 对账口径（逐字回源 `core/src/main/java/io/legado/app/core/shelf/ShelfCoverCropper.kt`）：
 * - 居中裁切：源比 > 槽比裁左右，源比 < 槽比裁上下，两比相等不裁；奇数余量落左 / 上，多余像素落右 / 下；
 * - 绘制矩形恒为槽尺寸、原点 (0,0)；
 * - 圆角：负、超短边半值拒绝；超收窄比例 / 极小卡收窄并回报原值；其余按期望保留；
 * - 同输入两次裁决逐字段幂等；结果不依赖哈希序。
 *
 * 每条用例标注「改哪一条生产规则会让它红」；生产件只读，本文件不改动同包既有件。
 */
class ShelfCoverCropperTest {

    private fun crop(
        sourceWidth: Int,
        sourceHeight: Int,
        slotWidth: Int,
        slotHeight: Int,
        expectedRadius: Int,
    ) = ShelfCoverCropper.crop(sourceWidth, sourceHeight, slotWidth, slotHeight, expectedRadius)

    private fun cropped(state: ShelfCoverState): ShelfCoverState.Cropped =
        state as ShelfCoverState.Cropped

    private fun narrowed(state: ShelfCoverState): ShelfCoverState.NarrowedRadius =
        state as ShelfCoverState.NarrowedRadius

    private fun rejected(state: ShelfCoverState): ShelfCoverState.Rejected =
        state as ShelfCoverState.Rejected

    @Test
    fun `阈值常量-收窄比例与极小卡短边落定值`() {
        // 红点：常量表被改值（比例漂移 / 极小卡阈值放宽），本用例红。
        assertEquals(0.25, ShelfCoverLimits.RADIUS_NARROW_FRACTION.toDouble(), 1e-9)
        assertEquals(0.20, ShelfCoverLimits.TINY_CARD_RADIUS_FRACTION.toDouble(), 1e-9)
        assertEquals(24, ShelfCoverLimits.MIN_SLOT_SHORT_EDGE)
    }

    @Test
    fun `宽图-左右居中裁出等比源矩形`() {
        // 红点：宽图改裁上下 / 不居中 / 裁出宽度算错，本用例红。
        val state = cropped(crop(sourceWidth = 300, sourceHeight = 200, slotWidth = 120, slotHeight = 160, expectedRadius = 16))
        val rect = state.result.sourceRect
        assertEquals(75, rect.left)
        assertEquals(0, rect.top)
        assertEquals(225, rect.right)
        assertEquals(200, rect.bottom)
        assertEquals(150, rect.width)
        assertEquals(200, rect.height)
    }

    @Test
    fun `高图-上下居中裁出等比源矩形`() {
        // 红点：高图改裁左右 / 不居中 / 裁出高度算错，本用例红。
        val state = cropped(crop(sourceWidth = 200, sourceHeight = 300, slotWidth = 120, slotHeight = 160, expectedRadius = 16))
        val rect = state.result.sourceRect
        assertEquals(0, rect.left)
        assertEquals(16, rect.top)
        assertEquals(200, rect.right)
        assertEquals(283, rect.bottom)
        assertEquals(200, rect.width)
        assertEquals(267, rect.height)
    }

    @Test
    fun `正方图-两比相等整图不裁`() {
        // 红点：等比图仍被裁出边距，本用例红。
        val state = cropped(crop(sourceWidth = 200, sourceHeight = 200, slotWidth = 100, slotHeight = 100, expectedRadius = 16))
        val rect = state.result.sourceRect
        assertEquals(0, rect.left)
        assertEquals(0, rect.top)
        assertEquals(200, rect.right)
        assertEquals(200, rect.bottom)
    }

    @Test
    fun `横槽-宽槽按槽比裁高图上下`() {
        // 红点：横槽沿用竖槽比 / 裁剪方向反了，本用例红。
        val state = cropped(crop(sourceWidth = 120, sourceHeight = 200, slotWidth = 160, slotHeight = 120, expectedRadius = 12))
        val rect = state.result.sourceRect
        assertEquals(0, rect.left)
        assertEquals(55, rect.top)
        assertEquals(120, rect.right)
        assertEquals(145, rect.bottom)
    }

    @Test
    fun `竖槽-窄槽按槽比裁宽图左右`() {
        // 红点：竖槽沿用横槽比 / 裁剪方向反了，本用例红。
        val state = cropped(crop(sourceWidth = 300, sourceHeight = 200, slotWidth = 100, slotHeight = 160, expectedRadius = 12))
        val rect = state.result.sourceRect
        assertEquals(87, rect.left)
        assertEquals(0, rect.top)
        assertEquals(212, rect.right)
        assertEquals(200, rect.bottom)
    }

    @Test
    fun `圆角超槽短边半值-显式拒绝不裁`() {
        // 红点：超半值被收窄放行 / 静默截到半值，本用例红。
        val state = rejected(crop(sourceWidth = 200, sourceHeight = 200, slotWidth = 100, slotHeight = 100, expectedRadius = 51))
        assertEquals(ShelfCoverRejectReason.RADIUS_EXCEEDS_HALF, state.reason)
        assertTrue(state.detail.contains("51"))
    }

    @Test
    fun `圆角超收窄比例-收窄到上限并回报原值`() {
        // 红点：超比例被原样保留 / 收窄后不回报原始值，本用例红。
        val state = narrowed(crop(sourceWidth = 200, sourceHeight = 200, slotWidth = 100, slotHeight = 100, expectedRadius = 40))
        assertEquals(40, state.originalRadius)
        assertEquals(25, state.result.effectiveRadius)
    }

    @Test
    fun `圆角在收窄比例内-按期望保留落已裁切`() {
        // 红点：未超限也被收窄，本用例红。
        val state = cropped(crop(sourceWidth = 200, sourceHeight = 200, slotWidth = 100, slotHeight = 100, expectedRadius = 16))
        assertEquals(16, state.result.effectiveRadius)
    }

    @Test
    fun `原始宽为零-拒绝`() {
        val state = rejected(crop(sourceWidth = 0, sourceHeight = 200, slotWidth = 100, slotHeight = 160, expectedRadius = 12))
        assertEquals(ShelfCoverRejectReason.SOURCE_WIDTH_NOT_POSITIVE, state.reason)
    }

    @Test
    fun `原始高为零-拒绝`() {
        val state = rejected(crop(sourceWidth = 200, sourceHeight = 0, slotWidth = 100, slotHeight = 160, expectedRadius = 12))
        assertEquals(ShelfCoverRejectReason.SOURCE_HEIGHT_NOT_POSITIVE, state.reason)
    }

    @Test
    fun `槽宽为零-拒绝`() {
        val state = rejected(crop(sourceWidth = 200, sourceHeight = 200, slotWidth = 0, slotHeight = 160, expectedRadius = 12))
        assertEquals(ShelfCoverRejectReason.SLOT_WIDTH_NOT_POSITIVE, state.reason)
    }

    @Test
    fun `槽高为零-拒绝`() {
        val state = rejected(crop(sourceWidth = 200, sourceHeight = 200, slotWidth = 100, slotHeight = 0, expectedRadius = 12))
        assertEquals(ShelfCoverRejectReason.SLOT_HEIGHT_NOT_POSITIVE, state.reason)
    }

    @Test
    fun `圆角为负-拒绝不兜底成零`() {
        // 红点：负圆角被静默按 0 处理，本用例红。
        val state = rejected(crop(sourceWidth = 200, sourceHeight = 200, slotWidth = 100, slotHeight = 100, expectedRadius = -3))
        assertEquals(ShelfCoverRejectReason.RADIUS_NEGATIVE, state.reason)
    }

    @Test
    fun `极小槽短边不足-自动收窄圆角`() {
        // 红点：极小卡沿用常规比例 / 不收窄，本用例红。
        val state = narrowed(crop(sourceWidth = 200, sourceHeight = 200, slotWidth = 20, slotHeight = 28, expectedRadius = 6))
        assertEquals(6, state.originalRadius)
        assertEquals(4, state.result.effectiveRadius)
    }

    @Test
    fun `同输入两次裁决-逐字段幂等`() {
        // 红点：计算器保留跨调用可变状态 / 结果随调用序抖动，本用例红。
        val first = crop(300, 200, 120, 160, 16)
        val second = crop(300, 200, 120, 160, 16)
        assertEquals(first, second)
    }

    @Test
    fun `相同比例不同像素-源矩形比例与圆角口径一致`() {
        // 红点：等比不同尺寸的夹具被算出不同裁切方向 / 圆角档，本用例红。
        val small = cropped(crop(200, 200, 100, 100, 16))
        val large = cropped(crop(300, 300, 150, 150, 24))
        assertEquals(1.0, small.result.sourceRect.width.toDouble() / small.result.sourceRect.height, 1e-9)
        assertEquals(1.0, large.result.sourceRect.width.toDouble() / large.result.sourceRect.height, 1e-9)
        assertEquals(16, small.result.effectiveRadius)
        assertEquals(24, large.result.effectiveRadius)
    }

    @Test
    fun `奇偶像素-奇数余量居中多余像素落右下`() {
        // 红点：奇数余量被向上 / 向左多裁一个像素，本用例红。
        val oddWide = cropped(crop(301, 200, 120, 160, 12)).result.sourceRect
        assertEquals(75, oddWide.left)
        assertEquals(225, oddWide.right)
        assertEquals(75, oddWide.left)
        assertEquals(301 - oddWide.right, 76)

        val oddTall = cropped(crop(200, 301, 120, 160, 12)).result.sourceRect
        assertEquals(17, oddTall.top)
        assertEquals(284, oddTall.bottom)
        assertEquals(301 - oddTall.bottom, 17)
    }

    @Test
    fun `绘制矩形-恒等于槽尺寸且原点`() {
        // 红点：绘制矩形随源尺寸缩放 / 带偏移，本用例红。
        val state = cropped(crop(300, 200, 120, 160, 16))
        val draw = state.result.drawRect
        assertEquals(0, draw.left)
        assertEquals(0, draw.top)
        assertEquals(120, draw.right)
        assertEquals(160, draw.bottom)
    }

    @Test
    fun `大样本抽样-源矩形不越界且圆角不超半值`() {
        // 红点：批量夹具出现越界源矩形 / 圆角超短边半值，本用例红。
        val sourceSizes = listOf(60, 120, 300)
        val slotSizes = listOf(80, 120, 160)
        val radii = listOf(0, 8, 16)
        var decidedCount = 0
        for (sw in sourceSizes) {
            for (sh in sourceSizes) {
                for (slw in slotSizes) {
                    for (slh in slotSizes) {
                        for (radius in radii) {
                            val state = crop(sw, sh, slw, slh, radius)
                            val shortEdge = minOf(slw, slh)
                            when (state) {
                                is ShelfCoverState.Cropped -> {
                                    decidedCount++
                                    assertRectWithin(state.result.sourceRect, sw, sh)
                                    assertTrue(state.result.effectiveRadius <= shortEdge / 2)
                                }
                                is ShelfCoverState.NarrowedRadius -> {
                                    decidedCount++
                                    assertRectWithin(state.result.sourceRect, sw, sh)
                                    assertTrue(state.result.effectiveRadius <= shortEdge / 2)
                                    assertTrue(state.originalRadius >= state.result.effectiveRadius)
                                }
                                is ShelfCoverState.Rejected -> assertTrue(false)
                            }
                        }
                    }
                }
            }
        }
        assertTrue(decidedCount > 0)
    }

    @Test
    fun `事件入口-提交请求事件同直调结论一致`() {
        // 红点：reduce 与 crop 两条入口结论分叉，本用例红。
        val input = ShelfCoverInput(300, 200, 120, 160, 16)
        val byReduce = ShelfCoverCropper.reduce(ShelfCoverEvent.CoverRequested(input))
        val byDirect = ShelfCoverCropper.crop(input)
        assertEquals(byDirect, byReduce)
    }

    /** 断言源矩形落在原图范围内（含左 / 上、不含右 / 下）。 */
    private fun assertRectWithin(rect: ShelfCoverRect, sourceWidth: Int, sourceHeight: Int) {
        assertTrue(rect.left >= 0)
        assertTrue(rect.top >= 0)
        assertTrue(rect.right <= sourceWidth)
        assertTrue(rect.bottom <= sourceHeight)
        assertTrue(rect.width > 0)
        assertTrue(rect.height > 0)
    }
}
