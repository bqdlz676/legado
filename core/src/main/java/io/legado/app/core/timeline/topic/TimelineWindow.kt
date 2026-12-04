package io.legado.app.core.timeline.topic

/**
 * 时间轴年份窗口：在归一后的条目表上做按年检索 / 区间检索 / 就近检索。
 *
 * 职责边界：本件只回答「某一年 / 某段年 / 最近一年有哪些条目」；条目归一出装载器，
 * 行迹折线出 [RouteLine]，人物出场出 [PersonPresence]。本件纯函数：同输入两次调用
 * 结果逐字一致，不持有视图状态、不读时钟 / 随机 / 文件 / 网络。
 *
 * 〔索引口径〕条目按年建 [byYear] 分桶，年键有序升序；区间查询走二分定位上下界，
 * 禁全表线性扫。缺考年份（year 为 null）的条目不进按年索引，仍保留在全量快照内。
 *
 * 〔排序口径〕所有出参按 year 升序、同年按 id 升序；确定性兜底，避免资产排列顺序
 * 影响展示稳定性。
 */
class TimelineWindow(private val entries: List<TimelineEntry>) {

    /** 年键 → 该年条目列表（已按 id 升序）；null 年份不入桶。 */
    private val byYear: Map<Int, List<TimelineEntry>> = entries
        .filter { it.year != null }
        .groupBy { it.year!! }
        .mapValues { (_, list) -> list.sortedBy { it.id } }

    /** 有序年键列表：区间检索二分定位用，不逐年扫全表。 */
    private val years: List<Int> = byYear.keys.sorted()

    /** 全量条目快照（含 null 年份条目）；顺序按年、再按 id。 */
    fun all(): List<TimelineEntry> = entries.sortedWith(compareBy({ it.year }, { it.id }))

    /** 命中条目数；供接线层 / 测试对账。 */
    fun entryCount(): Int = entries.size

    /**
     * 闭区间 [fromYear, toYear] 内全部条目；区间倒置（from > to）返空表，不抛异常。
     * 区间端点含两端；跨世纪区间同样走年键二分，不随跨度增大退化为全表扫。
     */
    fun between(fromYear: Int, toYear: Int): List<TimelineEntry> {
        if (fromYear > toYear) return emptyList()
        val lo = lowerBound(fromYear)
        val hi = upperBound(toYear)
        if (lo >= hi) return emptyList()
        return years.subList(lo, hi)
            .flatMap { byYear.getValue(it) }
            .sortedWith(compareBy({ it.year }, { it.id }))
    }

    /** 取指定年份条目；无命中返空表。 */
    fun at(year: Int): List<TimelineEntry> = byYear[year].orEmpty()

    /**
     * 距 [year] 最近一年、且类别命中的条目；[kind] 为 null 时不限类别。
     *
     * 就近口径：按年份差值绝对值最小者命中；差值并列时取较早年份（确定性兜底，避免
     * 两侧同距时结果随数据顺序漂移）。无任何条目返空表。
     */
    fun nearest(year: Int, kind: TimelineKind? = null): List<TimelineEntry> {
        // 先滤 null 年份条目（不进按年索引），再按类别筛；分组键 year 已非空。
        val candidates = all().filter { it.year != null && (kind == null || it.kind == kind) }
        if (candidates.isEmpty()) return emptyList()
        val byCandidateYear = candidates.groupBy { it.year!! }
        val nearestYear = byCandidateYear.keys
            .sortedWith(compareBy({ abs(it - year) }, { it }))
            .first()
        return byCandidateYear.getValue(nearestYear)
            .sortedWith(compareBy({ it.year }, { it.id }))
    }

    /** 年键下界：首个 ≥ value 的下标；越界返 years.size。 */
    private fun lowerBound(value: Int): Int {
        var lo = 0
        var hi = years.size
        while (lo < hi) {
            val mid = (lo + hi) / 2
            if (years[mid] < value) lo = mid + 1 else hi = mid
        }
        return lo
    }

    /** 年键上界：首个 > value 的下标；越界返 years.size。 */
    private fun upperBound(value: Int): Int {
        var lo = 0
        var hi = years.size
        while (lo < hi) {
            val mid = (lo + hi) / 2
            if (years[mid] <= value) lo = mid + 1 else hi = mid
        }
        return lo
    }

    /** 整数绝对值：就近年份差值比较用。 */
    private fun abs(v: Int): Int = if (v < 0) -v else v
}
