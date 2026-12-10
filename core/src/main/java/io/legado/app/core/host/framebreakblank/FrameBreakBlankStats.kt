package io.legado.app.core.host.framebreakblank

/**
 * 兜底汇总 Stats：统计异常类别分布与兜底合格率。
 * 只消费 BlankResult，不重复识别入参类别。
 */
data class BlankSummary(
    val total: Int,
    val fallbackCount: Int,
    val kindCounts: Map<BlankKind, Int>,
    val fallbackRatio: Double,
    val allRecoveredInRange: Boolean
)

/**
 * 兜底汇总器：纯函数，幂等复算结果一致。
 */
class FrameBreakBlankStats {

    private val host = FrameBreakBlankHost()

    /**
     * 汇总一组兜底结果。
     *
     * allRecoveredInRange 要求每条回落值都在标定区间；
     * 正常条目原值本就合法，兜底条目走缺省值，二者都纳入复核。
     */
    fun summarize(results: List<BlankResult>): BlankSummary {
        val kindCounts = results.groupingBy { it.kind }.eachCount()
        val fallbackCount = results.count { it.fallback }
        val ratio = if (results.isEmpty()) 0.0 else fallbackCount.toDouble() / results.size
        val inRange = results.all { host.recoveredInRange(it) }

        return BlankSummary(
            total = results.size,
            fallbackCount = fallbackCount,
            kindCounts = kindCounts,
            fallbackRatio = ratio,
            allRecoveredInRange = inRange
        )
    }

    /** 某类别条数：验收逐条核对六种兜底是否都被命中。 */
    fun countKind(results: List<BlankResult>, kind: BlankKind): Int {
        return results.count { it.kind == kind }
    }

    /**
     * 六种兜底类别是否全部出现过。
     * 用于兜底覆盖度自检：任一类别缺失说明该分支没有被样本走到。
     */
    fun allKindsCovered(results: List<BlankResult>): Boolean {
        return BlankKind.entries.filter { it != BlankKind.NORMAL }
            .all { kind -> results.any { it.kind == kind } }
    }

    /**
     * 结果表是否存在空引用：本包类型上不可能为 null，
     * 这里以“每条字段均非空”作语义复核，配合空表兜底。
     */
    fun noNullFields(results: List<BlankResult>): Boolean {
        return results.all {
            it.kind.label.isNotEmpty() && it.note.isNotEmpty()
        }
    }

    /**
     * 兜底结果幂等性：同一入参连续解析两次，类别与回落值必须一致。
     * 判定逻辑无随机态、无时序依赖，重复调用应得到同一对象口径。
     */
    fun idempotent(input: Triple<Double, Double, Int>): Boolean {
        val first = host.resolve(input.first, input.second, input.third)
        val second = host.resolve(input.first, input.second, input.third)
        return first.kind == second.kind &&
            first.recoveredDiameter == second.recoveredDiameter &&
            first.recoveredHeight == second.recoveredHeight &&
            first.recoveredFaces == second.recoveredFaces
    }

    /** 严重度分布：正常 / 可恢复 / 严重异常各多少条。 */
    fun severityDistribution(results: List<BlankResult>): Map<BlankSeverity, Int> {
        return results.groupingBy { host.severityOf(it.kind) }.eachCount()
    }

    /** 严重异常条数：NaN、空筐等数值本身不可用的条目。 */
    fun severeCount(results: List<BlankResult>): Int {
        return results.count { host.severityOf(it.kind) == BlankSeverity.SEVERE }
    }

    /**
     * 审计合格率：回落值全部落在标定区间的条目占比。
     * 分母先判零；合格率为 1 表示兜底对象没有带出越界值。
     */
    fun auditPassRatio(results: List<BlankResult>): Double {
        if (results.isEmpty()) {
            return 0.0
        }
        val passed = results.count { host.recoveredInRange(it) }
        return passed.toDouble() / results.size
    }

    /** 审计表是否全部通过：每条回落值都在区间内。 */
    fun auditAllPass(results: List<BlankResult>): Boolean {
        return results.all { host.recoveredInRange(it) }
    }

    /**
     * 夹紧兜底与缺省兜底的类别是否一致：两种策略只改回落值，不改异常归属。
     * 用于复核策略切换不会把异常类别判串。
     */
    fun strategyKindConsistent(input: Triple<Double, Double, Int>): Boolean {
        val default = host.resolve(input.first, input.second, input.third)
        val clamped = host.clampRecover(input.first, input.second, input.third)
        return default.kind == clamped.kind
    }

    /** 严重异常占比：数值本身不可用条目 / 总条目，空表回落零。 */
    fun severeRatio(results: List<BlankResult>): Double {
        if (results.isEmpty()) {
            return 0.0
        }
        return severeCount(results).toDouble() / results.size
    }

    /** 可夹紧恢复条数：尺寸类偏差条目，可压到边界继续推算。 */
    fun clampableCount(results: List<BlankResult>): Int {
        return results.count { it.kind in CLAMPABLE_KINDS }
    }

    /** 策略分布：缺省回落与夹紧边界各多少条。 */
    fun strategyDistribution(results: List<BlankResult>): Map<BlankStrategy, Int> {
        return results.groupingBy { host.strategyFor(it.kind) }.eachCount()
    }

    /** 某类别是否全部经过兜底：正常态不应标兜底，异常态必须兜底。 */
    fun fallbackMatchesKind(results: List<BlankResult>, kind: BlankKind): Boolean {
        return results.filter { it.kind == kind }.all { it.fallback == (kind != BlankKind.NORMAL) }
    }

    /** 样本里出现过的类别：按编号升序返回，便于覆盖度对照。 */
    fun kindsPresent(results: List<BlankResult>): List<BlankKind> {
        return results.map { it.kind }.distinct().sortedBy { it.code }
    }

    /** 缺省策略条数：取常规六面小灯筐缺省值的条目数。 */
    fun defaultStrategyCount(results: List<BlankResult>): Int {
        return results.count { host.usesDefaultValues(it) }
    }

    /** 可恢复条目是否都落在区间内：夹紧/缺省恢复后的二次复核。 */
    fun recoverablesInRange(results: List<BlankResult>): Boolean {
        return results.filter { host.severityOf(it.kind) != BlankSeverity.SEVERE }
            .all { host.recoveredInRange(it) }
    }
}
