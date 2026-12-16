package io.legado.app.core.text.layout.glyphrun

/**
 * 预留区分类：上方标记（专名线 / 着重点一线）、下方标记（注线 / 波浪线）、
 * 注音（挂正文上方）、图片占位（行内插图槽）。
 */
enum class ReserveKind {
    TOP_MARK, BOTTOM_MARK, RUBY, IMAGE_PLACEHOLDER
}

/**
 * 一块行内预留区（不可变）。
 *
 * @property kind 预留分类，决定挂行上还是行下。
 * @property start 覆盖的起始序号（含）。
 * @property endExclusive 覆盖的结束序号（不含）。
 * @property thickness 预留厚度（px）；标记为线宽，注音 / 占位为自身高度。
 * @property merged 是否由多块重叠预留合并而成；合并块保留优先级最高的 kind。
 */
data class ReserveBox(
    val kind: ReserveKind,
    val start: Int,
    val endExclusive: Int,
    val thickness: Float,
    val merged: Boolean = false,
) {

    /** 是否挂行上：上方标记与注音都占上槽；下方标记与图片占位占下槽。 */
    val onTop: Boolean
        get() = kind == ReserveKind.TOP_MARK || kind == ReserveKind.RUBY

    /** 区间是否重叠；端点相接（endExclusive == other.start）不算重叠。 */
    fun overlaps(other: ReserveBox): Boolean =
        this.start < other.endExclusive && other.start < this.endExclusive

    companion object {

        /** 上槽优先级：注音压过普通上方标记；同槽重叠时注音代表本槽。 */
        private val TOP_PRIORITY = mapOf(
            ReserveKind.RUBY to 2,
            ReserveKind.TOP_MARK to 1,
        )

        /** 下槽优先级：图片占位压过普通下方标记。 */
        private val BOTTOM_PRIORITY = mapOf(
            ReserveKind.IMAGE_PLACEHOLDER to 2,
            ReserveKind.BOTTOM_MARK to 1,
        )

        /**
         * 合并一行预留区：上槽 / 下槽各自成组，组内重叠区间并块。
         *
         * 合并口径：区间取并集 [min start, max endExclusive)；厚度取成员最大值；
         * kind 取槽内优先级高者；两块及以上并块标 merged=true，不重叠块原样保留。
         * 上下两槽互不干涉，不跨槽合并。
         */
        fun merge(boxes: List<ReserveBox>): List<ReserveBox> {
            val top = mergeGroup(boxes.filter { it.onTop }, TOP_PRIORITY)
            val bottom = mergeGroup(boxes.filter { !it.onTop }, BOTTOM_PRIORITY)
            return top + bottom
        }

        private fun mergeGroup(
            boxes: List<ReserveBox>,
            priority: Map<ReserveKind, Int>,
        ): List<ReserveBox> {
            if (boxes.isEmpty()) return emptyList()
            val sorted = boxes.sortedWith(compareBy({ it.start }, { it.endExclusive }))
            val out = ArrayList<ReserveBox>()
            var current = sorted.first()
            var members = 1
            for (next in sorted.drop(1)) {
                if (!current.overlaps(next)) {
                    out += current.copy(merged = members > 1)
                    current = next
                    members = 1
                } else {
                    val winner = if (priority.getValue(next.kind) > priority.getValue(current.kind)) {
                        next.kind
                    } else {
                        current.kind
                    }
                    current = current.copy(
                        start = minOf(current.start, next.start),
                        endExclusive = maxOf(current.endExclusive, next.endExclusive),
                        thickness = maxOf(current.thickness, next.thickness),
                        kind = winner,
                    )
                    members += 1
                }
            }
            out += current.copy(merged = members > 1)
            return out
        }

        /**
         * 行高算式：行高 = 字高 + 行距 + 上槽预留 + 下槽预留。
         *
         * 口径：上槽 = 上方标记 / 注音厚度的最大值；下槽 = 下方标记 / 图片占位厚度的最大值。
         * 预留应先过 [merge] 再进算式，否则同槽重叠厚度会被重复累加。
         */
        fun lineHeightOf(
            fontSize: Float,
            lineGap: Float,
            reserves: List<ReserveBox>,
        ): Float {
            val top = reserves.filter { it.onTop }.maxOfOrNull { it.thickness } ?: 0f
            val bottom = reserves.filter { !it.onTop }.maxOfOrNull { it.thickness } ?: 0f
            return fontSize + lineGap + top + bottom
        }
    }
}
