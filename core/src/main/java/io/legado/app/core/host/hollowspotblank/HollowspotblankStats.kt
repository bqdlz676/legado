package io.legado.app.core.host.hollowspotblank

/**
 * 六种兜底汇总统计（hollowspotblank）。
 * 统计只数 Host 已兜底好的结果；所有比率在空集合下回安全值，
 * 不依赖外部状态，重复调用结果一致。
 */
object HollowspotblankStats {

    // 生成七档齐全的计数表；空输入各档为 0，上层遍历不缺档。
    fun tally(results: List<BlankSafeResult>): BlankTally {
        val base = BlankCase.entries.associateWith { 0 }.toMutableMap()
        results.forEach { r ->
            base[r.case] = (base[r.case] ?: 0) + 1
        }
        return BlankTally(counts = base, total = results.size)
    }

    // 某一档件数：档不存在回 0。
    fun countOf(results: List<BlankSafeResult>, case: BlankCase): Int =
        results.count { it.case == case }

    // 经过回落的件数：recovered 为 true 的条目，即非 NONE 档。
    fun recoveredCount(results: List<BlankSafeResult>): Int =
        results.count { it.recovered }

    // 兜底回收率：回落件数 / 总件数；空表记 0，不除零。
    fun recoveryRate(results: List<BlankSafeResult>): Double {
        if (results.isEmpty()) return 0.0
        return recoveredCount(results).toDouble() / results.size
    }

    // 未兜底（正常）件数：供对照输入质量。
    fun pristineCount(results: List<BlankSafeResult>): Int =
        results.count { it.case == BlankCase.NONE }

    // 确定性校验批量入口：全部条目都必须有限且在区间内；
    // 适用条件：验收侧整批过检，任一不合格即返回 false。
    fun allDeterminate(results: List<BlankSafeResult>): Boolean =
        results.all { HollowspotblankHost.isDeterminate(it) }

    // 各档占比：指定档位件数 / 总件数；空表回 0。
    fun shareOf(results: List<BlankSafeResult>, case: BlankCase): Double {
        if (results.isEmpty()) return 0.0
        return countOf(results, case).toDouble() / results.size
    }

    // 基准值一致率：四项都等于默认基准的条目占比，
    // 用于判断全 NaN / 空磨石这类整段补位是否按预期回落。
    fun baselineMatchCount(results: List<BlankSafeResult>): Int = results.count {
        it.lengthMm == BLANK_DEFAULT_LENGTH &&
            it.widthMm == BLANK_DEFAULT_WIDTH &&
            it.thicknessMm == BLANK_DEFAULT_THICK &&
            it.gritMesh == BLANK_DEFAULT_GRIT
    }

    // 兜底档位种类数：出现过的不同 case 数，空表为 0。
    fun distinctCases(results: List<BlankSafeResult>): Int =
        results.map { it.case }.toSet().size

    // 异常档（六类兜底）总数：剔除 NONE 后的件数，与 recoveredCount 同口径的明细版。
    fun fallbackCaseCount(results: List<BlankSafeResult>): Int =
        results.count { it.case != BlankCase.NONE }

    // 主导兜底档：件数最多的非 NONE 档；全为正常件回 NONE。
    fun dominantCase(results: List<BlankSafeResult>): BlankCase {
        val fallback = results.filter { it.case != BlankCase.NONE }
        if (fallback.isEmpty()) return BlankCase.NONE
        return fallback.groupBy { it.case }
            .entries
            .sortedByDescending { it.value.size }
            .first()
            .key
    }

    // 出现过的档位标签清单：按枚举顺序去重，供审计表展示。
    fun caseLabelList(results: List<BlankSafeResult>): List<String> =
        results.map { it.case.label }.distinct()

    // 审计汇总：总数、回落数、确定性不合格数、档位种类数一次带出。
    fun audit(results: List<BlankSafeResult>): BlankAuditSummary {
        val indeterminate = results.count { !HollowspotblankHost.isDeterminate(it) }
        return BlankAuditSummary(
            total = results.size,
            fallbackCount = fallbackCaseCount(results),
            indeterminateCount = indeterminate,
            distinctCaseCount = distinctCases(results)
        )
    }

    // 基准补位件数：来源为 baseline 的回落条目，对应整段补位类兜底。
    fun baselineSourceCount(results: List<BlankSafeResult>): Int =
        results.count { HollowspotblankHost.sourceOf(it.case) == BLANK_SOURCE_BASELINE }

    // 边界截断件数：来源为 clamp 的回落条目，对应极巨/极微/零厚度类兜底。
    fun clampSourceCount(results: List<BlankSafeResult>): Int =
        results.count { HollowspotblankHost.sourceOf(it.case) == BLANK_SOURCE_CLAMP }

    // 兜底档位标签清单：只列非 NONE 档，便于登记侧按档位回溯。
    fun fallbackLabelList(results: List<BlankSafeResult>): List<String> =
        results.filter { it.case != BlankCase.NONE }
            .map { it.case.label }
            .distinct()
}
