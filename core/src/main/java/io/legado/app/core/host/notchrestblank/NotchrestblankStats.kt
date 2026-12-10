package io.legado.app.core.host.notchrestblank

/**
 * 卧凹托·汇总：把多条兜底结果聚合成形态分布报告。
 * 适用条件：只计数不回改单条结果；各形态件数可由报告字段逐项回源。
 */

/** 兜底汇总报告：总调用次数、各状态码件数、形态种数、正常与兜底条数、正常占比。 */
data class NotchrestblankStatsReport(
    val total: Int,
    val byCode: Map<Int, Int>,
    val distinctCodes: Int,
    val normalCount: Int,
    val triggeredCount: Int,
    val normalRate: Double,
)

/** 汇总器：record 追加，summarize 出报告，reset 清空。 */
class NotchrestblankStats {

    // 已记录兜底结果：只追加不修改。
    private val fallbacks = mutableListOf<NotchrestblankFallback>()

    /** 追加一条兜底结果。 */
    fun record(fallback: NotchrestblankFallback) {
        fallbacks.add(fallback)
    }

    /** 批量追加：口径与单条一致。 */
    fun recordAll(items: List<NotchrestblankFallback>) {
        fallbacks.addAll(items)
    }

    /** 清空记录：供新一轮兜底统计前复位。 */
    fun reset() {
        fallbacks.clear()
    }

    /** 已记录条数。 */
    fun size(): Int {
        return fallbacks.size
    }

    /**
     * 生成汇总报告。
     * 形态种数按出现过的状态码去重计数；正常与兜底条数分列，便于看兜底命中率。
     */
    fun summarize(): NotchrestblankStatsReport {
        val total = fallbacks.size
        // 各状态码件数：分组计数。
        val byCode = fallbacks.groupingBy { it.code }.eachCount()
        // 出现过的形态种数：码去重后的个数。
        val distinctCodes = byCode.size
        // 正常条数：状态码为 OK 的条目。
        val normalCount = fallbacks.count { it.code == NotchrestblankCode.OK }
        // 兜底条数：总量减正常量。
        val triggeredCount = total - normalCount
        // 正常占比防除零：总量为 0 时回退 0.0。
        val normalRate = if (total > 0) normalCount.toDouble() / total else 0.0
        return NotchrestblankStatsReport(
            total = total,
            byCode = byCode,
            distinctCodes = distinctCodes,
            normalCount = normalCount,
            triggeredCount = triggeredCount,
            normalRate = normalRate,
        )
    }

    /**
     * 兜底命中率：触发兜底的条数 / 总条数，总量为 0 时回退 0.0。
     * 适用条件：上层看板直接取用，避免各处重复写除零判断。
     */
    fun fallbackRate(): Double {
        if (fallbacks.isEmpty()) {
            return 0.0
        }
        val triggered = fallbacks.count { it.code != NotchrestblankCode.OK }
        return triggered.toDouble() / fallbacks.size
    }

    /** 指定兜底码的条数：无该码时回退 0，便于看单一异常形态占比。 */
    fun countOfCode(code: Int): Int {
        return fallbacks.count { it.code == code }
    }

    /** 是否出现过指定形态：供看板点亮异常类型节点。 */
    fun hasCode(code: Int): Boolean {
        return countOfCode(code) > 0
    }
}
