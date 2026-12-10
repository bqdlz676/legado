package io.legado.app.core.a2.thumb2

import kotlin.math.max
import kotlin.math.min

/**
 * 缩略图规划请求：原图与目标尺寸、内存预算、原图压缩字节数一次带入。
 *
 * 为什么尺寸与预算同一份入参：采样率、内存夹取、裁切框三条支路都要读同一份几何，
 * 拆成多次传参容易在支路间用错口径；冻结入参也保证规划是纯函数，同入参两次结论一致。
 *
 * @param sourceWidth 原图宽（像素）；≤0 判 Invalid
 * @param sourceHeight 原图高（像素）；≤0 判 Invalid
 * @param targetWidth 目标宽（像素）；≤0 判 Invalid
 * @param targetHeight 目标高（像素）；≤0 判 Invalid
 * @param memoryBudgetBytes 解码后位图内存上限（字节）；≤0 判 Invalid
 * @param sourceBytes 原图压缩字节数；仅留痕对账，不参与采样率计算
 */
data class RasterRequest(
    val sourceWidth: Int,
    val sourceHeight: Int,
    val targetWidth: Int,
    val targetHeight: Int,
    val memoryBudgetBytes: Long,
    val sourceBytes: Long,
)

/**
 * 居中比例裁切框：以原图坐标系给出左、上、右、下边界，标记是否按目标比例居中取框。
 *
 * 为什么裁切框保留在原图坐标：裁切先于采样在原图几何上算，采样率只作用于像素，
 * 两路互不放大；上层按框裁完再降采样，口径不会串。
 *
 * @param left 裁框左边界（原图像素，含）
 * @param top 裁框上边界（原图像素，含）
 * @param right 裁框右边界（原图像素，不含）
 * @param bottom 裁框下边界（原图像素，不含）
 * @param centered 是否按目标宽高比居中取内接矩形
 */
data class CropFrame(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val centered: Boolean,
)

/**
 * 规划封闭三态：assumed（原口径生效）/ clamped（内存或采样率被夹取）/ invalid（非法输入，带兜底档）。
 *
 * 为什么三态穷尽而不是返回可空：非法输入必须显式落 Invalid 并带兜底值，禁止 null 兜底、
 * 禁止把异常抛到接线层；上层按 when 穷尽分支，漏分支在编译期可见。
 */
sealed interface RasterOutcome {

    /** 输入合法且未触发任何夹取：采样率与裁切框按原始口径生效。 */
    data class Assumed(
        val rate: Int,
        val frame: CropFrame,
        val outWidth: Int,
        val outHeight: Int,
        val estBytes: Long,
    ) : RasterOutcome

    /** 内存或采样率撞上限被夹取：夹取事实与原因外露，不静默取默认档。 */
    data class Clamped(
        val rate: Int,
        val frame: CropFrame,
        val outWidth: Int,
        val outHeight: Int,
        val estBytes: Long,
        val memoryClamped: Boolean,
        val rateClamped: Boolean,
        val reason: String,
    ) : RasterOutcome

    /** 非法输入：原因加兜底降级档，调用方按兜底档走轻量路径，不抛异常。 */
    data class Invalid(
        val reason: String,
        val fallback: TierPlan,
    ) : RasterOutcome
}

/**
 * 缩略图规划核心件：算采样率、夹内存上限、出比例裁切框；纯函数，时钟与 IO 全部外置。
 *
 * 为什么把规划收口在一处：采样率取 2 的幂、内存按解码字节估、裁切按目标比例居中，
 * 三条规则各自独立但结论要同帧对账；散到外层会出现「采样降了但框没跟着收」的错位。
 */
object RasterPlanner {

    /** 采样率上限：再大的内存压力也不超过 1/32，保住轮廓可辨。 */
    const val MAX_RATE: Int = 32

    /** 每像素字节数（ARGB_8888 口径）；解码位图估算内存的固定系数。 */
    const val BYTES_PER_PIXEL: Long = 4L

