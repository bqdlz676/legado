package io.legado.app.core.host.xiaoblank

/**
 * 箫声空态汇总统计：把一组兜底结果归并成情景计数与成败条数。
 * 适用条件：结果对象已由 Host 产出；这里只做归并，不重新判缺陷。
 */
class XiaoBlankStats {

    /**
     * 汇总整组结果。
     * recovered 取 ok=true 的退化态（如单弦），failed 取 ok=false 的非法态；
     * 两条口径分开计数，上层可以分别展示“可降级使用”与“需要介入”。
     */
    fun summarize(results: List<BlankOutcome>, totalSamples: Int): BlankStats {
        val scenarioCount = results.groupingBy { it.scenario }.eachCount()
        val recovered = results.count { it.ok }
        val failed = results.size - recovered
        return BlankStats(
            scenarioCount = scenarioCount,
            recoveredCount = recovered,
            failedCount = failed,
            totalSamples = totalSamples
        )
    }

    /**
     * 便捷重载：直接从采样列表出发，先逐条兜底再汇总。
     * 保留入口是为了调用方不必先构造 outcome 列表，减少一次中转。
     */
    fun summarizeSamples(host: XiaoBlankHost, samples: List<BlankSample>): BlankStats {
        val outcome = host.analyze(samples)
        return summarize(listOf(outcome), samples.size)
    }

    /** 兜底成功率：recovered 占总结果的比例；空结果返回 0.0，不给假高成功率。 */
    fun recoveredRatio(stats: BlankStats): Double {
        if (stats.scenarioCount.isEmpty()) return 0.0
        return stats.recoveredCount.toDouble() / (stats.recoveredCount + stats.failedCount).coerceAtLeast(1)
    }

    /** 只取失败情景的计数：供上层优先排查需要介入的退化态。 */
    fun failedScenarios(results: List<BlankOutcome>): Map<String, Int> {
        return results.filter { !it.ok }.groupingBy { it.scenario }.eachCount()
    }

    /** 单弦（可降级）条数：与失败条数互补，供空态界面分两档展示。 */
    fun singleCount(results: List<BlankOutcome>): Int {
        return results.count { it.scenario == XiaoBlankHost.SCENARIO_SINGLE }
    }

    /** 极紧与极松条数配对返回：供调弦提示分别统计需要松弦与紧弦的弦数。 */
    fun tightLooseCount(results: List<BlankOutcome>): Pair<Int, Int> {
        val tight = results.count { it.scenario == XiaoBlankHost.SCENARIO_TOO_TIGHT }
        val loose = results.count { it.scenario == XiaoBlankHost.SCENARIO_TOO_LOOSE }
        return tight to loose
    }

    /** 整组说明条数合计：messages 长度反映兜底信息的丰富度，空态展示可据此折叠。 */
    fun messageTotal(results: List<BlankOutcome>): Int {
        return results.sumOf { it.messages.size }
    }

    /**
     * 合并两份空态统计：情景计数归并、成败条数相加、样本数累加。
     * 适用条件：两份来自同一 Host 的情景码表；新增情景时同步补合并口径。
     */
    fun merge(first: BlankStats, second: BlankStats): BlankStats {
        val mergedScenarios = (first.scenarioCount.keys + second.scenarioCount.keys).associateWith { name ->
            first.scenarioCount.getOrDefault(name, 0) + second.scenarioCount.getOrDefault(name, 0)
        }
        return BlankStats(
            scenarioCount = mergedScenarios,
            recoveredCount = first.recoveredCount + second.recoveredCount,
            failedCount = first.failedCount + second.failedCount,
            totalSamples = first.totalSamples + second.totalSamples
        )
    }

    /**
     * 错误码转中文短名，供上报与空态展示使用。
     * 未知码返回“其他”，不抛异常；新增情景时先补这里的映射。
     */
    fun labelOf(code: Int): String = when (code) {
        XiaoBlankHost.ERROR_EMPTY -> "空采样"
        XiaoBlankHost.ERROR_SINGLE -> "单弦"
        XiaoBlankHost.ERROR_ZERO_TENSION -> "零张力"
        XiaoBlankHost.ERROR_ALL_NAN -> "全NaN"
        XiaoBlankHost.ERROR_TOO_TIGHT -> "极紧"
        XiaoBlankHost.ERROR_TOO_LOOSE -> "极松"
        else -> "其他"
    }
}
