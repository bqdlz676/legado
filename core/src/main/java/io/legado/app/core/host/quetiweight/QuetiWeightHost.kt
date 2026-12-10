package io.legado.app.core.host.quetiweight

import io.legado.app.core.text.order.LabelOrder

/**
 * 雀替双权重排序宿主。
 *
 * 纯函数：不读配置、不抛异常。先校验入参，再归一化分量，按方案加权得分排序，
 * 最后截 TopK。分量为 0 的维度不硬除，占比落 0.0，避免除零出 NaN。
 */
class QuetiWeightHost {

    // 入参校验：空列表最先拦；其次逐条查非法字段；再查两个总量是否全零。
    // 返回错误码；合法回 ERR_OK。校验顺序固定，便于测试分别命中各分支。
    internal fun validate(components: List<QuetiComponent>): Int {
        if (components.isEmpty()) return QuetiWeightStats.ERR_EMPTY
        for (c in components) {
            if (!c.valid) return QuetiWeightStats.ERR_NAN
        }
        val totalCount = components.sumOf { it.count }
        if (totalCount <= 0) return QuetiWeightStats.ERR_COUNT
        val totalSpan = components.sumOf { it.span }
        if (totalSpan <= 0.0) return QuetiWeightStats.ERR_SPAN
        return QuetiWeightStats.ERR_OK
    }

    // 件数占比：总量为 0 时回 0.0，不在本层除零。
    internal fun countShare(count: Int, totalCount: Int): Double {
        if (totalCount <= 0) return 0.0
        return count.toDouble() / totalCount
    }

    // 跨度占比：口径同件数占比；NaN 总量不进本函数，校验层已拦。
    internal fun spanShare(span: Double, totalSpan: Double): Double {
        if (totalSpan <= 0.0) return 0.0
        return span / totalSpan
    }

    // 合成得分：两件分量按方案权重加权。权重和为 1，得分仍落 [0,1] 区间。
    internal fun scoreOf(
        countShare: Double,
        spanShare: Double,
        scheme: WeightScheme
    ): Double = scheme.countWeight * countShare + scheme.spanWeight * spanShare

    // 名次比较：先比得分，同分比件数，再同分比名分字典序。
    // 为什么补名分兜底：只比得分会让并列顺序随输入顺序漂移，排序不可复现。
    internal fun compareEntries(a: QuetiComponent, b: QuetiComponent, scheme: WeightScheme, tc: Int, ts: Double): Int {
        val sa = scoreOf(countShare(a.count, tc), spanShare(a.span, ts), scheme)
        val sb = scoreOf(countShare(b.count, tc), spanShare(b.span, ts), scheme)
        if (sa != sb) return if (sa > sb) -1 else 1
        if (a.count != b.count) return if (a.count > b.count) -1 else 1
        return LabelOrder.compare(a.name, b.name)
    }

    // K 值归一：小于 1 落 1，大于总量截到总量；非法 K 由外层判错，这里只夹取。
    internal fun clampK(k: Int, size: Int): Int {
        if (size <= 0) return 0
        if (k <= 0) return 0
        return k.coerceAtMost(size)
    }

    /** 主入口：按方案排序并取 TopK。 */
    fun rank(
        components: List<QuetiComponent>,
        k: Int,
        scheme: WeightScheme = WeightScheme.BALANCED
    ): QuetiWeightStats {
        val code = validate(components)
        if (code != QuetiWeightStats.ERR_OK) {
            val note = noteOf(code)
            return QuetiWeightStats.invalid(scheme.label, code, note)
        }
        if (k <= 0) {
            return QuetiWeightStats.invalid(scheme.label, QuetiWeightStats.ERR_K, "K 值非正")
        }
        val totalCount = components.sumOf { it.count }
        val totalSpan = components.sumOf { it.span }
        val sorted = components.sortedWith { a, b -> compareEntries(a, b, scheme, totalCount, totalSpan) }
        val entries = ArrayList<QuetiWeightEntry>(sorted.size)
        sorted.forEachIndexed { index, c ->
            val cs = countShare(c.count, totalCount)
            val ss = spanShare(c.span, totalSpan)
            entries.add(
                QuetiWeightEntry(
                    rank = index + 1,
                    name = c.name,
                    count = c.count,
                    span = c.span,
                    countShare = cs,
                    spanShare = ss,
                    score = scoreOf(cs, ss, scheme)
                )
            )
        }
        val topN = clampK(k, entries.size)
        val topK = if (topN <= 0) emptyList() else entries.subList(0, topN)
        val topName = if (entries.isEmpty()) "" else entries.first().name
        val average = averageScore(entries)
        val closed = shareClosed(entries.map { it.countShare })
        return QuetiWeightStats.ok(
            scheme = scheme.label,
            entries = entries,
            topK = topK,
            totalCount = totalCount,
            totalSpan = totalSpan,
            topName = topName,
            averageScore = average,
            countShareClosed = closed,
            note = "排序完成"
        )
    }

