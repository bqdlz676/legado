package io.legado.app.core.a2.srcrule2

/**
 * 规则画像只读快照：解析总数、三种支路次数、非法与空命中计数。
 *
 * 为什么用不可变快照：计数在阅读链路里持续累加，直接暴露可变字段会让上层读到半更新
 * 状态；取快照时刻冻结一帧，各项指标基于同一帧数字对账。
 *
 * @param parsedCount 已解析表达式总条数
 * @param cssCount 识别为 CSS 支路的条数
 * @param xpathCount 识别为 XPath 支路的条数
 * @param regexCount 识别为正则支路的条数
 * @param invalidCount 空表达式 / 未知前缀 / 缺体的条数
 * @param emptyHitCount 候选全空、取值落空的次数
 */
data class RuleStats(
    val parsedCount: Long,
    val cssCount: Long,
    val xpathCount: Long,
    val regexCount: Long,
    val invalidCount: Long,
    val emptyHitCount: Long,
) {
    companion object {
        /** 空基线：六项归零，避免下游对 null 快照拆字段。 */
        val Empty: RuleStats = RuleStats(0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：表达式支路与取值支路就地递增，取 [snapshot] 冻结一帧上报。
 *
 * 为什么分两个 record 入口：支路次数来自表达式拆解，emptyHit 来自候选取值，两路数据
 * 在不同时机到达；合在一个入口会强迫上层先凑齐表达式与候选再上报。
 */
class RuleStatsRecorder {

    private var parsedCount = 0L
    private var cssCount = 0L
    private var xpathCount = 0L
    private var regexCount = 0L
    private var invalidCount = 0L
    private var emptyHitCount = 0L

    /** 上报一条拆解结果：按支路归类，invalid 单独计数。 */
    fun record(expr: RuleExpr) {
        parsedCount++
        when (expr.kind) {
            ExprKind.CSS -> cssCount++
            ExprKind.XPATH -> xpathCount++
            ExprKind.REGEX -> regexCount++
            // INVALID 不进支路次数，只走 invalid 计数，避免一条坏规则被数两遍。
            ExprKind.INVALID -> Unit
        }
        if (expr.invalid) invalidCount++
    }

    /** 上报一次取值结果：仅全空命中计入 emptyHit。 */
    fun record(pick: PickResult) {
        if (pick.emptyHit) emptyHitCount++
    }

    /** 取当前计数只读快照；零记录各项归零。 */
    fun snapshot(): RuleStats = RuleStats(
        parsedCount = parsedCount,
        cssCount = cssCount,
        xpathCount = xpathCount,
        regexCount = regexCount,
        invalidCount = invalidCount,
        emptyHitCount = emptyHitCount,
    )
}
