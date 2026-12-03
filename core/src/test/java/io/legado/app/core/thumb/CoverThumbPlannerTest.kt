package io.legado.app.core.thumb

import io.legado.app.core.thumb.CoverThumbPlanner.CropRect
import io.legado.app.core.thumb.CoverThumbPlanner.ThumbPlan.Decided
import io.legado.app.core.thumb.CoverThumbPlanner.DisplaySlot
import io.legado.app.core.thumb.CoverThumbPlanner.ImageFormat
import io.legado.app.core.thumb.CoverThumbPlanner.ThumbPlan.PoorAspect
import io.legado.app.core.thumb.CoverThumbPlanner.QualityTier
import io.legado.app.core.thumb.CoverThumbPlanner.ThumbPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [CoverThumbPlanner] 封面裁剪与压缩决策单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：三处槽位居中裁剪 / 关键区偏置 / 密度封顶 / 质量档字节递减 /
 * 复用与重压 / 五类边界态。每条用例标注「改坏哪条生产规则会让它红」；边界态除状态外
 * 同时断言带出去的字段或原因，不只断状态。
 */
class CoverThumbPlannerTest {

    /** 夹具：600×800 竖图，恰为书架格 3:4，便于核对不裁时整图保留。 */
    private val portraitW = 600
    private val portraitH = 800

    /** 从决策态取 [Decided]；PoorAspect 解出内嵌决策，其余边界态直接抛错使用例可失败。 */
    private fun decided(plan: ThumbPlan): Decided = when (plan) {
        is Decided -> plan
        is PoorAspect -> plan.decision
        else -> error("应为决策态或比例过差态，实得 $plan")
    }

    /** 夹具快捷构造一路决策；常用值可覆写，其余走书架格 / 中档 / JPEG / 均衡。 */
    private fun plan(
        sourceWidth: Int = portraitW,
        sourceHeight: Int = portraitH,
        sourceBytes: Long = 500_000L,
        slot: DisplaySlot = DisplaySlot.SHELF_GRID,
        densityLabel: String = "medium",
        formatLabel: String = "jpeg",
        quality: QualityTier = QualityTier.BALANCED,
        biasY: Double = 0.0,
        displayShortEdge: Int = 0,
    ): ThumbPlan = CoverThumbPlanner.plan(
        sourceWidth = sourceWidth,
        sourceHeight = sourceHeight,
        sourceBytes = sourceBytes,
        slot = slot,
        densityLabel = densityLabel,
        formatLabel = formatLabel,
        quality = quality,
        biasY = biasY,
        displayShortEdge = displayShortEdge,
    )

    /** 书架格：源比与目标比相等时整图保留，不裁边；目标像素 180×240（120×1.5）。 */
    @Test
    fun shelfGridCenteredCropKeepsFullImage() {
        val result = decided(plan())
        assertEquals(CropRect(left = 0, top = 0, right = 600, bottom = 800, biasApplied = 0.0), result.crop)
        assertEquals(180, result.targetWidth)
        assertEquals(240, result.targetHeight)
        assertEquals(6912L, result.estimatedBytes)
    }

    /** 详情页大图：方图塞进 4:5 竖版，左右居中各裁 80px，纵向保留全高。 */
    @Test
    fun detailHeroCropsSidesCentered() {
        val result = decided(plan(
            sourceWidth = 800,
            sourceHeight = 800,
            slot = DisplaySlot.DETAIL_HERO,
        ))
        assertEquals(80, result.crop.left)
        assertEquals(720, result.crop.right)
        assertEquals(0, result.crop.top)
        assertEquals(800, result.crop.bottom)
        assertEquals(480, result.targetWidth)
        assertEquals(600, result.targetHeight)
    }

    /** 分享卡方形：横图 900×600 裁成 1:1，左右各裁 150px，目标 360×360。 */
    @Test
    fun shareCardCropsToSquare() {
        val result = decided(plan(
            sourceWidth = 900,
            sourceHeight = 600,
            slot = DisplaySlot.SHARE_CARD,
        ))
        assertEquals(150, result.crop.left)
        assertEquals(750, result.crop.right)
        assertEquals(360, result.targetWidth)
        assertEquals(360, result.targetHeight)
    }

    /** 偏置生效：纵向裁高时 +1 偏上（裁窗上移、top 变小），-1 偏下（top 变大）。 */
    @Test
    fun verticalBiasShiftsCropWindow() {
        val up = decided(plan(sourceWidth = 600, sourceHeight = 1200, biasY = 1.0))
        val down = decided(plan(sourceWidth = 600, sourceHeight = 1200, biasY = -1.0))
        assertEquals(140, up.crop.top)
        assertEquals(940, up.crop.bottom)
        assertEquals(260, down.crop.top)
        assertEquals(1060, down.crop.bottom)
        assertEquals(1.0, up.crop.biasApplied, 0.0)
        assertEquals(-1.0, down.crop.biasApplied, 0.0)
        assertTrue(up.crop.top < down.crop.top)
    }

    /** 密度 2x 不超原图：100×100 小图即便高档，短边也封顶在 100，不放大气。 */
    @Test
    fun densityHighIsCappedBySourceShortEdge() {
        val result = decided(plan(
            sourceWidth = 100,
            sourceHeight = 100,
            densityLabel = "high",
        ))
        assertEquals(100, result.targetWidth)
        assertEquals(100, result.targetHeight)
    }

