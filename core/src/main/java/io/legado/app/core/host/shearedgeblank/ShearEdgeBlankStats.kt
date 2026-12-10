package io.legado.app.core.host.shearedgeblank

/**
 * 兜底批次统计：统计一批兜底结果的类别分布、兜底占比与确定性自检。
 * 纯函数聚合，不持有可变状态；空批次返全零汇总，不做除零。
 */

/** 汇总出参：总数、兜底条数、正常条数、各类别计数与确定性结论。 */
data class BlankSummary(
    // 样本总数：含兜底与正常两类。
    val total: Int,
    // 触发兜底的条数（OK 之外的类别）。
    val fallbackCount: Int,
    // 未触发兜底、入参合法的条数。
    val okCount: Int,
    // 类别中文名到条数的映射。
    val byKind: Map<String, Int>,
    // 全部样本是否均为确定对象；本包恒为 true，供自检留痕。
    val allDeterministic: Boolean
)

/** 兜底汇总宿主：重复汇总同一批次结果一致，无随机与缓存。 */
class ShearEdgeBlankStats {

    /** 安全比值：分母非正返 0，避免空批次除零；用于兜底占比类统计。 */
    fun safeRatio(part: Int, whole: Int): Double {
        // whole 为 0 时没有可比基准，直接归零而不抛算术异常。
        if (whole <= 0) return 0.0
        return part.toDouble() / whole.toDouble()
    }

    /** 汇总一批兜底结果：兜底与正常分流，类别分组计数，确定性整体判定。 */
    fun summarize(fallbacks: List<BlankFallback>): BlankSummary {
        // 空列表直接返全零；适用条件：台账尚未选入纸样的空态。
        if (fallbacks.isEmpty()) {
            return BlankSummary(0, 0, 0, emptyMap(), true)
        }
        // 兜底与正常分流：OK 之外都算兜底触发。
        val fallbackList = fallbacks.filter { it.kind != FallbackKind.OK }
        val okList = fallbacks.filter { it.kind == FallbackKind.OK }
        // 类别分组：按中文名计数，便于台账直观看出哪类兜底最多。
        val byKind = fallbacks.groupingBy { it.kind.zh }.eachCount()
        // 整体确定性：任一条目非确定才为 false；本包工厂恒回填确定性对象。
        val allDeterministic = fallbacks.all { it.deterministic }
        // 汇总对象一次组装；字段与 BlankSummary 注释一一对应。
        return BlankSummary(
            total = fallbacks.size,
            fallbackCount = fallbackList.size,
            okCount = okList.size,
            byKind = byKind,
            allDeterministic = allDeterministic
        )
    }

    /** 统计指定兜底类别的条数；供测试与台账单独核对某一类兜底。 */
    fun countKind(fallbacks: List<BlankFallback>, kind: FallbackKind): Int {
        // 只数类别匹配的条目；正常类 OK 同样可按本方法计数。
        return fallbacks.count { it.kind == kind }
    }

    /** 兜底占比：兜底条数占总数比值；空批次由 safeRatio 兜底返 0。 */
    fun fallbackRatio(fallbacks: List<BlankFallback>): Double {
        // 分子兜底条数，分母总条数；空批次返 0 而非 100%。
        return safeRatio(fallbacks.count { it.kind != FallbackKind.OK }, fallbacks.size)
    }

    /** 正常占比：合法入参占总数比值；与兜底占比互补。 */
    fun okRatio(fallbacks: List<BlankFallback>): Double {
        // 分子 OK 条数，分母总条数；口径与 fallbackRatio 对称。
        return safeRatio(fallbacks.count { it.kind == FallbackKind.OK }, fallbacks.size)
    }

    /** 确定性条数：回填确定对象的样本数；本包应等于总数。 */
    fun deterministicCount(fallbacks: List<BlankFallback>): Int {
        // 逐条目检查 deterministic 标志；true 计入确定性条数。
        return fallbacks.count { it.deterministic }
    }

    /** 兜底类别是否全覆盖：六类兜底在样本中都出现过则为 true；供自检核对覆盖度。 */
    fun allKindsCovered(fallbacks: List<BlankFallback>): Boolean {
        // 取样本出现的类别集合，与 Host 六类清单逐一比对。
        val present = fallbacks.map { it.kind }.toSet()
        return FallbackKind.values().filter { it != FallbackKind.OK }.all { present.contains(it) }
    }

    /** 已出现类别集合：返回样本中命中过的兜底类别（含 OK），供覆盖度核对。 */
    fun presentKinds(fallbacks: List<BlankFallback>): Set<FallbackKind> {
        // 映射类别后去重；集合只读，调用方不可回写原批次。
        return fallbacks.map { it.kind }.toSet()
    }

    /** 按错误码统计条数：类别编号与枚举 code 一致，供台账按码分流。 */
    fun countByCode(fallbacks: List<BlankFallback>, code: Int): Int {
        // 逐条比对 code；OK 码也可按本方法统计合法入参。
        return fallbacks.count { it.code == code }
    }

    /** 是否存在任一兜底：批次里出现非 OK 类别即为 true；空批次返 false。 */
    fun hasAnyFallback(fallbacks: List<BlankFallback>): Boolean {
        // 任一条目触发兜底即返 true；不用 count > 0 再判，短路即可。
        return fallbacks.any { it.kind != FallbackKind.OK }
    }

    /** 回填幅面对出口：逐条取兜底回填的宽长配对，供渲染层批量占位。 */
    fun neutralPairs(fallbacks: List<BlankFallback>): List<Pair<Double, Double>> {
        // 映射宽长配对；空批次返空表，不造哨兵配对。
        return fallbacks.map { it.fallbackWidthMm to it.fallbackLengthMm }
    }

    /** 正常条目幅面均值：合法入参宽长均值；空批次或全兜底返 0。 */
    fun averageOkDimension(fallbacks: List<BlankFallback>): Double {
        // 先筛 OK 条目；空集合返 0，避免除零。
        val okList = fallbacks.filter { it.kind == FallbackKind.OK }
        if (okList.isEmpty()) return 0.0
        val sum = okList.map { it.fallbackWidthMm + it.fallbackLengthMm }.sum()
        return sum / okList.size / 2.0
    }

    /** 最频繁兜底类别：返回条数最多的兜底中文名；空批次或全正常返空串。 */
    fun dominantFallback(fallbacks: List<BlankFallback>): String {
        // 先筛兜底条目；空集合返空串，避免取首条越界。
        val fallbackList = fallbacks.filter { it.kind != FallbackKind.OK }
        if (fallbackList.isEmpty()) return ""
        // 分组后取条数最大者；并列按类别序取先到者，保证结果确定。
        return fallbackList.groupingBy { it.kind.zh }.eachCount()
            .entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .first().key
    }
}
