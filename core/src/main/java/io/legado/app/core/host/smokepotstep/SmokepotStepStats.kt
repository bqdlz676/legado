package io.legado.app.core.host.smokepotstep

/**
 * 烽号落阶批量统计。
 * 适用条件：输入为 bandOf 产出的确定结果；空批返回零值汇总，不抛异常。
 * 职责：分布计数、占比、主流阶识别，Host 只负责单点落阶。
 */
object SmokepotStepStats {

    /** 汇总整批：有效条目按阶号计数，占比以有效条数为分母；空批占比全零。 */
    fun summarize(results: List<StepResult>): StepSummary {
        val valid = results.filter { it.valid }
        val counts = countByOrder(valid)
        val percentages = percentByOrder(counts, valid.size)
        val dominant = dominantOrder(counts)
        return StepSummary(
            total = results.size,
            validCount = valid.size,
            invalidCount = results.size - valid.size,
            counts = counts,
            percentages = percentages,
            dominantOrder = dominant,
            bands = SmokepotStepHost.bands()
        )
    }

    /** 各阶出现次数：键为阶号 1..5，未出现的阶记 0。 */
    fun countByOrder(results: List<StepResult>): Map<Int, Int> {
        val bucket = LinkedHashMap<Int, Int>()
        for (level in StepLevel.values()) {
            bucket[level.order] = 0
        }
        for (r in results) {
            if (!r.valid) continue
            bucket[r.order] = (bucket[r.order] ?: 0) + 1
        }
        return bucket
    }

    /**
     * 各阶占比：以有效条数为分母，保留原值不四舍五入，避免展示层再换算。
     * 为什么分母用有效条数：越界信号不参与阶带分布，混入分母会拉低各阶占比。
     */
    fun percentByOrder(counts: Map<Int, Int>, validTotal: Int): Map<Int, Double> {
        if (validTotal == 0) return counts.mapValues { 0.0 }
        return counts.mapValues { (_, v) -> v.toDouble() / validTotal }
    }

    /** 出现最多的阶号；并列时取阶号较小者（确定性优先于猜测）；空批返回 0。 */
    fun dominantOrder(counts: Map<Int, Int>): Int {
        if (counts.isEmpty()) return 0
        var bestOrder = 0
        var bestCount = -1
        for ((order, count) in counts) {
            if (count > bestCount) {
                bestCount = count
                bestOrder = order
            }
        }
        return if (bestCount <= 0) 0 else bestOrder
    }

    /** 越界条目原因清单：按出现顺序保留 reason，供排查输入域。 */
    fun invalidReasons(results: List<StepResult>): List<String> {
        return results.filter { !it.valid }.map { it.reason }
    }

    /** 指定阶号出现条数；阶号未出现返回 0。 */
    fun countOrder(results: List<StepResult>, order: Int): Int {
        return results.count { it.valid && it.order == order }
    }

    /** 有效条目占比；空批返回 0.0。 */
    fun validRate(results: List<StepResult>): Double {
        if (results.isEmpty()) return 0.0
        return results.count { it.valid }.toDouble() / results.size
    }

    /** 有效条目的阶号序列：按原顺序保留，供跃迁分析回放。 */
    fun orderSequence(results: List<StepResult>): List<Int> {
        return results.filter { it.valid }.map { it.order }
    }

    /**
     * 相邻升阶次数：按原顺序比较相邻两条，后一条阶号更高记一次。
     * 为什么只数相邻：跨越多阶的趋势应由序列长度体现，单次跃迁只看邻接。
     */
    fun escalations(results: List<StepResult>): Int {
        val seq = orderSequence(results)
        var count = 0
        for (i in 1 until seq.size) {
            if (seq[i] > seq[i - 1]) count += 1
        }
        return count
    }

    /** 相邻降阶次数；与升阶对照可看烽号节奏是否反复。 */
    fun drops(results: List<StepResult>): Int {
        val seq = orderSequence(results)
        var count = 0
        for (i in 1 until seq.size) {
            if (seq[i] < seq[i - 1]) count += 1
        }
        return count
    }

    /** 有效阶号跨度：最低阶到最高阶；空批返回 0..0。 */
    fun spread(results: List<StepResult>): IntRange {
        val seq = orderSequence(results)
        if (seq.isEmpty()) return 0..0
        val lo = seq.minOrNull() ?: 0
        val hi = seq.maxOrNull() ?: 0
        return lo..hi
    }

    /** 各阶带宽度表：键为阶号，值为带宽，与 Host 边界口径一致。 */
    fun bandWidths(): Map<Int, Double> {
        val bucket = LinkedHashMap<Int, Double>()
        for (band in SmokepotStepHost.bands()) {
            bucket[band.level.order] = band.width()
        }
        return bucket
    }

    /** 主流阶标签；空批返回空串。 */
    fun dominantLabel(results: List<StepResult>): String {
        val order = summarize(results).dominantOrder
        return StepLevel.byOrder(order)?.label ?: ""
    }

    /** 无效条目占比；与有效率互为补数。 */
    fun invalidRate(results: List<StepResult>): Double = 1.0 - validRate(results)

    /** 频度表：逐阶含条数与占比，按阶号升序；分母为有效条数。 */
    fun frequencyTable(results: List<StepResult>): List<StepFreqEntry> {
        val summary = summarize(results)
        val total = summary.validCount
        return StepLevel.values().map { level ->
            val count = summary.counts[level.order] ?: 0
            val ratio = if (total == 0) 0.0 else count.toDouble() / total
            StepFreqEntry(level.order, level.label, count, ratio)
        }
    }

    /** 有效条目平均阶号；空批返回 0.0。 */
    fun averageOrder(results: List<StepResult>): Double {
        val seq = orderSequence(results)
        if (seq.isEmpty()) return 0.0
        return seq.average()
    }

    /** 跃迁序列：相邻两条的升降记录，按原顺序保留。 */
    fun transitions(results: List<StepResult>): List<StepTransition> {
        val seq = results.filter { it.valid }
        val list = ArrayList<StepTransition>()
        for (i in 1 until seq.size) {
            list.add(SmokepotStepHost.transition(seq[i - 1], seq[i]))
        }
        return list
    }

    /** 阶带标签清单，与 Host 边界口径同源。 */
    fun bandLabels(): List<String> = SmokepotStepHost.bands().map { it.level.label }

    /** 出现过的阶号标签去重清单，按阶号升序；空批返回空表。 */
    fun presentLabels(results: List<StepResult>): List<String> =
        orderSequence(results).distinct().sorted()
            .mapNotNull { StepLevel.byOrder(it)?.label }

    /** 阶带总数，固定五阶；供验收核对口径未被改增减阶。 */
    fun bandCount(): Int = SmokepotStepHost.bandCount()
}
