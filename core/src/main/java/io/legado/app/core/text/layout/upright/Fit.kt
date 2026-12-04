package io.legado.app.core.text.layout.upright

import kotlin.math.ceil
import kotlin.math.floor

/**
 * 占列与越界结果。
 *
 * @param cols 估算占列数。
 * @param oneColumn 旋转片段占列不超过一列的标准情形。
 * @param overColumn 占列超出可用版心列数。
 * @param cutAt 建议切点（码点数）；null 表示不需切。切点必落在码点边界，不劈代理对。
 * @param invalid 输入不可用（可用列数 ≤0）：返原片段不切。
 */
data class FitResult(
    val cols: Int,
    val oneColumn: Boolean,
    val overColumn: Boolean,
    val cutAt: Int?,
    val invalid: Boolean,
)

/**
 * 占格核算：只算占几列、超不超版心、切在哪，不执行排版。
 */
object Fit {

    /**
     * 核算一个已裁决片段的占列。
     *
     * @param rotated 旋转裁决结果。
     * @param availColsPx 可用版心列数；≤0 判无效，原片段不切。
     * @param colPitchPx 列距（旋转片段长度折列用）。
     */
    fun fit(
        rotated: RotatedRun,
        availColsPx: Int,
        colPitchPx: Float,
    ): FitResult {
        val run = rotated.run
        if (availColsPx <= 0) {
            // 版心列数不可用：不臆造切点，原片段整段上交上层处置。
            return FitResult(
                cols = run.codePointCount,
                oneColumn = false,
                overColumn = false,
                cutAt = null,
                invalid = true,
            )
        }

        val pitch = colPitchPx.coerceAtLeast(1f)
        val cols = if (rotated.rotated) {
            ceil(run.lengthPx / pitch).toInt().coerceAtLeast(1)
        } else {
            run.codePointCount
        }
        val oneColumn = rotated.rotated && cols <= 1

        if (cols <= availColsPx) {
            return FitResult(cols, oneColumn, overColumn = false, cutAt = null, invalid = false)
        }

        val fitPoints = when {
            rotated.rotated -> {
                // 按长度比例折算可用列距内容得下多少码点；逐字宽缺测时用片段均宽兜底。
                val perPoint = run.lengthPx / run.codePointCount.coerceAtLeast(1)
                if (perPoint > 0f) {
                    floor(availColsPx * pitch / perPoint).toInt()
                } else {
                    availColsPx
                }
            }
            else -> availColsPx
        }
        // 切点钳在码点边界内：至少留一字给余段，至多不超片段码点数。
        val cutAt = fitPoints.coerceIn(1, run.codePointCount - 1)
        return FitResult(cols, oneColumn, overColumn = true, cutAt = cutAt, invalid = false)
    }

    /** 码点数 → UTF-16 偏移：上层按此偏移切串，保证切点不进代理对内部。 */
    fun offsetAt(text: String, codePoints: Int): Int {
        val clamped = codePoints.coerceIn(0, text.codePointCount(0, text.length))
        var count = 0
        var i = 0
        while (i < text.length && count < clamped) {
            i += if (text.codePointAt(i) >= 0x10000) 2 else 1
            count += 1
        }
        return i
    }
}