    // 错误码说明文本：固定文案，便于提示层与测试比对。
    internal fun noteOf(code: Int): String = when (code) {
        QuetiWeightStats.ERR_EMPTY -> "无构件可排"
        QuetiWeightStats.ERR_COUNT -> "件数全为零"
        QuetiWeightStats.ERR_SPAN -> "跨度全为零"
        QuetiWeightStats.ERR_NAN -> "构件含非法数值"
        QuetiWeightStats.ERR_K -> "K 值非法"
        else -> "状态未知"
    }

    // 方案切换对照：同一组构件跑两套权重，返回两份结果，供前台对照偏向。
    fun compareSchemes(components: List<QuetiComponent>, k: Int): Map<String, QuetiWeightStats> {
        val out = LinkedHashMap<String, QuetiWeightStats>()
        for (scheme in WeightScheme.entries) {
            out[scheme.label] = rank(components, k, scheme)
        }
        return out
    }

    // 第一名直取：全量表空时回可选空入口，调用方先用 valid 判定。
    fun first(stats: QuetiWeightStats): QuetiWeightEntry? =
        if (stats.entries.isEmpty()) null else stats.entries.first()

    // 平均得分：条目为空落 0.0；求和后除条数，不在空表上除零。
    internal fun averageScore(entries: List<QuetiWeightEntry>): Double {
        if (entries.isEmpty()) return 0.0
        val sum = entries.sumOf { it.score }
        return sum / entries.size
    }

    // 分量闭合校验：占比合计应在容差内等于 1；全零维度合计为 0，回 false。
    internal fun shareClosed(shares: List<Double>, tolerance: Double = QuetiComponent.SHARE_TOLERANCE): Boolean {
        if (shares.isEmpty()) return false
        val sum = shares.sum()
        return kotlin.math.abs(sum - 1.0) <= tolerance
    }

    // 筛出合法构件：非法条目剔除而不是中断，批量录入时尽量保留可用部分。
    fun validComponents(components: List<QuetiComponent>): List<QuetiComponent> =
        components.filter { it.valid }

    // 方案名分序列导出：直取模型枚举，宿主不另造清单。
    fun schemeLabels(): List<String> = WeightScheme.labels()

    // 单条录入原因回显：直取模型判定，固定文案。
    fun reasonOf(component: QuetiComponent): String = QuetiComponent.reasonOf(component)

    // 按名分找条目：查无回 null，调用方先判空；名分唯一，不做重复匹配。
    fun entryByName(stats: QuetiWeightStats, name: String): QuetiWeightEntry? =
        stats.entries.firstOrNull { it.name == name }

    // TopK 名分列表：前台画名次条时只取名分，不必展开条目。
    fun topNames(stats: QuetiWeightStats): List<String> =
        stats.topK.map { it.name }

    // 零跨度条目数：贴梁短雀替单独计数，供体量提示。
    fun zeroSpanCount(components: List<QuetiComponent>): Int =
        components.count { it.span <= 0.0 }

    // 榜首条目直取：与 first 同口径，命名面向展示层，避免前台再摸名次字段。
    fun topEntry(stats: QuetiWeightStats): QuetiWeightEntry? = first(stats)

    // 全量名分列表导出：按名次排列，供下拉列举与对照。
    fun allNames(stats: QuetiWeightStats): List<String> =
        stats.entries.map { it.name }

    // 条目总数回读：空态为 0，合法时与 entries 尺寸一致。
    fun entryCount(stats: QuetiWeightStats): Int = stats.entries.size
}
