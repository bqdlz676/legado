package io.legado.app.core.text.layout.scroll

/**
 * 取景视口：纸带坐标上的半开区间 [offset, offset + height)。
 *
 * 〔钳制口径〕合法 offset 区间 [0, max(0, totalHeight - height)]；越界贴最近端点并标 [clamped]。
 * 视口高 > 纸带高时合法 offset 恒 0，底部留白由渲染层处理，本件不造虚行。
 *
 * @property offset 视口顶部 y（px，纸带坐标）。
 * @property height 视口高（px）。
 * @property clamped 构造时 offset 是否被钳制过；原位落点 false。
 */
data class Viewport(
    val offset: Int,
    val height: Int,
    val clamped: Boolean = false,
) {
    /** 视口底部 y（半开区间端点）。 */
    val bottom: Int get() = offset + height

    /**
     * 二分取出与本视口相交的行（相交：line.top < bottom && line.bottom > offset），保持纸带顺序。
     * 不线性扫：先二分首个 bottom > offset 的行，再二分末个 top < bottom 的行，区间切片。
     * 空纸带 / 非正视口高直出空表。
     */
    fun visibleLines(lines: List<ScrollLine>): List<ScrollLine> {
        if (lines.isEmpty() || height <= 0) return emptyList()
        val first = firstLineWithBottomAfter(lines, offset)
        val last = lastLineWithTopBefore(lines, bottom)
        if (first > last) return emptyList()
        return lines.slice(first..last)
    }

    /** 首个 bottom > threshold 的行序号；不存在返 lines.size。 */
    private fun firstLineWithBottomAfter(lines: List<ScrollLine>, threshold: Int): Int {
        var lo = 0
        var hi = lines.size - 1
        var ans = lines.size
        while (lo <= hi) {
            val mid = (lo + hi) / 2
            if (lines[mid].bottom > threshold) {
                ans = mid
                hi = mid - 1
            } else {
                lo = mid + 1
            }
        }
        return ans
    }

    /** 末个 top < threshold 的行序号；不存在返 -1。 */
    private fun lastLineWithTopBefore(lines: List<ScrollLine>, threshold: Int): Int {
        var lo = 0
        var hi = lines.size - 1
        var ans = -1
        while (lo <= hi) {
            val mid = (lo + hi) / 2
            if (lines[mid].top < threshold) {
                ans = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return ans
    }

    companion object {
        /**
         * 钳制构造：offset 为负贴 0，超纸带可滚动末端贴 maxOffset；任一贴过标 clamped。
         * totalHeight / height 为负按 0 收口，可滚动末端恒 0。
         */
        fun of(offset: Int, height: Int, totalHeight: Int): Viewport {
            val safeHeight = height.coerceAtLeast(0)
            val safeTotal = totalHeight.coerceAtLeast(0)
            val maxOffset = (safeTotal - safeHeight).coerceAtLeast(0)
            val clampedOffset: Int
            val clamped: Boolean
            when {
                offset < 0 -> {
                    clampedOffset = 0
                    clamped = true
                }
                offset > maxOffset -> {
                    clampedOffset = maxOffset
                    clamped = true
                }
                else -> {
                    clampedOffset = offset
                    clamped = false
                }
            }
            return Viewport(clampedOffset, safeHeight, clamped)
        }
    }
}
