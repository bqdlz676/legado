package io.legado.app.core.host.anchorstockblank

/**
 * 兜底分布汇总：统计一批记录落在各兜底类别的次数与兜底占比。
 * 适用条件：只累加已产出的 [AnchorstockBlankRecord]；空批返回全零快照，
 * 占比在总数为零时记零，避免除零。
 */
data class AnchorstockBlankStatsSnapshot(
    val totalCount: Int,
    val fallbackCount: Int,
    val normalCount: Int,
    val fallbackRatio: Double,
    val countByKind: Map<Int, Int>,
    val dominantKindCode: Int,
    val dominantKindLabel: String
)

/** 累加器：按枚举 code 计数；字典 key 为 code，便于持久化与对照。 */
class AnchorstockBlankStats {

    private var total: Int = 0
    private var fallback: Int = 0
    private var normal: Int = 0
    private val counts = HashMap<Int, Int>()

    /** 喂入一条记录；NORMAL 不计入兜底，其余类别累加进对应 code。 */
    fun add(record: AnchorstockBlankRecord) {
        total += 1
        counts[record.kind.code] = (counts[record.kind.code] ?: 0) + 1
        if (record.isFallback) {
            fallback += 1
        } else {
            normal += 1
        }
    }

    /** 取快照：兜底占比 = 兜底条数 / 总数；众数类别取计数最高者，并列取 code 小者。 */
    fun snapshot(): AnchorstockBlankStatsSnapshot {
        val ratio = if (total == 0) 0.0 else fallback.toDouble() / total
        var dominantCode = 0
        var dominantCount = 0
        counts.forEach { (code, count) ->
            if (count > dominantCount || (count == dominantCount && code < dominantCode)) {
                dominantCount = count
                dominantCode = code
            }
        }
        val dominantLabel = if (total == 0) "" else AnchorstockBlankKind.fromCode(dominantCode).label
        return AnchorstockBlankStatsSnapshot(
            totalCount = total,
            fallbackCount = fallback,
            normalCount = normal,
            fallbackRatio = ratio,
            countByKind = counts.toMap(),
            dominantKindCode = dominantCode,
            dominantKindLabel = dominantLabel
        )
    }

    /** 清空累加状态；复用实例前调用。 */
    fun reset() {
        total = 0
        fallback = 0
        normal = 0
        counts.clear()
    }

    /** 便捷批量入口：喂入整批记录并返回快照。 */
    fun collect(records: List<AnchorstockBlankRecord>): AnchorstockBlankStatsSnapshot {
        records.forEach { add(it) }
        return snapshot()
    }

    /** 指定类别占比：该类条数 / 总数；空批返回零。 */
    fun ratioOf(kind: AnchorstockBlankKind): Double {
        if (total == 0) return 0.0
        return (counts[kind.code] ?: 0).toDouble() / total
    }

    /** 危急态条数：全 NaN、极巨、极微三类合计，供告警层统计必须兜底的输入。 */
    fun criticalCount(): Int {
        val criticalCodes = setOf(
            AnchorstockBlankKind.ALL_NAN.code,
            AnchorstockBlankKind.EXTREME_HIGH.code,
            AnchorstockBlankKind.EXTREME_LOW.code
        )
        return counts.filterKeys { it in criticalCodes }.values.sum()
    }

    /** 最常出现的兜底类别：空批回退 NORMAL；并列取 code 小者，结果确定。 */
    fun mostFrequentKind(): AnchorstockBlankKind {
        if (total == 0) return AnchorstockBlankKind.NORMAL
        var dominantCode = 0
        var dominantCount = 0
        counts.forEach { (code, count) ->
            if (count > dominantCount || (count == dominantCount && code < dominantCode)) {
                dominantCount = count
                dominantCode = code
            }
        }
        return AnchorstockBlankKind.fromCode(dominantCode)
    }

    /** 某类别条数：未出现返回零。 */
    fun countOf(kind: AnchorstockBlankKind): Int {
        return counts[kind.code] ?: 0
    }

    /** 是否全批兜底：没有一条正常输入时返回真，供展示层切换空态版式。 */
    fun isAllFallback(): Boolean = total > 0 && normal == 0

    /** 正常条目条数直取：供表单层统计有效提交数。 */
    fun normalCount(): Int = normal
}
