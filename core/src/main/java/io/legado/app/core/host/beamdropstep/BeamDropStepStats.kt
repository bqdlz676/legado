// W1071 戥子制秤工艺注记 · 校星分阶统计
// 职责：汇总工序分布、档级分布、边界命中数、必做项与复校通过数；空批回零，不产 NaN。
package io.legado.app.core.host.beamdropstep

// 分阶汇总结果：分布用 LinkedHashMap 保工序/档级顺序，便于台账逐档对照。
data class BeamDropStepSummary(
    val total: Int,                          // 入注总条数
    val valid: Int,                          // 错误码为 OK 的条数
    val invalid: Int,                        // 非法条数
    val stageTally: Map<Int, Int>,           // 工序序号 → 条数
    val tierTally: Map<Int, Int>,            // 档级码 → 条数
    val boundaryHits: Int,                    // 命中边界值条数
    val requiredItems: Int,                   // 必做项总数（按清单展开）
    val deviationPassed: Int,                 // 复校通过条数（外部灌入）
    val validRate: Double                     // 有效率 0–1，空批记 0
)

class BeamDropStepStats {

    /**
     * 汇总入口：合法条进工序/档级双分布，非法条只计总数与有效率；
     * 为什么双分布分开：工序回答“做到哪一步”，档级回答“刻多细”，两轴不能合并。
     */
    fun summarize(models: List<BeamDropStepModel>): BeamDropStepSummary {
        val total = models.size
        val stageTally = LinkedHashMap<Int, Int>()
        val tierTally = LinkedHashMap<Int, Int>()
        var valid = 0
        var boundaryHits = 0
        var requiredItems = 0
        val host = BeamDropStepHost()

        for (m in models) {
            if (m.errorCode == BeamDropCode.OK) {
                valid += 1
                // 工序计数：已存在加一，否则落 1。
                stageTally[m.stepIndex] = (stageTally[m.stepIndex] ?: 0) + 1
                // 档级计数：同上。
                tierTally[m.tierCode] = (tierTally[m.tierCode] ?: 0) + 1
                if (m.boundaryHit) {
                    boundaryHits += 1
                }
                // 必做项展开：按当前工序清单数 required 条目。
                for (item in host.checklist(m.stepIndex)) {
                    if (item.required) {
                        requiredItems += 1
                    }
                }
            }
        }

        // 有效率：总条数为零时记零，不做除零。
        val validRate = if (total > 0) valid.toDouble() / total else 0.0

        return BeamDropStepSummary(
            total = total,
            valid = valid,
            invalid = total - valid,
            stageTally = stageTally,
            tierTally = tierTally,
            boundaryHits = boundaryHits,
            requiredItems = requiredItems,
            deviationPassed = 0,
            validRate = validRate
        )
    }

    /**
     * 复校通过汇总：把一批偏差记录的通过数灌入；
     * 为什么单列：偏差在复校工序才产生，不与落阶模型混算。
     */
    fun tallyDeviations(deviations: List<BeamDeviation>): Int {
        var passed = 0
        for (d in deviations) {
            if (d.passed) {
                passed += 1
            }
        }
        return passed
    }

    /** 边界命中占比：供工艺复盘看临界值扎堆程度；空批记零，分母为有效条数避免把非法件摊入。 */
    fun boundaryHitRate(stats: BeamDropStepSummary): Double {
        return if (stats.valid > 0) stats.boundaryHits.toDouble() / stats.valid else 0.0
    }

    /** 工序名查询：未知序号记兜底文案，不抛异常，保证界面拿不到空指针。 */
    fun stageNameOf(stepIndex: Int): String {
        return BeamDropStage.NAMES[stepIndex] ?: "未知工序"
    }

    /**
     * 工序完成度：必做项已完成条数 / 必做项总数；
     * 适用条件：completed 由现场记录灌入，本处只做比例折算，分母为零记零。
     */
    fun completion(requiredTotal: Int, completed: Int): Double {
        if (requiredTotal <= 0) {
            return 0.0
        }
        val done = completed.coerceIn(0, requiredTotal)
        return done.toDouble() / requiredTotal
    }
}
