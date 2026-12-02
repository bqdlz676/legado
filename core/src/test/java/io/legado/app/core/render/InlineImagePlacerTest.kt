package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [InlineImagePlacer] 行内图片占位与对齐单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖：目标宽等比换算、超行高倍率压缩、压缩后宽高比、压缩回报原 / 新尺寸、基线 / 居中 /
 * 顶三档偏移、行高正好等于图高不压缩、倍率边界（=上限不压、超上限压）、原宽 / 原高 /
 * 目标宽 / 行高非法拒绝、幂等、极小图、超大图、压缩后偏移与事件序列。单测只写不跑，留
 * B 段云端 CI 执行。
 */
class InlineImagePlacerTest {

    /** 构造图片输入；宽高与目标宽同单位，行高由各用例单独给定。 */
    private fun model(originalWidth: Float, originalHeight: Float, targetWidth: Float) =
        InlineImageModel(originalWidth, originalHeight, targetWidth)

    /** 取已定位分支；类型不符时强转即失败，等价类型断言。 */
    private fun located(state: InlineImageState): InlineImageState.Located =
        state as InlineImageState.Located

    /** 取已压缩分支；类型不符即失败。 */
    private fun scaled(state: InlineImageState): InlineImageState.ScaledDown =
        state as InlineImageState.ScaledDown

    /** 取拒绝分支；类型不符即失败。 */
    private fun rejected(state: InlineImageState): InlineImageState.Rejected =
        state as InlineImageState.Rejected

    @Test
    fun `目标宽等比换算高度宽度对齐目标宽`() {
        // 红点：高度不按宽高比折算、宽度未取目标宽，本断言红。换算高 30 在上限 40 内，落已定位。
        val state = InlineImagePlacer.place(model(100f, 150f, 20f), lineHeight = 20f, align = InlineAlign.TOP)
        val located = located(state)
        assertEquals(20f, located.imageWidth, 1e-6f)
        assertEquals(30f, located.imageHeight, 1e-6f)
    }

    @Test
    fun `超高图超出行高倍率进入压缩态`() {
        val state = InlineImagePlacer.place(model(100f, 200f, 50f), lineHeight = 20f, align = InlineAlign.TOP)
        val scaled = scaled(state)
        assertEquals(40f, scaled.compressedHeight, 1e-6f)
    }

    @Test
    fun `压缩后保持原始宽高比`() {
        val state = InlineImagePlacer.place(model(100f, 200f, 50f), lineHeight = 20f, align = InlineAlign.TOP)
        val scaled = scaled(state)
        val originalRatio = 100f / 200f
        val compressedRatio = scaled.compressedWidth / scaled.compressedHeight
        assertEquals(originalRatio, compressedRatio, 1e-6f)
    }

    @Test
    fun `压缩态回报原尺寸与被压后尺寸`() {
        val state = InlineImagePlacer.place(model(100f, 200f, 50f), lineHeight = 20f, align = InlineAlign.TOP)
        val scaled = scaled(state)
        assertEquals(100f, scaled.originalWidth, 1e-6f)
        assertEquals(200f, scaled.originalHeight, 1e-6f)
        assertEquals(20f, scaled.compressedWidth, 1e-6f)
        assertEquals(40f, scaled.compressedHeight, 1e-6f)
    }

    @Test
    fun `基线对齐图片底边贴基线落点`() {
        val state = InlineImagePlacer.place(model(100f, 100f, 10f), lineHeight = 20f, align = InlineAlign.BASELINE)
        val located = located(state)
        assertEquals(10f, located.imageHeight, 1e-6f)
        assertEquals(10f, located.topOffset, 1e-6f)
    }

    @Test
    fun `居中对齐偏移为行盒与图片高差一半`() {
        val state = InlineImagePlacer.place(model(100f, 100f, 10f), lineHeight = 20f, align = InlineAlign.CENTER)
        assertEquals(5f, located(state).topOffset, 1e-6f)
    }

    @Test
    fun `顶对齐偏移为零`() {
        val state = InlineImagePlacer.place(model(100f, 100f, 10f), lineHeight = 20f, align = InlineAlign.TOP)
        assertEquals(0f, located(state).topOffset, 1e-6f)
    }

    @Test
    fun `图片高正好等于行高不压缩`() {
        val state = InlineImagePlacer.place(model(100f, 100f, 20f), lineHeight = 20f, align = InlineAlign.TOP)
        val located = located(state)
        assertEquals(20f, located.imageHeight, 1e-6f)
    }

    @Test
    fun `高度恰好等于两倍行高上限不压缩`() {
        // 边界：= 上限落已定位；只有严格超出（容差外）才进压缩态。
        val state = InlineImagePlacer.place(model(100f, 200f, 20f), lineHeight = 20f, align = InlineAlign.TOP)
        val located = located(state)
        assertEquals(40f, located.imageHeight, 1e-6f)
    }

