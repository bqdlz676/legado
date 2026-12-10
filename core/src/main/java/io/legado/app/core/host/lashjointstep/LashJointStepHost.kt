package io.legado.app.core.host.lashjointstep

/**
 * 扎排分阶 Host（lashjointstep）。
 *
 * 职责：按竹径判定落入五道工序阶，给出阶序与工艺说明；非法入参返回确定兜底结果，不抛异常。
 */
object LashJointStepHost {

    /**
     * 竹径落阶判定。
     *
     * 区间口径（左闭右开，首段左闭）：
     *   d ≤ 2.0      → 选竹；2.0 < d ≤ 4.0 → 削节；
     *   4.0 < d ≤ 6.0 → 排铺；6.0 < d ≤ 8.0 → 扎捆；d > 8.0 → 下水。
     * 边界值归低阶，理由见 LashJointBoundary.OWNERSHIP。
     */
    fun classify(diameterCm: Double): LashJointStepResult {
        if (diameterCm.isNaN()) {
            return LashJointStepResult.invalid(LashJointStepResult.CODE_NAN, diameterCm, "竹径为 NaN，无法落阶")
        }
        if (!diameterCm.isFinite() || diameterCm < 0.0) {
            return LashJointStepResult.invalid(LashJointStepResult.CODE_INVALID, diameterCm, "竹径非有限数或为负，无法落阶")
        }
        val stage = when {
            diameterCm <= LashJointBoundary.B1 -> LashJointStage.SELECT
            diameterCm <= LashJointBoundary.B2 -> LashJointStage.SHAVE
            diameterCm <= LashJointBoundary.B3 -> LashJointStage.LAY
            diameterCm <= LashJointBoundary.B4 -> LashJointStage.BIND
            else -> LashJointStage.LAUNCH
        }
        return LashJointStepResult.valid(stage, diameterCm)
    }

    /**
     * 取下一道工序阶；已到下水阶返回 null，表示工序链走完。
     * 为什么用 null 而不是回环首阶：扎排是单向流水，回环会让排程重复计工。
     */
    fun nextStage(stage: LashJointStage): LashJointStage? =
        LashJointStage.byOrder(stage.order + 1)

    /** 边界归属规则文案，供注记与测试对照。 */
    fun ownershipText(): String = LashJointBoundary.OWNERSHIP

    /** 四道边界值列表的只读副本，避免外部改动内部常量顺序。 */
    fun boundaries(): List<Double> = LashJointBoundary.all()

    /**
     * 判断一根竹料是否还需继续走工序。
     * 口径：未到下水阶即为在制；非法结果（stageCode 0）按在制处理，退回选竹复检。
     */
    fun inProcess(result: LashJointStepResult): Boolean = result.stageCode < LashJointStage.LAUNCH.order

    /**
     * 各阶工艺要求表。
     * 区间与 classify 的落阶口径一致；工具与每根耗工为扎排经验值，
     * 选竹验料最省工，扎捆穿藤最费工，故 laborPerPole 沿工序递增。
     */
    fun requirement(stage: LashJointStage): StageRequirement = when (stage) {
        LashJointStage.SELECT -> StageRequirement(stage, 0.0, LashJointBoundary.B1, "卡尺与目视", 0.5)
        LashJointStage.SHAVE -> StageRequirement(stage, LashJointBoundary.B1, LashJointBoundary.B2, "削节刀", 1.0)
        LashJointStage.LAY -> StageRequirement(stage, LashJointBoundary.B2, LashJointBoundary.B3, "排料架", 1.2)
        LashJointStage.BIND -> StageRequirement(stage, LashJointBoundary.B3, LashJointBoundary.B4, "藤条与横档", 2.0)
        LashJointStage.LAUNCH -> StageRequirement(stage, LashJointBoundary.B4, Double.POSITIVE_INFINITY, "试水绳", 0.8)
    }

    /** 阶内竹径区间（下限, 上限）；供注记与测试对照边界归属。 */
    fun diameterBand(stage: LashJointStage): Pair<Double, Double> {
        val req = requirement(stage)
        return req.minCm to req.maxCm
    }

    /**
     * 估算某阶加工一批竹料的耗工（工分）。
     * 口径：根数 × 该阶每根耗工；根数非正时返回 0.0，不产生负工。
     */
    fun estimateLabor(stage: LashJointStage, poles: Int): Double {
        if (poles <= 0) return 0.0
        return requirement(stage).laborPerPole * poles
    }

