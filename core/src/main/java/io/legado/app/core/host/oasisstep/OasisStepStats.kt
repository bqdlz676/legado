package io.legado.app.core.host.oasisstep

// 分级批次统计：统计各阶落位数量、找出主导阶、归集失败样本。
// 空批次返回确定分布对象，majority 为 null 表示“无主导阶”，调用方需判空。
class OasisStepStatsHost {

    // 汇总入口：只统计成功落阶的样本，失败样本计入失败数但不进阶分布。
    fun summarize(results: List<OasisStepResult>): OasisStepDistribution {
        val counts = HashMap<OasisStepLevel, Int>()
        for (level in OasisStepLevel.ordered()) {
            counts[level] = 0
        }
        var success = 0

        for (result in results) {
            if (result is OasisStepResult.Success) {
                success += 1
                val level = result.value.level
                counts[level] = (counts[level] ?: 0) + 1
            }
        }

        val majority = pickMajority(counts)
        return OasisStepDistribution(
            total = results.size,
            counts = counts.toMap(),
            majority = majority
        )
    }

    // 主导阶：取计数最高者；并列时按阶表先后取靠前的一阶，结果确定不随遍历顺序漂移。
    private fun pickMajority(counts: Map<OasisStepLevel, Int>): OasisStepLevel? {
        var best: OasisStepLevel? = null
        var bestCount = 0
        for (level in OasisStepLevel.ordered()) {
            val c = counts[level] ?: 0
            if (c > bestCount) {
                bestCount = c
                best = level
            }
        }
        return best
    }

    // 失败按错误码分组：区分是脏值多还是量纲错多，指导上游归一化。
    fun groupErrors(results: List<OasisStepResult>): Map<OasisStepError, Int> {
        val groups = HashMap<OasisStepError, Int>()
        for (result in results) {
            if (result is OasisStepResult.Failure) {
                groups[result.code] = (groups[result.code] ?: 0) + 1
            }
        }
        return groups.toMap()
    }

    // 某阶占比：用于图例宽度；无样本时返回 0，不抛除零。
    fun ratioOf(distribution: OasisStepDistribution, level: OasisStepLevel): Double {
        if (distribution.total == 0) return 0.0
        val c = distribution.counts[level] ?: 0
        return c.toDouble() / distribution.total
    }

    // 阶表文案：把写死的边界导出成一行说明，供注记层与测试对照口径。
    fun boundaryTable(): List<Pair<OasisStepLevel, String>> {
        return OasisStepLevel.ordered().map { level ->
            val openClose = if (level.upperInclusive) "闭区间" else "左闭右开"
            level to "${level.label}: ${level.lower} ~ ${level.upper}（$openClose）"
        }
    }

    // 是否存在未落阶的脏样本；地图层据此决定要不要弹数据质量提示。
    fun hasFailure(results: List<OasisStepResult>): Boolean {
        return results.any { it is OasisStepResult.Failure }
    }

    // 成功样本条数；与失败条数互补。
    fun validCount(results: List<OasisStepResult>): Int {
        return results.count { it is OasisStepResult.Success }
    }

    // 失败样本条数；供质量面板单列脏样本占比。
    fun invalidCount(results: List<OasisStepResult>): Int {
        return results.size - validCount(results)
    }

    // 按阶表顺序导出计数对，图例按此顺序绘制，不随哈希序漂移。
    fun orderedCounts(distribution: OasisStepDistribution): List<Pair<OasisStepLevel, Int>> {
        return OasisStepLevel.ordered().map { level ->
            level to (distribution.counts[level] ?: 0)
        }
    }

    // 图例文案：阶名加区间，直接喂给注记层，避免阈值在 UI 层二次抄写。
    fun legendLabels(): List<String> {
        return OasisStepLevel.ordered().map { level ->
            "${level.label} ${level.lower}~${level.upper}"
        }
    }

    // 是否五阶都有样本；用于判断当前覆盖度分布是否足够支撑全阶图例。
    fun isBalanced(distribution: OasisStepDistribution): Boolean {
        return OasisStepLevel.ordered().all { (distribution.counts[it] ?: 0) > 0 }
    }

    // 主导阶中文名；无样本时返回空串，由调用方决定占位文案。
    fun majorityLabel(distribution: OasisStepDistribution): String {
        return distribution.majority?.label ?: ""
    }

    // 失败原因去重清单：把出现过的错误码列出，便于上游对照清洗规则。
    fun failureReasons(results: List<OasisStepResult>): List<OasisStepError> {
        val seen = LinkedHashSet<OasisStepError>()
        for (result in results) {
            if (result is OasisStepResult.Failure) {
                seen.add(result.code)
            }
        }
        return seen.toList()
    }

    // 计数行列表：按阶表顺序成对导出，供表格视图直接绑定。
    fun countRows(distribution: OasisStepDistribution): List<OasisStepCountRow> {
        return orderedCounts(distribution).map { (level, count) ->
            OasisStepCountRow(level, count)
        }
    }

    // 边界行列表：阶表阈值打包成行，导出配置或对照测试时不拆枚举字段。
    fun boundaryRows(): List<OasisStepBoundaryRow> {
        return OasisStepLevel.ordered().map { level ->
            OasisStepBoundaryRow(
                code = level.code,
                label = level.label,
                lower = level.lower,
                upper = level.upper,
                upperInclusive = level.upperInclusive
            )
        }
    }

    // 取某成功结果的阶别；失败样本返回 null，调用方判空后再标注。
    fun levelOf(result: OasisStepResult): OasisStepLevel? {
        return if (result is OasisStepResult.Success) result.value.level else null
    }
}
