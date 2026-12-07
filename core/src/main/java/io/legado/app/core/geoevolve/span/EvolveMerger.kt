package io.legado.app.core.geoevolve.span

/**
 * 沿革区间合并器：相邻 / 重叠段并集归并，开口区间按规则闭合；纯函数不读系统钟。
 *
 * 为什么合并口径收口在合并器：重叠判定、开口承接、标签保序去重只此一处给出，
 * 避免门面与调用点各自归并造成段界漂移。
 */
object EvolveMerger {

    /** 开口区间的有效末端哨兵：参与重叠判定时视为延伸至最远可考年。 */
    private const val OPEN_END: Int = Int.MAX_VALUE

    /**
     * 合并主入口：空表 → [EvolveOutcome.Empty]；倒置段 → [EvolveOutcome.Invalid]；
     * 其余按起始年升序扫描，相交或相接的段并入同一并集段。
     */
    fun merge(spans: List<EvolveSpan>): EvolveOutcome {
        if (spans.isEmpty()) {
            return EvolveOutcome.Empty(reason = "沿革区间表为空，无可合并段。")
        }
        // 先拦自身倒置：起始年晚于非空结束年属坏数据，不进入并集扫描。
        spans.firstOrNull { it.endYear != null && it.startYear > it.endYear }?.let { bad ->
            return EvolveOutcome.Invalid(
                reason = "区间「${bad.placeName}」边界倒置：起始年 ${bad.startYear} 晚于结束年 ${bad.endYear}",
            )
        }

        // 排序只服务扫描，不改写入参；同起点按地名兜底，保证归并路径可复现。
        val ordered = spans.sortedWith(
            compareBy<EvolveSpan> { it.startYear }.thenBy { it.placeName },
        )

        val merged = mutableListOf<MergedSpan>()
        var cursor: MergedSpan? = null
        for (span in ordered) {
            val current = cursor
            if (current == null) {
                cursor = MergedSpan(
                    startYear = span.startYear,
                    endYear = span.endYear,
                    labels = listOf(span.placeName),
                    sourceCount = 1,
                )
                continue
            }
            val currentEnd = current.endYear ?: OPEN_END
            if (span.startYear <= currentEnd) {
                // 相交或相接即并入：末端取较大值；任一段开口则合并段仍记开口。
                val mergedEnd = when {
                    current.endYear == null || span.endYear == null -> null
                    else -> maxOf(current.endYear, span.endYear)
                }
                val labels = buildList {
                    addAll(current.labels)
                    if (!contains(span.placeName)) add(span.placeName)
                }
                cursor = MergedSpan(
                    startYear = current.startYear,
                    endYear = mergedEnd,
                    labels = labels,
                    sourceCount = current.sourceCount + 1,
                )
            } else {
                merged.add(current)
                cursor = MergedSpan(
                    startYear = span.startYear,
                    endYear = span.endYear,
                    labels = listOf(span.placeName),
                    sourceCount = 1,
                )
            }
        }
        cursor?.let { merged.add(it) }
        return EvolveOutcome.Merged(spans = merged)
    }

    /**
     * 开口区间闭合：末年缺失的段，按给定可考边界年 [closureYear] 闭合；
     * 已闭合段原样保留。返回新列表，不入参改写。
     *
     * 适用条件：接线层已知后继政权 / 建制起始年时，用「后继元年 - 1」作闭合点；
     * 边界年非法（小于起始年）时不强行闭合，保留开口并由调用方复核。
     */
    fun closeOpenEnds(spans: List<EvolveSpan>, closureYear: Int): List<EvolveSpan> =
        spans.map { span ->
            if (span.endYear != null) return@map span
            if (closureYear < span.startYear) return@map span
            span.copy(endYear = closureYear)
        }
}
