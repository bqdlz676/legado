package io.legado.app.core.text.layout.marginnote

import kotlin.math.ceil
import kotlin.math.floor

/**
 * 缩字裁决状态。
 */
enum class ShrinkStatus {

    /** 缩后字号在可读阈之上，列宽也容得下字。 */
    OK,

    /** 要按所需行数排下就得缩到可读阈之下：不许再缩，交上层转降级（脚注/截断）。 */
    TOO_SMALL,

    /** 列宽连一字都容不下：本边放不了，不返回半行字。 */
    INVALID,
}

/**
 * 缩字结果：缩后字号、每行字数、缩放比与钳制标记。
 *
 * @property shrunkSizePx 钳制后的实际字号（px）。
 * @property charsPerLine 缩后字号下页边一行可容纳的字数；<1 即 [ShrinkStatus.INVALID]。
 * @property ratio 实际缩放比（相对 [MarginBox.charSizePx]），钳在 [下限, 1] 内。
 * @property clamped 所需缩放比越过 [下限, 1] 边界被钳制。
 * @property status 缩字裁决状态，见 [ShrinkStatus]。
 */
data class ShrinkResult(
    val shrunkSizePx: Float,
    val charsPerLine: Int,
    val ratio: Float,
    val clamped: Boolean,
    val status: ShrinkStatus,
)

/**
 * 页边缩字器：在页边里算缩放后字号与每行可容纳字数；只算几何，不真正改字形。
 *
 * 〔可读下限口径〕缩字号是为了挤进窄边，不是为了压字：一旦排下所需行数的字号跌破
 * [MarginBox.minReadablePx]，标 [ShrinkStatus.TOO_SMALL] 停止再缩，由溢出裁决降级，
 * 不许出现看不清还硬排上去的小字。
 */
object Shrink {

    /**
     * 计算批注在给定页边里的缩字方案。
     *
     * @param note 批注；按注文长度与侧边可容行数反推每行所需字数，不改写文本。
     * @param box 页边几何。
     */
    fun shrink(note: MarginNote, box: MarginBox): ShrinkResult {
        if (!box.isValid || box.charSizePx <= 0f) {
            return ShrinkResult(0f, 0, 0f, clamped = false, status = ShrinkStatus.INVALID)
        }

        val lines = note.availableLines.coerceAtLeast(1)
        // 排下整条注文，每行至少要容下的字数。
        val requiredCpl = ceil(note.text.length / lines.toFloat()).toInt().coerceAtLeast(1)
        // 每行 requiredCpl 字时，单字可用宽度（px）。
        val desiredSize = box.marginPx / requiredCpl

        // 下限缩放比：缩到可读字号为止；原始字号已低于可读阈时，下限取 1（不再往下缩）。
        val lowerRatio = (box.minReadablePx / box.charSizePx).coerceAtMost(1f)
        val rawRatio = desiredSize / box.charSizePx
        val outOfBound = rawRatio < lowerRatio || rawRatio > 1f
        val ratio = rawRatio.coerceIn(lowerRatio, 1f)
        val shrunkSize = box.charSizePx * ratio
        val charsPerLine = floor(box.marginPx / shrunkSize).toInt().coerceAtLeast(0)

        // 列宽容不下一字：先判 invalid，不拿半行字充数。
        if (charsPerLine < 1) {
            return ShrinkResult(shrunkSize, 0, ratio, outOfBound, ShrinkStatus.INVALID)
        }
        // 所需字号跌破可读阈：停止再缩，转降级。
        if (desiredSize < box.minReadablePx) {
            return ShrinkResult(shrunkSize, charsPerLine, ratio, outOfBound, ShrinkStatus.TOO_SMALL)
        }
        return ShrinkResult(shrunkSize, charsPerLine, ratio, outOfBound, ShrinkStatus.OK)
    }
}
