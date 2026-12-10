package io.legado.app.core.host.crackleblank

// Stats 对一批兜底结果做归类统计：各类计数、六类是否都被覆盖、归一化值是否仍在界内。
// 为什么做界内复核：兜底的承诺是“产出界内确定值”，Stats 这道复核相当于第二道闸，
// 一旦日后改钳制规则放跑越界值，汇总时立刻能暴露。
// 适用条件：输入为 Host.resolve 或工厂产物；纯函数，重复调用结果一致。

/** 兜底批次汇总：七类（含 NONE）计数、六类覆盖标记、越界复核失败条数。 */
data class CrackleBlankBatchSummary(
    val total: Int,
    val noneCount: Int,
    val emptyGlazeCount: Int,
    val zeroThicknessCount: Int,
    val negativeColorantCount: Int,
    val allNanCount: Int,
    val oversizedCount: Int,
    val underMinCount: Int,
    val sixKindsCovered: Boolean,
    val outOfBoundsCount: Int
)

/** 兜底聚合器。 */
class CrackleBlankStats {

    /** 汇总整批兜底结果；空批返回全零摘要，不抛异常。 */
    fun summarize(items: List<CrackleBlankFallback>): CrackleBlankBatchSummary {
        val none = items.count { it.kind == CrackleBlankKind.NONE }
        val empty = items.count { it.kind == CrackleBlankKind.EMPTY_GLAZE }
        val zero = items.count { it.kind == CrackleBlankKind.ZERO_THICKNESS }
        val neg = items.count { it.kind == CrackleBlankKind.NEGATIVE_COLORANT }
        val nan = items.count { it.kind == CrackleBlankKind.ALL_NAN }
        val over = items.count { it.kind == CrackleBlankKind.OVERSIZED }
        val under = items.count { it.kind == CrackleBlankKind.UNDER_MIN }

        val covered = empty > 0 && zero > 0 && neg > 0 && nan > 0 && over > 0 && under > 0
        val outOfBounds = items.count { !withinBounds(it) }

        return CrackleBlankBatchSummary(
            total = items.size,
            noneCount = none,
            emptyGlazeCount = empty,
            zeroThicknessCount = zero,
            negativeColorantCount = neg,
            allNanCount = nan,
            oversizedCount = over,
            underMinCount = under,
            sixKindsCovered = covered,
            outOfBoundsCount = outOfBounds
        )
    }

    /** 兜底触发率：非 NONE 样占比；空批返回 0。 */
    fun fallbackRatio(items: List<CrackleBlankFallback>): Double {
        if (items.isEmpty()) return 0.0
        val triggered = items.count { it.kind != CrackleBlankKind.NONE }
        return round2(triggered.toDouble() / items.size)
    }

    /** 拦截样计数：BLOCKING 类兜底不得进入发色统计，单独列出供质量拦截。 */
    fun blockingCount(items: List<CrackleBlankFallback>): Int {
        val host = CrackleBlankHost()
        return items.count { host.severityOf(it.kind) == CrackleSeverity.BLOCKING }
    }

    /** 待复测样计数：WARN 类兜底复测合格后可回正常批次。 */
    fun warnCount(items: List<CrackleBlankFallback>): Int {
        val host = CrackleBlankHost()
        return items.count { host.severityOf(it.kind) == CrackleSeverity.WARN }
    }

    /**
     * 可挽回占比：WARN 类占触发兜底样的比例。
     * 为什么看这个：BLOCKING 多是记录错误，WARN 多是量程问题，后者复测成本低，
     * 这个比例帮助判断整批数据是录入问题还是测量体系问题。
     */
    fun recoverableRatio(items: List<CrackleBlankFallback>): Double {
        val triggered = items.count { it.kind != CrackleBlankKind.NONE }
        if (triggered == 0) return 0.0
        return round2(warnCount(items).toDouble() / triggered)
    }

    /** 审计一致性复核：严重度必须与类别规则吻合，提示文案非空；不一致即记复核失败。 */
    fun auditConsistency(audits: List<CrackleBlankAudit>): Int {
        val host = CrackleBlankHost()
        return audits.count { audit ->
            val expected = host.severityOf(audit.fallback.kind)
            audit.severity != expected || audit.retryHint.isBlank()
        }
    }

    /** 指定类别计数：供报表按单一兜底原因下钻，键值与枚举一一对应。 */
    fun kindCount(items: List<CrackleBlankFallback>, kind: CrackleBlankKind): Int {
        return items.count { it.kind == kind }
    }

    /** 触发兜底计数：非 NONE 样片条数；与 noneRatio 互补，供批次质量看板。 */
    fun triggeredCount(items: List<CrackleBlankFallback>): Int {
        return items.count { it.kind != CrackleBlankKind.NONE }
    }

    /** 合法直通占比：未触发兜底的样片比例；空批返回 0。 */
    fun noneRatio(items: List<CrackleBlankFallback>): Double {
        if (items.isEmpty()) return 0.0
        val none = items.count { it.kind == CrackleBlankKind.NONE }
        return round2(none.toDouble() / items.size)
    }

    /** 单条复核：归一化厚度与着色剂都须落在闭区间，且不为 NaN。 */
    fun withinBounds(item: CrackleBlankFallback): Boolean {
        if (item.normalizedThicknessMm.isNaN() || item.normalizedColorantPercent.isNaN()) {
            return false
        }
        val thicknessOk = item.normalizedThicknessMm >= CrackleBlankBounds.THICKNESS_MIN_MM &&
            item.normalizedThicknessMm <= CrackleBlankBounds.THICKNESS_MAX_MM
        val colorantOk = item.normalizedColorantPercent >= CrackleBlankBounds.COLORANT_MIN_PERCENT &&
            item.normalizedColorantPercent <= CrackleBlankBounds.COLORANT_MAX_PERCENT
        return thicknessOk && colorantOk
    }

    private fun round2(value: Double): Double {
        return kotlin.math.round(value * 100.0) / 100.0
    }
}
