package io.legado.app.core.a2.palettex2

import kotlin.math.roundToInt

/**
 * 调色板生成纯计算内核：中位切分出板、频次裁剪、最近色查找、调色板合并。
 *
 * 纯计算：无 IO、无线程、无可变全局；入参只读，回执为不可变 data class。
 * 中位切分沿色彩分布最宽的轴把色箱按序对半切，颜色集中的区域保留更多箱位；
 * 质心取各通道平均，Alpha 全透明时回落不透明。最近色用 RGB 平方距离，平局取先出现标号。
 */
object Palettex2 {

    private const val AXIS_R = 0
    private const val AXIS_G = 1
    private const val AXIS_B = 2

    /**
     * 中位切分量化：把像素序列切成至多 requested 个色箱，每箱出一个质心主色。
     *
     * @param argbs 像素 ARGB 序列
     * @param requested 请求色数；≤0 判 INVALID
     */
    fun medianCut(argbs: List<Int>, requested: Int): Palettex2Out2 {
        if (requested <= 0) {
            return Palettex2Out2(emptyList(), requested, 0, 0, Palettex2Mark2.INVALID)
        }
        if (argbs.isEmpty()) {
            return Palettex2Out2(emptyList(), requested, 0, 0, Palettex2Mark2.INVALID)
        }
        // 像素比目标色还少：按实有像素截断，不补空色箱，标 CLAMPED。
        val clamped = argbs.size < requested
        val target = if (clamped) argbs.size else requested

        var boxes: List<List<Int>> = listOf(argbs)
        while (boxes.size < target) {
            var bestIdx = -1
            var bestAxis = AXIS_R
            var bestRange = -1
            boxes.forEachIndexed { i, box ->
                if (box.size < 2) return@forEachIndexed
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
            // 沿最宽轴排序后按序对半，保证两半非空；按值比较会在整箱同色时空转。
            val sorted = box.sortedBy { channel(it, bestAxis) }
            val mid = sorted.size / 2
            val lower = sorted.subList(0, mid)
            val upper = sorted.subList(mid, sorted.size)
            val head = boxes.subList(0, bestIdx)
            val tail = boxes.subList(bestIdx + 1, boxes.size)
            boxes = head + tail + listOf(lower, upper)
        }

        val colors = boxes.map { centroid(it) }
        return Palettex2Out2(
            colors = colors,
            requested = requested,
            actual = colors.size,
            trimmed = 0,
            mark = if (clamped) Palettex2Mark2.CLAMPED else Palettex2Mark2.PLAIN,
        )
    }

    /**
     * 频次裁剪：剔除计数低于 minCount 的候选，再按频次降序（平局按 ARGB 升序）取前 cap 个。
     *
     * @param entries 频次色序列
     * @param minCount 保留下限；<0 判 INVALID
     * @param cap 最多保留条数；≤0 判 INVALID
     */
    fun trim(entries: List<FreqColor2>, minCount: Long, cap: Int): TrimOut2 {
        if (minCount < 0 || cap <= 0) {
            return TrimOut2(emptyList(), entries.size, Palettex2Mark2.INVALID)
        }
        val kept = entries
            .filter { it.count >= minCount }
            .sortedWith(compareByDescending<FreqColor2> { it.count }.thenBy { it.argb })
            .take(cap)
        return TrimOut2(kept, entries.size - kept.size, Palettex2Mark2.PLAIN)
    }

    /**
     * 最近色查找：在调色板中找 RGB 平方距离最小的颜色；平局取先出现标号。
     *
     * @param argb 目标色
     * @param palette 候选色板；空板判 INVALID
     */
    fun nearest(argb: Int, palette: List<Int>): Nearest2 {
        if (palette.isEmpty()) {
            return Nearest2(argb, Int.MAX_VALUE, -1, Palettex2Mark2.INVALID)
        }
        var bestIdx = 0
        var best = distanceSquared(argb, palette[0])
        for (i in 1 until palette.size) {
            val d = distanceSquared(argb, palette[i])
            if (d < best) {
                best = d
                bestIdx = i
            }
        }
        return Nearest2(palette[bestIdx], best, bestIdx, Palettex2Mark2.PLAIN)
    }

    /**
     * 调色板合并：先左板后右板稳定去重，重复色只保留首次出现。
     *
     * @param a 左板
     * @param b 右板；两板皆空判 INVALID
     */
    fun merge(a: List<Int>, b: List<Int>): MergedPalette2 {
        if (a.isEmpty() && b.isEmpty()) {
            return MergedPalette2(emptyList(), 0, Palettex2Mark2.INVALID)
        }
        val seen = LinkedHashSet<Int>()
        a.forEach { seen.add(it) }
        b.forEach { seen.add(it) }
        val dropped = a.size + b.size - seen.size
        return MergedPalette2(seen.toList(), dropped, Palettex2Mark2.PLAIN)
    }

    /** RGB 平方距离：dr²+dg²+db²；Alpha 不参与配色距离。 */
    private fun distanceSquared(a: Int, b: Int): Int {
        val dr = ((a ushr 16) and 0xFF) - ((b ushr 16) and 0xFF)
        val dg = ((a ushr 8) and 0xFF) - ((b ushr 8) and 0xFF)
        val db = (a and 0xFF) - (b and 0xFF)
        return dr * dr + dg * dg + db * db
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

    /** 箱质心：各通道取平均后回 pack；Alpha 全透明时回落不透明。 */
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
