package io.legado.app.core.a2.palette2

import kotlin.math.roundToInt

/**
 * 一次主色量化结果。
 *
 * @param colors 量化出的主色 ARGB 列表
 * @param requestedCount 调用方请求的颜色数；≤0 时已回落 [FALLBACK_COLOR_COUNT]
 * @param actualCount 实际产出颜色数；clamped 时等于去重前的像素数
 * @param invalid true＝请求颜色数 ≤0，配置非法，不构成合法量化目标
 * @param clamped true＝像素数少于请求颜色数，按像素数截断，不硬凑空色箱
 * @param pixelCount 参与量化的像素总数
 */
data class QuantizeResult(
    val colors: List<Int>,
    val requestedCount: Int,
    val actualCount: Int,
    val invalid: Boolean,
    val clamped: Boolean,
    val pixelCount: Int,
)

/**
 * 图片主色量化：中位切分（median cut）简化版。
 *
 * 为什么用中位切分而不是固定色相桶：固定桶把跨桶的邻近色硬切开，主色被稀释；
 * 中位切分沿色彩分布最宽的轴在中位数处切箱，颜色集中的区域保留更多箱位。
 * 简化处：只切 RGB 三轴、不做加权空间聚类，足够为主色挑选提供分组。
 */
object Quantize {

    /** 颜色数非法时的回落目标，避免上游拿到 0 色板。 */
    const val FALLBACK_COLOR_COUNT = 8

    private const val AXIS_R = 0
    private const val AXIS_G = 1
    private const val AXIS_B = 2

    /** 对像素序列做中位切分量化，产出每箱质心主色。 */
    fun quantize(pixels: List<Int>, requestedCount: Int): QuantizeResult {
        val invalid = requestedCount <= 0
        val target = if (invalid) FALLBACK_COLOR_COUNT else requestedCount

        if (pixels.isEmpty()) {
            return QuantizeResult(emptyList(), requestedCount, 0, invalid, clamped = true, pixelCount = 0)
        }

        // 像素比目标颜色还少：没法切出更多箱，按像素数截断并标 clamped，不补空色。
        val clamped = pixels.size < target
        val effectiveTarget = if (clamped) pixels.size else target

        var boxes: List<List<Int>> = listOf(pixels)
        while (boxes.size < effectiveTarget) {
            // 按索引选最宽箱：按列表相等移除会把同内容的另一箱一并删掉，故只认下标。
            var bestIdx = -1
            var bestAxis = AXIS_R
            var bestRange = -1
            boxes.forEachIndexed { i, box ->
                val (axis, range) = widestAxis(box)
                if (range > bestRange) {
                    bestRange = range
                    bestAxis = axis
                    bestIdx = i
                }
            }
            if (bestIdx < 0) break
            val box = boxes[bestIdx]
            if (box.size < 2) break
            val medianValue = box.map { channel(it, bestAxis) }.sorted()[box.size / 2]
            val lower = box.filter { channel(it, bestAxis) < medianValue }
            val upper = box.filter { channel(it, bestAxis) >= medianValue }
            // 整箱同色时切不出两半，继续切只会空转；在此收手，保留当前箱。
            if (lower.isEmpty() || upper.isEmpty()) break
            boxes = boxes.subList(0, bestIdx) + boxes.subList(bestIdx + 1, boxes.size) + listOf(lower, upper)
        }

        val colors = boxes.map { centroid(it) }
        return QuantizeResult(
            colors = colors,
            requestedCount = requestedCount,
            actualCount = colors.size,
            invalid = invalid,
            clamped = clamped,
            pixelCount = pixels.size,
        )
    }

    /** 找当前箱跨度最宽的轴；返回轴编号与跨度值。 */
    private fun widestAxis(box: List<Int>): Pair<Int, Int> {
        val ranges = intArrayOf(
            channelRange(box, AXIS_R),
            channelRange(box, AXIS_G),
            channelRange(box, AXIS_B),
        )
        var bestAxis = AXIS_R
        var bestRange = ranges[AXIS_R]
        if (ranges[AXIS_G] > bestRange) { bestAxis = AXIS_G; bestRange = ranges[AXIS_G] }
        if (ranges[AXIS_B] > bestRange) { bestAxis = AXIS_B; bestRange = ranges[AXIS_B] }
        return bestAxis to bestRange
    }

    private fun channelRange(box: List<Int>, axis: Int): Int {
        var min = 255
        var max = 0
        for (p in box) {
            val c = channel(p, axis)
            if (c < min) min = c
            if (c > max) max = c
        }
        return max - min
    }

    private fun channel(pixel: Int, axis: Int): Int = when (axis) {
        AXIS_R -> (pixel ushr 16) and 0xFF
        AXIS_G -> (pixel ushr 8) and 0xFF
        else -> pixel and 0xFF
    }

    /** 箱质心：各通道取平均后回 pack；alpha 一并平均，全透明时回落不透明。 */
    private fun centroid(box: List<Int>): Int {
        var a = 0L
        var r = 0L
        var g = 0L
        var b = 0L
        for (p in box) {
            a += (p ushr 24) and 0xFF
            r += (p ushr 16) and 0xFF
            g += (p ushr 8) and 0xFF
            b += p and 0xFF
        }
        val n = box.size
        val aa = (a / n).toInt().coerceIn(0, 255)
        val rr = (r / n.toDouble()).roundToInt().coerceIn(0, 255)
        val gg = (g / n.toDouble()).roundToInt().coerceIn(0, 255)
        val bb = (b / n.toDouble()).roundToInt().coerceIn(0, 255)
        val alpha = if (aa == 0) 0xFF else aa
        return (alpha shl 24) or (rr shl 16) or (gg shl 8) or bb
    }
}