    @Test
    fun `高度超过上限倍率进入压缩`() {
        val state = InlineImagePlacer.place(model(100f, 410f, 10f), lineHeight = 20f, align = InlineAlign.TOP)
        val scaled = scaled(state)
        assertEquals(40f, scaled.compressedHeight, 1e-6f)
    }

    @Test
    fun `原始宽度为零拒绝`() {
        val state = InlineImagePlacer.place(model(0f, 200f, 50f), lineHeight = 20f, align = InlineAlign.TOP)
        assertEquals(RejectReason.ORIGIN_WIDTH_NON_POSITIVE, rejected(state).reasonCode)
    }

    @Test
    fun `原始宽度为负拒绝`() {
        val state = InlineImagePlacer.place(model(-1f, 200f, 50f), lineHeight = 20f, align = InlineAlign.TOP)
        assertEquals(RejectReason.ORIGIN_WIDTH_NON_POSITIVE, rejected(state).reasonCode)
    }

    @Test
    fun `原始高度为零拒绝`() {
        val state = InlineImagePlacer.place(model(100f, 0f, 50f), lineHeight = 20f, align = InlineAlign.TOP)
        assertEquals(RejectReason.ORIGIN_HEIGHT_NON_POSITIVE, rejected(state).reasonCode)
    }

    @Test
    fun `目标宽度为零拒绝`() {
        val state = InlineImagePlacer.place(model(100f, 200f, 0f), lineHeight = 20f, align = InlineAlign.TOP)
        assertEquals(RejectReason.TARGET_WIDTH_NON_POSITIVE, rejected(state).reasonCode)
    }

    @Test
    fun `行高为零拒绝`() {
        val state = InlineImagePlacer.place(model(100f, 200f, 50f), lineHeight = 0f, align = InlineAlign.TOP)
        assertEquals(RejectReason.LINE_HEIGHT_INVALID, rejected(state).reasonCode)
    }

    @Test
    fun `行高为负拒绝`() {
        val state = InlineImagePlacer.place(model(100f, 200f, 50f), lineHeight = -2f, align = InlineAlign.TOP)
        assertEquals(RejectReason.LINE_HEIGHT_INVALID, rejected(state).reasonCode)
    }

    @Test
    fun `拒绝分支携带非空原因`() {
        val state = InlineImagePlacer.place(model(100f, -5f, 50f), lineHeight = 20f, align = InlineAlign.TOP)
        val rejected = rejected(state)
        assertTrue(rejected.reason.isNotBlank())
        assertTrue(rejected.reason.contains("高度"))
    }

    @Test
    fun `同一输入两次落位逐项相等幂等`() {
        val input = model(100f, 150f, 30f)
        val first = InlineImagePlacer.place(input, lineHeight = 20f, align = InlineAlign.CENTER)
        val second = InlineImagePlacer.place(input, lineHeight = 20f, align = InlineAlign.CENTER)
        assertEquals(first, second)
    }

    @Test
    fun `极小图定位居中偏移非负`() {
        val state = InlineImagePlacer.place(model(1f, 1f, 1f), lineHeight = 20f, align = InlineAlign.CENTER)
        val located = located(state)
        assertEquals(1f, located.imageHeight, 1e-6f)
        assertEquals(9.5f, located.topOffset, 1e-6f)
    }

    @Test
    fun `超大图压缩后高度不超上限`() {
        val state = InlineImagePlacer.place(model(1000f, 10000f, 500f), lineHeight = 20f, align = InlineAlign.TOP)
        val scaled = scaled(state)
        assertTrue(scaled.compressedHeight <= 40f + InlineImageThresholds.SQUEEZE_EPSILON)
        assertTrue(scaled.compressedWidth > 0f)
    }

    @Test
    fun `压缩后基线档偏移按压缩高度计算`() {
        val state = InlineImagePlacer.place(model(100f, 200f, 50f), lineHeight = 20f, align = InlineAlign.BASELINE)
        val scaled = scaled(state)
        // 压缩高 40 > 行高 20，基线偏移向上溢出为负，不夹取。
        assertEquals(-20f, scaled.topOffset, 1e-6f)
    }

    @Test
    fun `压缩后居中与顶对齐偏移`() {
        val center = InlineImagePlacer.place(model(100f, 200f, 50f), lineHeight = 20f, align = InlineAlign.CENTER)
        assertEquals(-10f, scaled(center).topOffset, 1e-6f)
        val top = InlineImagePlacer.place(model(100f, 200f, 50f), lineHeight = 20f, align = InlineAlign.TOP)
        assertEquals(0f, scaled(top).topOffset, 1e-6f)
    }

    @Test
    fun `事件序列首条收到请求末条落定记录`() {
        val outcome = InlineImagePlacer.placeWithEvents(model(100f, 100f, 10f), 20f, InlineAlign.CENTER)
        assertTrue(outcome.events.first() is InlineImageEvent.ImageReceived)
        val last = outcome.events.last() as InlineImageEvent.PlacementRecorded
        assertEquals(outcome.state, last.state)
    }
}