    /** 批量落阶：逐条判定，保留原顺序；单条非法不影响其余条目。 */
    fun classifyBatch(diameters: List<Double>): List<LashJointStepResult> =
        diameters.map { classify(it) }

    /**
     * 校验工序序号序列是否单调不减。
     * 口径：扎排流水只能顺阶走，不允许回阶跳阶；出现下降即判非法。
     * 空序列与单元素序列视为合法。
     */
    fun isMonotonic(orders: List<Int>): Boolean {
        if (orders.size <= 1) return true
        for (i in 1 until orders.size) {
            if (orders[i] < orders[i - 1]) return false
        }
        return true
    }

    /** 找出压料最多的工序阶；空批返回 null。 */
    fun bottleneck(results: List<LashJointStepResult>): LashJointStage? {
        if (results.isEmpty()) return null
        val counts = HashMap<Int, Int>()
        for (result in results) {
            if (result.errorCode != LashJointStepResult.CODE_OK) continue
            counts[result.stageCode] = (counts[result.stageCode] ?: 0) + 1
        }
        val top = counts.maxByOrNull { it.value } ?: return null
        return LashJointStage.byOrder(top.key)
    }

    /** 按序号取阶名；序号越界返回“未分阶”。 */
    fun stageTitle(order: Int): String =
        LashJointStage.byOrder(order)?.title ?: "未分阶"

    /** 工序序号是否在五道阶范围内；非法结果的 0 号不在范围内。 */
    fun isValidStageOrder(order: Int): Boolean = LashJointStage.byOrder(order) != null

    /**
     * 各阶对应的上边界竹径（厘米）；下水阶无上界返回 null。
     * 口径与 classify 区间一致，供注记核对边界归属。
     */
    fun upperBoundary(stage: LashJointStage): Double? = when (stage) {
        LashJointStage.SELECT -> LashJointBoundary.B1
        LashJointStage.SHAVE -> LashJointBoundary.B2
        LashJointStage.LAY -> LashJointBoundary.B3
        LashJointStage.BIND -> LashJointBoundary.B4
        LashJointStage.LAUNCH -> null
    }

    /**
     * 找出最早还压着在制料的工序阶；全批下水或空批返回 null。
     * 口径：按工序序号从小到大扫，第一阶有在制料即为当前堵点。
     */
    fun unfinishedStage(results: List<LashJointStepResult>): LashJointStage? {
        for (stage in LashJointStage.values()) {
            val has = results.any { it.errorCode == LashJointStepResult.CODE_OK && it.stageCode == stage.order && inProcess(it) }
            if (has) return stage
        }
        return null
    }

    /** 整批耗工估算：逐条按所在阶每根耗工累计；非法结果不计工。 */
    fun batchLabor(results: List<LashJointStepResult>): Double {
        var total = 0.0
        for (result in results) {
            if (result.errorCode != LashJointStepResult.CODE_OK) continue
            val stage = LashJointStage.byOrder(result.stageCode) ?: continue
            total += estimateLabor(stage, 1)
        }
        return total
    }

    /** 五道工序阶的有序列表，供排程从头遍历。 */
    fun allStages(): List<LashJointStage> = LashJointStage.values().sortedBy { it.order }

    /** 各阶竹径区间（下限, 上限）有序列表，与落阶口径一一对应。 */
    fun stageBands(): List<Pair<String, Pair<Double, Double>>> =
        allStages().map { stage -> stage.title to diameterBand(stage) }

    /** 是否已到下水阶；非法结果按未到下水处理。 */
    fun isLaunched(result: LashJointStepResult): Boolean =
        result.errorCode == LashJointStepResult.CODE_OK && result.stageCode == LashJointStage.LAUNCH.order

    /** 耗工计量单位文案，与模型层常量对齐。 */
    fun laborUnit(): String = LABOR_UNIT

    /** 竹径边界道数：四道边界切五阶。 */
    fun boundaryCount(): Int = LashJointBoundary.all().size

    /** 各工序阶计数映射（阶序 → 根数）；非法结果不计入。 */
    fun stageCountMap(results: List<LashJointStepResult>): Map<Int, Int> {
        val counts = HashMap<Int, Int>()
        for (result in results) {
            if (result.errorCode != LashJointStepResult.CODE_OK) continue
            counts[result.stageCode] = (counts[result.stageCode] ?: 0) + 1
        }
        return counts
    }
}
