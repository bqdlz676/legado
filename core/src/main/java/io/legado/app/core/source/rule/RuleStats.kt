package io.legado.app.core.source.rule

/**
 * 规则计数单体（monoid）：正常解析步数 [parsed] 与降级 Literal 步数 [degraded] 的纯数值累加。
 *
 * 〔代数口径，供分片汇总与离线对账复用〕
 * - **结合律**：`(a merge b) merge c` 与 `a merge (b merge c)` 逐分量相等——两个分量各自走
 *   整数加法，加法结合，故分片汇总的先后次序不改变终值；多段规则分别统计后再归并时，
 *   无须保证归并顺序。
 * - **单位元**：[ZERO]（全 0）满足 `c merge ZERO = c`；空清单汇总从 ZERO 起算。
 * - **交换律**：整数加法可交换，`a merge b = b merge a`；归并对片间顺序不敏感。
 *
 * 〔边界口径〕调用方保证增量非负；本件不钳位、不倒扣，负增量属于接线层口径错误，
 * 不在本件静默吞掉。不读时钟、不打日志、不持有跨调用可变状态。
 *
 * @param parsed 识别出带前缀合法形态的步骤数
 * @param degraded 降级为 [io.legado.app.core.source.rule.RuleExpr.Literal] 的步骤数
 */
data class RuleStats(val parsed: Int, val degraded: Int) {

    /**
     * 累加一组增量，返回新计数；本对象不变。
     */
    fun bump(parsed: Int, degraded: Int): RuleStats =
        RuleStats(parsed = this.parsed + parsed, degraded = this.degraded + degraded)

    /**
     * 取当前计数的不可变快照；返回副本，后续 [bump] / [merge] 不改快照。
     */
    fun snapshot(): RuleStats = copy()

    /**
     * 与另一组计数逐分量相加（monoid 合并），返回新计数；两侧入参均不被修改。
     */
    fun merge(other: RuleStats): RuleStats =
        RuleStats(parsed = parsed + other.parsed, degraded = degraded + other.degraded)

    companion object {
        /** 计数单位元：空规则集 / 初始化起算点。 */
        val ZERO: RuleStats = RuleStats(0, 0)
    }
}
