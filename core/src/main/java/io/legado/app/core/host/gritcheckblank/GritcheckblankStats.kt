package io.legado.app.core.host.gritcheckblank

/** 兜底结果汇总：按模式分桶、算回填率，并给出待复核清单，空列表回零值。 */
class GritcheckblankStats {

    /** 摘要：modeCounts 按枚举固定建键；recoveredRate 为已回填批次占比。 */
    data class BlankSummary(
        val totalCount: Int,
        val modeCounts: Map<BlankMode, Int>,
        val recoveredCount: Int,
        val recoveredRate: Double,
        val reviewCount: Int,
        val normalCount: Int
    )

    /** 汇总入口：正常批次计入 normalCount，兜底批次全部进入待复核清单口径。 */
    fun summarize(outcomes: List<BlankOutcome>): BlankSummary {
        val modeCounts = BlankMode.values().associateWith { mode ->
            outcomes.count { it.mode == mode }
        }
        val recovered = outcomes.count { it.recovered }
        val review = outcomes.count { it.mode != BlankMode.NORMAL }
        val normal = outcomes.count { it.mode == BlankMode.NORMAL }
        return BlankSummary(
            totalCount = outcomes.size,
            modeCounts = modeCounts,
            recoveredCount = recovered,
            recoveredRate = if (outcomes.isEmpty()) 0.0 else recovered.toDouble() / outcomes.size,
            reviewCount = review,
            normalCount = normal
        )
    }

    /** 待复核清单：非正常态批次原样回传，供台账逐条回溯录入源。 */
    fun reviewList(outcomes: List<BlankOutcome>): List<BlankOutcome> {
        return outcomes.filter { it.mode != BlankMode.NORMAL }
    }

    /**
     * 安全量校验：回填结果的三个几何量必须为有限正数。
     * 作为兜底契约的自检口径，任一项 NaN/非正即判该条不安全，返回条数。
     */
    fun unsafeCount(outcomes: List<BlankOutcome>): Int {
        return outcomes.count { outcome ->
            !isPositiveFinite(outcome.safeLength) ||
                !isPositiveFinite(outcome.safeWidth) ||
                !isPositiveFinite(outcome.safeDiameter)
        }
    }

    /** 单字段体检分桶：按 FieldStatus 固定建键，缺项记 0，供录入口提示各类问题占比。 */
    fun diagnoseCounts(diagnoses: List<FieldDiagnosis>): Map<FieldStatus, Int> {
        return FieldStatus.values().associateWith { status ->
            diagnoses.count { it.status == status }
        }
    }

    /**
     * 分模式回填率：各兜底模式下 recovered 占该模式批次数的比例。
     * NORMAL 模式不回填，记 0；某模式无批次时记 0，避免除零。
     */
    fun recoveryByMode(outcomes: List<BlankOutcome>): Map<BlankMode, Double> {
        return BlankMode.values().associateWith { mode ->
            val group = outcomes.filter { it.mode == mode }
            if (group.isEmpty()) 0.0 else group.count { it.recovered }.toDouble() / group.size
        }
    }

    /** 待复核率：非正常态批次占比，空列表记 0。 */
    fun reviewRate(outcomes: List<BlankOutcome>): Double {
        if (outcomes.isEmpty()) return 0.0
        return reviewList(outcomes).size.toDouble() / outcomes.size
    }

    /**
     * 默认值回填条数：三项安全量都等于中型槽默认值的结果数。
     * 用于区分"整槽换默认"与"只钳制单项边界"两类兜底，空列表记 0。
     */
    fun defaultFallbackCount(outcomes: List<BlankOutcome>): Int {
        return outcomes.count {
            it.safeLength == BlankLimits.DEFAULT_LENGTH_CM &&
                it.safeWidth == BlankLimits.DEFAULT_WIDTH_CM &&
                it.safeDiameter == BlankLimits.DEFAULT_DIAMETER_CM
        }
    }

    /** 字段问题率：非 OK 体检字段占全部体检字段的比例，空列表记 0。 */
    fun problemFieldRate(diagnoses: List<FieldDiagnosis>): Double {
        if (diagnoses.isEmpty()) return 0.0
        val problems = diagnoses.count { it.status != FieldStatus.OK }
        return problems.toDouble() / diagnoses.size
    }

    /** 正常批次率：NORMAL 态占比，空列表记 0；与 reviewRate 互补，二者之和为 1。 */
    fun normalRate(outcomes: List<BlankOutcome>): Double {
        if (outcomes.isEmpty()) return 0.0
        return outcomes.count { it.mode == BlankMode.NORMAL }.toDouble() / outcomes.size
    }

    /** 单值判定：有限且大于 0 才算安全几何量，零与负值同样不允许进入下游。 */
    private fun isPositiveFinite(value: Double): Boolean {
        return value.isFinite() && value > 0.0
    }
}
