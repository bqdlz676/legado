package io.legado.app.core.host.ferryblank

// 退化批次统计：把一次扫描里的多条兜底报告汇总，供注记层评估数据完整度。
// 设计上只做只读聚合，不修改原始报告；空批次也返回确定对象，不抛空指针。
data class FerryBlankStats(
    val total: Int,
    val validCount: Int,
    val recoverableCount: Int,
    val byKind: Map<BlankKind, Int>
)

class FerryBlankStatsHost {

    private val host = FerryBlankHost()

    // 汇总入口：逐条归因计数，可用型线与可补采退化分别累计。
    fun summarize(reports: List<FerryBlankReport>): FerryBlankStats {
        if (reports.isEmpty()) return emptyStats()

        var valid = 0
        var recoverable = 0
        val kinds = HashMap<BlankKind, Int>()

        for (report in reports) {
            if (report.isValid) valid += 1
            if (host.isRecoverable(report.kind)) recoverable += 1
            kinds[report.kind] = (kinds[report.kind] ?: 0) + 1
        }

        return FerryBlankStats(
            total = reports.size,
            validCount = valid,
            recoverableCount = recoverable,
            byKind = kinds.toMap()
        )
    }

    // 按退化类型分组：区分是采样断点多还是脏值多，决定下一轮补采方向。
    fun groupKind(reports: List<FerryBlankReport>): Map<BlankKind, Int> {
        val groups = HashMap<BlankKind, Int>()
        for (report in reports) {
            groups[report.kind] = (groups[report.kind] ?: 0) + 1
        }
        return groups.toMap()
    }

    // 可用率：低于阈值时地图层应提示先补采型线，而不是照常渲染占位。
    fun validRatio(stats: FerryBlankStats): Double {
        if (stats.total == 0) return 0.0
        return stats.validCount.toDouble() / stats.total
    }

    // 可恢复占比：这部分退化补采即可复算，无需修数据源；其余需先修上游。
    fun recoverableRatio(stats: FerryBlankStats): Double {
        if (stats.total == 0) return 0.0
        return stats.recoverableCount.toDouble() / stats.total
    }

    // 出现过的退化类型文案列表；正常档不计入退化图例。
    fun presentDegradedLabels(stats: FerryBlankStats): List<String> {
        val out = ArrayList<String>()
        for (kind in BlankKind.values()) {
            if (kind != BlankKind.NORMAL && (stats.byKind[kind] ?: 0) > 0) {
                out.add(kind.label)
            }
        }
        return out
    }

    // 最常见退化类型：样本数最多的一档；并列按枚举顺序取靠前档，结果确定可复现。
    fun mostCommonKind(stats: FerryBlankStats): BlankKind? {
        var best: BlankKind? = null
        var bestCount = 0
        for (kind in BlankKind.values()) {
            val count = stats.byKind[kind] ?: 0
            if (count > bestCount) {
                best = kind
                bestCount = count
            }
        }
        return best
    }

    // 退化占比：不可用型线占全批次比例，过高说明采集链路整体不可靠。
    fun degradedRatio(stats: FerryBlankStats): Double {
        if (stats.total == 0) return 0.0
        return (stats.total - stats.validCount).toDouble() / stats.total
    }

    // 可补采退化按类型分组：区分单点、零吃水、极微各需补哪一项测量。
    fun recoverableByKind(reports: List<FerryBlankReport>): Map<BlankKind, Int> {
        val groups = HashMap<BlankKind, Int>()
        for (report in reports) {
            if (host.isRecoverable(report.kind)) {
                groups[report.kind] = (groups[report.kind] ?: 0) + 1
            }
        }
        return groups.toMap()
    }

    // 数据质量评级：可用率九成以上为优、六成以上为中，其余为差，供注记层选提示强度。
    fun qualityGrade(stats: FerryBlankStats): String {
        val ratio = validRatio(stats)
        return when {
            ratio >= GRADE_EXCELLENT -> "优"
            ratio >= GRADE_GOOD -> "中"
            else -> "差"
        }
    }

    // 待修类型按严重度排序输出：P1 修上游的排在前，P2 补采排在后，正常档剔除。
    fun repairPriorityList(stats: FerryBlankStats): List<BlankKind> {
        val present = ArrayList<BlankKind>()
        for (kind in BlankKind.values()) {
            if (kind != BlankKind.NORMAL && (stats.byKind[kind] ?: 0) > 0) {
                present.add(kind)
            }
        }
        present.sortBy { host.severityRank(it) }
        return present
    }

    // 是否出现过某类退化；注记层据此决定是否显示对应修复图例。
    fun hasKind(stats: FerryBlankStats, kind: BlankKind): Boolean {
        return (stats.byKind[kind] ?: 0) > 0
    }

    private companion object {
        /** 可用率评级阈值：≥优限为优，≥中限为中，其余为差。 */
        const val GRADE_EXCELLENT = 0.9
        const val GRADE_GOOD = 0.6
    }

    // 空批次确定对象：计数全零、类型空表，下游遍历不会踩空。
    private fun emptyStats(): FerryBlankStats {
        return FerryBlankStats(
            total = 0,
            validCount = 0,
            recoverableCount = 0,
            byKind = emptyMap()
        )
    }
}