    /** 质量档字节递减：同图同格式，体积优先 < 均衡 < 清晰优先。 */
    @Test
    fun qualityTierEstimatedBytesMonotonic() {
        val smaller = decided(plan(quality = QualityTier.SMALLER)).estimatedBytes
        val balanced = decided(plan(quality = QualityTier.BALANCED)).estimatedBytes
        val clear = decided(plan(quality = QualityTier.CLEAR)).estimatedBytes
        assertEquals(5184L, smaller)
        assertEquals(6912L, balanced)
        assertEquals(8208L, clear)
        assertTrue(smaller < balanced && balanced < clear)
    }

    /** 复用原图：预估字节远小于原字节 ×1.1 且尺寸达标 → reuseOriginal=true，原因带回复用。 */
    @Test
    fun reusesOriginalWhenEstimateWithinThreshold() {
        val result = decided(plan(sourceBytes = 500_000L))
        assertTrue(result.reuseOriginal)
        assertTrue(result.reason.contains("复用原图"))
    }

    /** 重压判定：原字节极小，预估超阈值 → reuseOriginal=false，原因带回重压。 */
    @Test
    fun recompressesWhenEstimateExceedsThreshold() {
        val result = decided(plan(sourceBytes = 100L))
        assertTrue(!result.reuseOriginal)
        assertTrue(result.reason.contains("需重压"))
    }

    /** 原图非法：宽 ≤0 走 InvalidSource，非法宽高原样回传，不静默按零尺寸裁剪。 */
    @Test
    fun invalidSourceReportedWithRawDimensions() {
        val result = plan(sourceWidth = 0, sourceHeight = 800)
        assertTrue(result is ThumbPlan.InvalidSource)
        val bad = result as ThumbPlan.InvalidSource
        assertEquals(0, bad.sourceWidth)
        assertEquals(800, bad.sourceHeight)
        assertTrue(bad.reason.contains("≤ 0"))
    }

    /** 目标非法：传入展示短边 -5 走 InvalidTarget，负值原样回传，不取基准短边兜底。 */
    @Test
    fun invalidTargetReportedWithRawShortEdge() {
        val result = plan(displayShortEdge = -5)
        assertTrue(result is ThumbPlan.InvalidTarget)
        val bad = result as ThumbPlan.InvalidTarget
        assertEquals(-5, bad.displayShortEdge)
        assertTrue(bad.reason.contains("≤ 0"))
    }

    /** 密度档非法：标签 ultra 不在三档表内 → InvalidDensity，不兜底成中档。 */
    @Test
    fun invalidDensityReportedWithRawLabel() {
        val result = plan(densityLabel = "ultra")
        assertTrue(result is ThumbPlan.InvalidDensity)
        val bad = result as ThumbPlan.InvalidDensity
        assertEquals("ultra", bad.rawLabel)
        assertTrue(bad.reason.contains("low / medium / high"))
    }

    /** 格式非法：标签 gif 不在格式表内 → InvalidFormat，不兜底成 JPEG。 */
    @Test
    fun invalidFormatReportedWithRawLabel() {
        val result = plan(formatLabel = "gif")
        assertTrue(result is ThumbPlan.InvalidFormat)
        val bad = result as ThumbPlan.InvalidFormat
        assertEquals("gif", bad.rawLabel)
        assertTrue(bad.reason.contains("jpeg / png / webp"))
    }

    /** 比例过差：1200×100 超宽条 vs 3:4 竖版，仍出裁剪矩形与决策，并打 PoorAspect 标。 */
    @Test
    fun poorAspectStillProvidesCropAndDecision() {
        val result = plan(sourceWidth = 1200, sourceHeight = 100)
        assertTrue(result is PoorAspect)
        val poor = result as PoorAspect
        assertEquals(12.0, poor.sourceRatio.toDouble(), 1e-9)
        assertEquals(0.75, poor.targetRatio.toDouble(), 1e-9)
        assertTrue(poor.decision.crop.right > poor.decision.crop.left)
        assertTrue(poor.decision.crop.bottom > poor.decision.crop.top)
        assertTrue(poor.reason.contains("相差 >"))
    }

    /** 确定性：同输入连算两次，决策逐字段相等，纯函数不读时钟 / 随机源。 */
    @Test
    fun repeatedCallsAreDeterministic() {
        val first = plan(sourceBytes = 300_000L)
        val second = plan(sourceBytes = 300_000L)
        assertEquals(first, second)
    }

    /** 格式系数：同图同质量，PNG 无损预估字节高于 WEBP。 */
    @Test
    fun pngEstimateAboveWebp() {
        val png = decided(plan(formatLabel = ImageFormat.PNG.label)).estimatedBytes
        val webp = decided(plan(formatLabel = ImageFormat.WEBP.label)).estimatedBytes
        assertEquals(51840L, png)
        assertEquals(4147L, webp)
        assertTrue(png > webp)
    }

    /** 低密度不放大：200×200 图在 1x 档、基准短边 240 时，短边封顶 200。 */
    @Test
    fun lowDensityDoesNotUpscaleSmallSource() {
        val result = decided(plan(
            sourceWidth = 200,
            sourceHeight = 200,
            slot = DisplaySlot.SHARE_CARD,
            densityLabel = "low",
        ))
        assertEquals(200, result.targetWidth)
        assertEquals(200, result.targetHeight)
    }
}
