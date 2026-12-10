package io.legado.app.core.host.winnowingstep

/**
 * 脱粒净度落阶 Host：把单个净度百分数归入五阶之一。
 * 落阶规则纯函数化，同值同阶；非标准净度不抛异常，按写死的兜底归属返回确定结果。
 */
class WinnowingStepHost {

    /**
     * 标准区间落阶：按枚举边界自上而下比较。
     * 为什么左闭右开：边界值本身归属高阶（如 85.0 归入筛净），避免两个阶争同一个边界点。
     * 适用条件：净度落在 [0, 100] 的标准测量区间；区间外走下面的兜底分支。
     */
    private fun standardGrade(purity: Double): StepGrade {
        return when {
            purity < StepGrade.ROUGH.high -> StepGrade.ROUGH
            purity < StepGrade.COARSE.high -> StepGrade.COARSE
            purity < StepGrade.FINE.high -> StepGrade.FINE
            purity < StepGrade.CLEAN.high -> StepGrade.CLEAN
            else -> StepGrade.PREMIUM
        }
    }

    /** 落阶主入口：先判非标准归属，再走标准区间；note 说明本次归属理由。 */
    fun assign(purityPct: Double, source: String = ""): StepResult {
        return when {
            purityPct.isNaN() -> StepResult(
                grade = StepGrade.ROUGH,
                purityPct = purityPct,
                lowBound = StepGrade.ROUGH.low,
                highBound = StepGrade.ROUGH.high,
                note = "净度缺失（NaN），按最粗阶毛谷兜底，需返工复检；来源 $source"
            )

            purityPct > StepThreshold.PURITY_MAX -> StepResult(
                grade = StepGrade.PREMIUM,
                purityPct = purityPct,
                lowBound = StepGrade.PREMIUM.low,
                highBound = StepGrade.PREMIUM.high,
                note = "净度超 100 属测量异常，计算口径暂归精选，不代表品质拔高；来源 $source"
            )

            purityPct < 0.0 -> StepResult(
                grade = StepGrade.ROUGH,
                purityPct = purityPct,
                lowBound = StepGrade.ROUGH.low,
                highBound = StepGrade.ROUGH.high,
                note = "净度为负属无效测量，按毛谷归属；来源 $source"
            )

            else -> {
                val grade = standardGrade(purityPct)
                StepResult(
                    grade = grade,
                    purityPct = purityPct,
                    lowBound = grade.low,
                    highBound = grade.high,
                    note = "标准区间归属；来源 $source"
                )
            }
        }
    }

    /** 样本批量落阶：逐条独立归属，单条非标准不影响其余样本。 */
    fun assignAll(samples: List<PuritySample>): List<StepResult> {
        return samples.map { assign(it.purityPct, it.source) }
    }

    /** 阶边界查询：供外层在界面上标注刻度，边界与枚举保持同一出处，不另写一份。 */
    fun boundaryOf(grade: StepGrade): Pair<Double, Double> {
        return grade.low to grade.high
    }

    /** 阶序索引：从粗到细 0 到 4，便于计算相邻阶跃迁；枚举顺序即粗细顺序。 */
    fun orderIndex(grade: StepGrade): Int {
        return StepGrade.values().indexOf(grade)
    }

    /** 相邻阶判定：两阶索引差为 1 记为相邻，跨两阶及以上记为跳阶。 */
    fun isAdjacent(a: StepGrade, b: StepGrade): Boolean {
        return kotlin.math.abs(orderIndex(a) - orderIndex(b)) == 1
    }

    /** 阶名反查：按 code 取枚举，查不到返回毛谷，保证外部字符串接入不崩。 */
    fun gradeOfCode(code: String): StepGrade {
        return StepGrade.values().firstOrNull { it.code == code } ?: StepGrade.ROUGH
    }

    /** 边界表：从粗到细输出阶与左右边界，界面刻度与枚举共用同一份数据。 */
    fun boundaryTable(): List<Pair<StepGrade, Pair<Double, Double>>> {
        return StepGrade.values().map { it to boundaryOf(it) }
    }

    /** 标准区间判定：有限且落在 [0,100] 才算标准测量；区间外走兜底归属。 */
    fun isStandard(purityPct: Double): Boolean {
        return !purityPct.isNaN() && !purityPct.isInfinite() &&
            purityPct >= 0.0 && purityPct <= StepThreshold.PURITY_MAX
    }

    /** 非标准原因：按缺失、超上界、负下界三类给出键值，供筛表与日志分组。 */
    fun invalidReason(purityPct: Double): String {
        return when {
            purityPct.isNaN() -> "missing"
            purityPct > StepThreshold.PURITY_MAX -> "over_100"
            purityPct < 0.0 -> "negative"
            else -> "standard"
        }
    }

    /**
     * 阶间跃迁：序差为目标索引减来源索引，正值升阶、负值降阶；
     * 相邻判定复用 isAdjacent，避免两处各写一份距离口径。
     */
    fun transitionBetween(from: StepGrade, to: StepGrade): StepTransition {
        val delta = orderIndex(to) - orderIndex(from)
        return StepTransition(
            from = from,
            to = to,
            orderDelta = delta,
            adjacent = kotlin.math.abs(delta) == 1
        )
    }

    /** 阶序差：带符号的整数差，外部按正负判断升阶降阶。 */
    fun orderDelta(from: StepGrade, to: StepGrade): Int {
        return orderIndex(to) - orderIndex(from)
    }

    /** 阶标签直取：枚举 label 为唯一出处，不在 Host 再拼中文。 */
    fun labelOf(grade: StepGrade): String {
        return grade.label
    }

    /** 边界归属自检：给定净度是否落在声明阶的区间内，供测试与对账交叉验证。 */
    fun belongsTo(grade: StepGrade, purityPct: Double): Boolean {
        return purityPct >= grade.low && purityPct < grade.high
    }

    /** 批次最粗阶：一批样本中归属最低的阶；批次成色由最差样本决定，避免被高值掩盖。 */
    fun batchLowestGrade(samples: List<PuritySample>): StepGrade? {
        if (samples.isEmpty()) return null
        return assignAll(samples).minByOrNull { orderIndex(it.grade) }?.grade
    }

    /** 阶边界中点：相邻两阶阈值的中点，供刻度标注落在阶间空隙而不是压在边界上。 */
    fun boundaryMidpoints(): List<Pair<StepGrade, Double>> {
        return StepGrade.values().map { grade ->
            val mid = if (grade.low.isInfinite() || grade.high.isInfinite()) {
                grade.high.coerceAtMost(StepThreshold.PURITY_MAX)
            } else {
                (grade.low + grade.high) / 2.0
            }
            grade to mid
        }
    }

    /** 阶码列表：按枚举顺序输出 code，供下拉选项与外部协议对齐。 */
    fun gradeCodes(): List<String> {
        return StepGrade.values().map { it.code }
    }
}