    /**
     * 对一份请求出规划结论。
     *
     * 分支顺序：尺寸与预算非法 → Invalid 带兜底档；否则算幂二采样率 → 估解码内存 →
     * 超预算逐级提采样率直到入预算或撞 MAX_RATE → 出居中比例裁切框。
     */
    fun plan(request: RasterRequest): RasterOutcome {
        if (request.sourceWidth <= 0 || request.sourceHeight <= 0) {
            return RasterOutcome.Invalid(
                reason = "原图宽高必须为正：${request.sourceWidth}×${request.sourceHeight}。",
                fallback = FallbackChooser.empty(),
            )
        }
        if (request.targetWidth <= 0 || request.targetHeight <= 0) {
            return RasterOutcome.Invalid(
                reason = "目标宽高必须为正：${request.targetWidth}×${request.targetHeight}。",
                fallback = FallbackChooser.empty(),
            )
        }
        if (request.memoryBudgetBytes <= 0L) {
            return RasterOutcome.Invalid(
                reason = "内存预算必须为正：${request.memoryBudgetBytes} 字节。",
                fallback = FallbackChooser.empty(),
            )
        }

        var rate = powerTwoRate(
            srcW = request.sourceWidth,
            srcH = request.sourceHeight,
            tgtW = request.targetWidth,
            tgtH = request.targetHeight,
        )
        var memoryClamped = false
        var rateClamped = false
        var estBytes = estimateBytes(request.sourceWidth / rate, request.sourceHeight / rate)

        while (estBytes > request.memoryBudgetBytes && rate < MAX_RATE) {
            rate *= 2
            rateClamped = true
            memoryClamped = true
            estBytes = estimateBytes(request.sourceWidth / rate, request.sourceHeight / rate)
        }
        if (estBytes > request.memoryBudgetBytes) {
            memoryClamped = true
        }

        val frame = cropFrame(
            srcW = request.sourceWidth,
            srcH = request.sourceHeight,
            tgtW = request.targetWidth,
            tgtH = request.targetHeight,
        )
        val outWidth = request.sourceWidth / rate
        val outHeight = request.sourceHeight / rate
        val reason = when {
            memoryClamped && rateClamped -> "内存超预算：采样率提到 $rate 并夹到上限口径。"
            memoryClamped -> "解码估算 $estBytes 字节仍超预算，已取最大采样率。"
            else -> ""
        }
        return if (memoryClamped) {
            RasterOutcome.Clamped(
                rate = rate,
                frame = frame,
                outWidth = outWidth,
                outHeight = outHeight,
                estBytes = estBytes,
                memoryClamped = memoryClamped,
                rateClamped = rateClamped,
                reason = reason,
            )
        } else {
            RasterOutcome.Assumed(
                rate = rate,
                frame = frame,
                outWidth = outWidth,
                outHeight = outHeight,
                estBytes = estBytes,
            )
        }
    }

    /**
     * 幂二采样率：在原图能盖住目标的前提下取最大 2 的幂，最小 1。
     *
     * 为什么只降采样不放大：原图小于目标时保持 rate=1，交给外层按放大路径处理，
     * 规划层不凭空补像素。
     */
    private fun powerTwoRate(srcW: Int, srcH: Int, tgtW: Int, tgtH: Int): Int {
        var rate = 1
        while (rate * 2 <= MAX_RATE &&
            srcW / (rate * 2) >= tgtW &&
            srcH / (rate * 2) >= tgtH
        ) {
            rate *= 2
        }
        return rate
    }

    /** 解码字节估算：采样后宽高乘每像素字节；宽高至少 1，不出现零面积。 */
    private fun estimateBytes(decodedW: Int, decodedH: Int): Long {
        val w = max(1, decodedW)
        val h = max(1, decodedH)
        return w.toLong() * h.toLong() * BYTES_PER_PIXEL
    }

    /**
     * 居中比例裁切框：按目标比例在原图内取最大内接矩形，等比窄出的一侧居中。
     *
     * 宽出的图按高度对齐裁两侧；高出的图按宽度对齐裁上下；框边界保持整数像素。
     */
    private fun cropFrame(srcW: Int, srcH: Int, tgtW: Int, tgtH: Int): CropFrame {
        val targetRatio = tgtW.toDouble() / tgtH
        val sourceRatio = srcW.toDouble() / srcH
        return if (sourceRatio > targetRatio) {
            val keptW = min(srcW, (srcH * targetRatio).toInt())
            val left = (srcW - keptW) / 2
            CropFrame(left, 0, left + keptW, srcH, centered = true)
        } else {
            val keptH = min(srcH, (srcW / targetRatio).toInt())
            val top = (srcH - keptH) / 2
            CropFrame(0, top, srcW, top + keptH, centered = true)
        }
    }
}
