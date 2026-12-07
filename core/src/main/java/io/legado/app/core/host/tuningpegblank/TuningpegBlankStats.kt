package io.legado.app.core.host.tuningpegblank

/**
 * 兜底分布汇总：统计一批记录落在各兜底类别的次数与兜底占比。
 * 适用条件：只累加已产出的 [TuningpegBlankRecord]；空批返回全零快照，
 * 占比在总数为零时记零，避免除零。
 */
data class TuningpegBlankStatsSnapshot(
    val totalCount: Int,
    val fallbackCount: Int,
    val normalCount: Int,
    val fallbackRatio: Double,
    val countByKind: Map<Int, Int>,
    val dominantKindCode: Int,
    val dominantKindLabel: String,
    val criticalCount: Int
)

/** 累加器：按枚举 code 计数；字典 key 为 code，便于持久化与对照。 */
class TuningpegBlankStats {

    private var total: Int = 0
    private var fallback: Int = 0
    private var normal: Int = 0
    private val counts = HashMap<Int, Int>()

    /** 喂入一条记录；NORMAL 不计入兜底，其余类别累加进对应 code。 */
    fun add(record: TuningpegBlankRecord) {
        total += 1
        counts[record.kind.code] = (counts[record.kind.code] ?: 0) + 1
        if (record.isFallback) {
            fallback += 1
        } else {
            normal += 1
        }
    }

    /** 取快照：兜底占比 = 兜底条数 / 总数；众数类别取计数最高者，并列取 code 小者。 */
    fun snapshot(): TuningpegBlankStatsSnapshot {
        val ratio = if (total == 0) 0.0 else fallback.toDouble() / total
        var dominantCode = 0
        var dominantCount = 0
        counts.forEach { (code, count) ->
            if (count > dominantCount || (count == dominantCount && code < dominantCode)) {
                dominantCount = count
                dominantCode = code
            }
        }
        val dominantLabel = if (total == 0) "" else TuningpegBlankKind.fromCode(dominantCode).label
        return TuningpegBlankStatsSnapshot(
            totalCount = total,
            fallbackCount = fallback,
            normalCount = normal,
            fallbackRatio = ratio,
            countByKind = counts.toMap(),
            dominantKindCode = dominantCode,
            dominantKindLabel = dominantLabel,
            criticalCount = criticalCount()
        )
    }

    /** 清空累加状态；复用实例前调用，保证幂等计数不串批。 */
    fun reset() {
        total = 0
        fallback = 0
        normal = 0
        counts.clear()
    }

    /** 便捷批量入口：喂入整批记录并返回快照。 */
    fun collect(records: List<TuningpegBlankRecord>): TuningpegBlankStatsSnapshot {
        records.forEach { add(it) }
        return snapshot()
    }

    /** 指定类别占比：该类条数 / 总数；空批返回零。 */
    fun ratioOf(kind: TuningpegBlankKind): Double {
        if (total == 0) return 0.0
        return (counts[kind.code] ?: 0).toDouble() / total
    }

    /** 危急态条数：全 NaN、极巨、极微三类合计，供告警层统计必须复核的输入。 */
    fun criticalCount(): Int {
        val criticalCodes = setOf(
            TuningpegBlankKind.ALL_NAN.code,
            TuningpegBlankKind.EXTREME_HIGH.code,
            TuningpegBlankKind.EXTREME_LOW.code
        )
        return counts.filterKeys { it in criticalCodes }.values.sum()
    }

    /** 最常出现的兜底类别：空批回退 NORMAL；并列取 code 小者，结果确定。 */
    fun mostFrequentKind(): TuningpegBlankKind {
        if (total == 0) return TuningpegBlankKind.NORMAL
        var dominantCode = 0
        var dominantCount = 0
        counts.forEach { (code, count) ->
            if (count > dominantCount || (count == dominantCount && code < dominantCode)) {
                dominantCount = count
                dominantCode = code
            }
        }
        return TuningpegBlankKind.fromCode(dominantCode)
    }

    /** 某类别条数：未出现返回零。 */
    fun countOf(kind: TuningpegBlankKind): Int = counts[kind.code] ?: 0

    /** 是否全批兜底：没有一条正常输入时返回真，供展示层切换空态版式。 */
    fun isAllFallback(): Boolean = total > 0 && normal == 0

    /** 正常条目条数直取：供表单层统计有效提交数。 */
    fun normalCount(): Int = normal

    companion object {
        /** 空统计：全零空表，与空批快照口径一致。 */
        val Empty: TuningpegBlankStatsSnapshot = TuningpegBlankStatsSnapshot(
            totalCount = 0,
            fallbackCount = 0,
            normalCount = 0,
            fallbackRatio = 0.0,
            countByKind = emptyMap(),
            dominantKindCode = 0,
            dominantKindLabel = "",
            criticalCount = 0
        )
    }
}
