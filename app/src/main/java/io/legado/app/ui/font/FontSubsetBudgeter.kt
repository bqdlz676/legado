package io.legado.app.ui.font

import kotlin.math.floor
import kotlin.math.roundToLong

/**
 * 字体子集体积预算裁决器（WB13）：纯函数，不读文件系统、不碰 Android、不读全局状态。
 *
 * 裁定口径：A8 红线「字体子集 ≤200KB」（[FontSubsetBudget.BUDGET_BYTES]，
 * `docs/落文-规矩总纲.md:51`）。压缩率与字形复杂度均为显式入参，本件不内置
 * 「复杂度 → 字节」「轮廓 → 压缩倍率」一类经验系数；CFF / TrueType 只作类别留痕。
 *
 * 三档出口：
 *  - [FontSubsetVerdict.Accepts]：压缩后体积在红线内，回传估算余量；
 *  - [FontSubsetVerdict.NeedsSubset]：超限但仍有裁字空间，回传建议字符集上限；
 *  - [FontSubsetVerdict.Rejected]：入参非法或裁字无空间，带回结构化原因码。
 */
object FontSubsetBudgeter {

    /**
     * 裁定一个待打包子集候选。
     *
     * @param candidate 候选快照，见 [FontSubsetCandidate]。
     * @param compressionRatio 压缩率 = 压缩后字节 / 原始字节，须在 (0, 1]；越界落
     *   [BudgetReason.INVALID_COMPRESSION_RATIO]。该值由调用方按实际打包器给出，本件不反推。
     * @return 显式分型裁决；非法输入不抛异常、不返回 null，原因随分支带回。
     */
    fun adjudicate(
        candidate: FontSubsetCandidate,
        compressionRatio: Double,
    ): FontSubsetVerdict {
        val budget = FontSubsetBudget.BUDGET_BYTES

        when {
            candidate.charsetSize <= 0 -> return reject(
                BudgetReason.ZERO_CHARSET,
                "字符集规模 ${candidate.charsetSize}：无可裁决字符，不产出空集假装成功。",
                candidate,
            )
            candidate.glyphCount < 0 -> return reject(
                BudgetReason.NEGATIVE_GLYPH_COUNT,
                "字形数 ${candidate.glyphCount} 为负：入参非法，交调用方修正数据源。",
                candidate,
            )
            candidate.compressedBytes < 0 -> return reject(
                BudgetReason.NEGATIVE_COMPRESSED_BYTES,
                "压缩后字节 ${candidate.compressedBytes} 为负：字节计数不可为负。",
                candidate,
            )
            !compressionRatio.isFinite() ||
                compressionRatio <= FontSubsetBudget.COMPRESSION_RATIO_LOWER ||
                compressionRatio > FontSubsetBudget.COMPRESSION_RATIO_UPPER -> return reject(
                BudgetReason.INVALID_COMPRESSION_RATIO,
                "压缩率 $compressionRatio 不在 (0, 1]：折算口径非法，拒绝估算。",
                candidate,
            )
        }

        val estimatedUncompressed = estimateUncompressed(candidate.compressedBytes, compressionRatio)

        if (candidate.compressedBytes <= budget) {
            val margin = budget - candidate.compressedBytes
            return FontSubsetVerdict.Accepts(
                compressedBytes = candidate.compressedBytes,
                budgetBytes = budget,
                marginBytes = margin,
                isTight = margin < FontSubsetBudget.SAFETY_MARGIN_BYTES,
                estimatedUncompressedBytes = estimatedUncompressed,
                complexity = candidate.complexity,
                hasCff = candidate.hasCff,
            )
        }

        val bytesPerChar = candidate.compressedBytes.toDouble() / candidate.charsetSize
        val rawLimit = floor(budget.toDouble() / bytesPerChar).toInt()
        val excessBytes = candidate.compressedBytes - budget

        val minimalGlyphs = candidate.glyphCount <= FontSubsetBudget.MINIMAL_GLYPH_FLOOR
        val singleCharOverflows = rawLimit < 1
        if (minimalGlyphs || singleCharOverflows) {
            val why = when {
                minimalGlyphs -> "字形数 ${candidate.glyphCount} 已到强制骨架下限 " +
                    "${FontSubsetBudget.MINIMAL_GLYPH_FLOOR}，裁字无法再让出体积。"
                else -> "单字均摊 $bytesPerChar 字节已超预算，裁到一字仍超限。"
            }
            return FontSubsetVerdict.Rejected(
                reason = BudgetReason.NO_TRIM_HEADROOM,
                detail = why,
                charsetSize = candidate.charsetSize,
                glyphCount = candidate.glyphCount,
                compressedBytes = candidate.compressedBytes,
            )
        }

        val suggestedCharLimit = rawLimit.coerceIn(1, candidate.charsetSize - 1)
        return FontSubsetVerdict.NeedsSubset(
            currentBytes = candidate.compressedBytes,
            budgetBytes = budget,
            suggestedCharLimit = suggestedCharLimit,
            bytesPerChar = bytesPerChar,
            excessBytes = excessBytes,
            estimatedUncompressedBytes = estimatedUncompressed,
            charsetSize = candidate.charsetSize,
            hasCff = candidate.hasCff,
        )
    }

    /** 估算原始字节 = 压缩后字节 ÷ 压缩率；四舍五入到整字节，不内置折算系数。 */
    private fun estimateUncompressed(compressedBytes: Long, compressionRatio: Double): Long =
        (compressedBytes / compressionRatio).roundToLong()

    /** 统一构造拒绝分支：原值原样带回，便于上层定位数据源问题。 */
    private fun reject(
        reason: BudgetReason,
        detail: String,
        candidate: FontSubsetCandidate,
    ): FontSubsetVerdict.Rejected = FontSubsetVerdict.Rejected(
        reason = reason,
        detail = detail,
        charsetSize = candidate.charsetSize,
        glyphCount = candidate.glyphCount,
        compressedBytes = candidate.compressedBytes,
    )
}
