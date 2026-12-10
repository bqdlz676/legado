package io.legado.app.core.host.claystampblank

/**
 * 兜底场景批量统计：按六种场景归集计数，统计钳制与补值占比。
 * 为什么单独成 Stats 层：兜底判定在 Host，跨条场景分布属于质量视角，
 * 拆开后 Host 不维护计数状态，场景口径可单独复核。
 * 适用条件：空批返回零值汇总，不抛异常。
 */
class ClaystampBlankStats {

    /** 汇总结果：场景计数以错误码为键，另记钳制数、补值数与直通数。 */
    data class BlankSummary(
        val total: Int,
        val caseDistribution: Map<Int, Int>,
        val clampedCount: Int,
        val filledCount: Int,
        val safeCount: Int
    )

    /** 汇总入口：逐条读取兜底结果，按错误码归集。 */
    fun summarize(snapshots: List<BlankSnapshot>): BlankSummary {
        // 空批直接零值结构，杜绝后续除零；属兜底分支而非功能降级。
        if (snapshots.isEmpty()) {
            return BlankSummary(0, emptyMap(), 0, 0, 0)
        }
        val buckets = HashMap<Int, Int>()
        var clamped = 0
        var filled = 0
        var safe = 0
        for (snap in snapshots) {
            val code = snap.result.errorCode
            buckets[code] = (buckets[code] ?: 0) + 1
            if (snap.result.clamped) {
                clamped += 1
            }
            if (snap.result.filled) {
                filled += 1
            }
            if (code == BlankCode.OK_SAFE) {
                safe += 1
            }
        }
        return BlankSummary(
            total = snapshots.size,
            caseDistribution = buckets,
            clampedCount = clamped,
            filledCount = filled,
            safeCount = safe
        )
    }

    /** 六种场景是否齐全：返回每个枚举场景键是否在批中出现，供兜底覆盖自检。 */
    fun casePresence(snapshots: List<BlankSnapshot>): Map<BlankCase, Boolean> {
        val present = snapshots.map { it.result.errorCode }.toSet()
        val presence = HashMap<BlankCase, Boolean>()
        for (case in BlankCase.values()) {
            presence[case] = present.contains(case.code)
        }
        return presence
    }

    /** 场景占比：返回错误码到占批总量比例的映射，空批返回空表。 */
    fun caseRatio(snapshots: List<BlankSnapshot>): Map<Int, Double> {
        val summary = summarize(snapshots)
        if (summary.total == 0) {
            return emptyMap()
        }
        val ratioMap = HashMap<Int, Double>()
        for ((code, count) in summary.caseDistribution) {
            ratioMap[code] = count.toDouble() / summary.total
        }
        return ratioMap
    }

    /** 直通率：合法直通记录占批总量比例；空批回落 0。 */
    fun safeRate(snapshots: List<BlankSnapshot>): Double {
        val summary = summarize(snapshots)
        if (summary.total == 0) {
            return 0.0
        }
        return summary.safeCount.toDouble() / summary.total
    }

    /** 钳制率：经过上下限钳制的记录占比，反映批次超界程度。 */
    fun clampedRate(snapshots: List<BlankSnapshot>): Double {
        val summary = summarize(snapshots)
        if (summary.total == 0) {
            return 0.0
        }
        return summary.clampedCount.toDouble() / summary.total
    }

    /** 补值率：缺省值被填入的记录占比，反映批次字段缺失程度。 */
    fun filledRate(snapshots: List<BlankSnapshot>): Double {
        val summary = summarize(snapshots)
        if (summary.total == 0) {
            return 0.0
        }
        return summary.filledCount.toDouble() / summary.total
    }

    /** 指定场景计数：按错误码取条数，未出现回落 0。 */
    fun countOfCase(snapshots: List<BlankSnapshot>, code: Int): Int {
        val summary = summarize(snapshots)
        return summary.caseDistribution[code] ?: 0
    }

    /** 兜底标签清单：返回批中出现过的场景中文名，保持枚举顺序。 */
    fun presentLabels(snapshots: List<BlankSnapshot>): List<String> {
        val present = snapshots.map { it.result.errorCode }.toSet()
        return BlankCase.values().filter { present.contains(it.code) }.map { it.label }
    }

    /** 出现过的错误码清单：按枚举顺序排列，供场景归集核对；直通码一并保留。 */
    fun presentCodes(snapshots: List<BlankSnapshot>): List<Int> {
        val present = snapshots.map { it.result.errorCode }.toSet()
        return (BlankCase.values().map { it.code } + BlankCode.OK_SAFE)
            .filter { present.contains(it) }
    }

    /** 直通件标签清单：未补值未钳制的合法记录，按输入顺序保留。 */
    fun safeList(snapshots: List<BlankSnapshot>): List<String> {
        return snapshots
            .filter { it.result.errorCode == BlankCode.OK_SAFE }
            .map { "h${format2(it.result.heightCm)}·s${format2(it.result.shoulderCm)}·c${format2(it.result.clayKg)}" }
    }

    /** 批中最主要场景：计数最高的错误码；空批回落直通码。 */
    fun dominantCode(snapshots: List<BlankSnapshot>): Int {
        val summary = summarize(snapshots)
        if (summary.total == 0) {
            return BlankCode.OK_SAFE
        }
        return summary.caseDistribution.maxByOrNull { it.value }?.key ?: BlankCode.OK_SAFE
    }

    /** 非直通件数：经过兜底处理的记录条数，与直通件数互补。 */
    fun fallbackCount(snapshots: List<BlankSnapshot>): Int {
        return snapshots.count { it.result.errorCode != BlankCode.OK_SAFE }
    }

    /** 两位小数格式化：仅用于标签文案，非法值回落 0.00。 */
    private fun format2(value: Double): String {
        val safe = if (value.isFinite()) value else 0.0
        return String.format("%.2f", safe)
    }
}
