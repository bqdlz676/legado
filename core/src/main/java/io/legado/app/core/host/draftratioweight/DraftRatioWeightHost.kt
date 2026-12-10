package io.legado.app.core.host.draftratioweight


/**
 * 双权重排序入口（Host 层）。
 *
 * 打分思路：出纱量按批内最大值归一化，断纱率按批内最大值归一化后取反作为避断分；
 * 两段加权求和得到综合分。每条结果再把总分拆成出纱段占比与断纱段占比，
 * 便于看出排序到底由产量驱动还是由避断驱动。
 */
class DraftRatioWeightHost {

    /**
     * 对一批纱批按指定方案全量排序。
     *
     * @param batches 原始纱批列表
     * @param scheme 权重方案，均衡或断纱优先
     * @return 按综合分降序排列的结果列表；非法批次不出现在结果中
     */
    fun rankAll(batches: List<YarnBatch>, scheme: Scheme): List<RankedBatch> {
        // 先过滤出合法批次：批号可溯源、出纱量非负有限、断纱率落在 [0,1]。
        val valid = batches.filter { isValid(it) }
        if (valid.isEmpty()) return emptyList()

        // 出纱量归一化基准：批内最大值。最大值为 0 时全部记 0，避免除零。
        val maxOutput = valid.maxOf { it.outputKg }
        val maxBreak = valid.maxOf { it.breakRate }

        val ranked = valid.map { batch ->
            val normOutput = if (maxOutput > 0.0) batch.outputKg / maxOutput else 0.0
            val normBreak = if (maxBreak > 0.0) batch.breakRate / maxBreak else 0.0
            // 避断分 = 1 - 归一化断纱率：断纱越低，避断分越接近 1。
            // 全批断纱率均为 0 时不单独拉满避断分，与零出纱一并记 0，避免零输入得分非零。
            val keepBreak = if (maxBreak > 0.0) 1.0 - normBreak else 0.0

            val rawOut = scheme.weightOutput * normOutput
            val rawBreak = scheme.weightBreak * keepBreak
            val score = rawOut + rawBreak

            // 贡献占比：两段原始得分各自除以总分；总分为 0 时两段都记 0，不除零。
            val outShare = if (score > 0.0) rawOut / score else 0.0
            val breakShare = if (score > 0.0) rawBreak / score else 0.0

            RankedBatch(
                batchId = batch.batchId,
                score = score,
                outShare = outShare,
                breakShare = breakShare,
                rank = 0,
                scheme = scheme
            )
        }

        // 排序先按得分降序；得分相同时按批号升序，保证同批数据每次顺序稳定可复验。
        val sorted = ranked.sortedWith(compareByDescending<RankedBatch> { it.score }.thenBy { it.batchId })
        return sorted.mapIndexed { index, item -> item.copy(rank = index + 1) }
    }

    /**
     * 取排序后的前 K 条；K 小于等于 0 时返回空表，K 超过有效批数时返回全量。
     * 复用 rankAll 结果切片，不再二次打分，保证 TopK 与全量排序口径一致。
     */
    fun topK(batches: List<YarnBatch>, k: Int, scheme: Scheme): List<RankedBatch> {
        if (k <= 0) return emptyList()
        return rankAll(batches, scheme).take(k)
    }

    /**
     * 校验单条批次是否可参与排序。
     * 拆成独立函数：Host 排序与 Stats 盘点复用同一套口径，避免两处放行标准漂移。
     */
    fun isValid(batch: YarnBatch): Boolean {
        if (batch.batchId.isBlank()) return false
        if (!batch.outputKg.isFinite() || batch.outputKg < 0.0) return false
        if (!batch.breakRate.isFinite() || batch.breakRate < 0.0 || batch.breakRate > 1.0) return false
        return true
    }

    /** 给无效批次归类原因码；码值与校验分支一一对应，供统计层按码归集剔除分布。 */
    fun rejectCode(batch: YarnBatch): String = when {
        batch.batchId.isBlank() -> RankConst.CODE_ID_BAD
        !batch.outputKg.isFinite() || batch.outputKg < 0.0 -> RankConst.CODE_OUTPUT_BAD
        else -> RankConst.CODE_BREAK_BAD
    }

    /**
     * 计算单批出纱归一化值。
     * 归一化基准由调用方按批内最大值传入，便于复算；基准为 0 时记 0，不除零。
     */
    fun normalizeOutput(outputKg: Double, maxOutput: Double): Double {
        if (maxOutput <= 0.0) return 0.0
        return outputKg / maxOutput
    }

    /**
     * 计算单批避断归一化值：1 减断纱率相对批内最大断纱率的比值。
     * 基准为 0 时全部记 1：断纱都为零，避断拉满。
     */
    fun normalizeKeepBreak(breakRate: Double, maxBreak: Double): Double {
        if (maxBreak <= 0.0) return 1.0
        return 1.0 - breakRate / maxBreak
    }

    /**
     * 把批次拆成合法清单与剔除原因分布。
     * 一次遍历完成两项，避免统计层再扫一遍；合法清单保持原入参顺序。
     */
    fun partition(batches: List<YarnBatch>): Pair<List<YarnBatch>, Map<String, Int>> {
        val valid = ArrayList<YarnBatch>()
        val breakdown = LinkedHashMap<String, Int>()
        for (batch in batches) {
            if (isValid(batch)) {
                valid.add(batch)
            } else {
                val code = rejectCode(batch)
                breakdown[code] = breakdown.getOrDefault(code, 0) + 1
            }
        }
        return valid to breakdown
    }

    /**
     * 两批得分对比，供外部排序复用。
     * 先比得分，得分持平再比批号，保证并列时顺序确定。
     */
    fun compareRank(a: RankedBatch, b: RankedBatch): Int {
        val byScore = b.score.compareTo(a.score)
        if (byScore != 0) return byScore
        return a.batchId.compareTo(b.batchId)
    }

    /**
     * 估算某批在指定方案下的两段得分明细。
     * 入参为归一化后的出纱值与避断值；返回出纱原始分与避断原始分，
     * 便于逐条复盘贡献来源，两段相加即综合分。
     */
    fun scoreParts(normOut: Double, keepBreak: Double, scheme: Scheme): Pair<Double, Double> {
        val rawOut = scheme.weightOutput * normOut
        val rawBreak = scheme.weightBreak * keepBreak
        return rawOut to rawBreak
    }

    /**
     * 逐批给出校验结果码序列。
     * 顺序与入参对齐：合法为 OK，非法为对应原因码，供统计层逐行对账。
     */
    fun validationCodes(batches: List<YarnBatch>): List<String> =
        batches.map { batch -> if (isValid(batch)) "OK" else rejectCode(batch) }

    /**
     * 批号可溯源性检查：批号去空白后不得为空。
     * 单独抽出便于录入前端复用同一套判空口径。
     */
    fun hasTraceableId(batch: YarnBatch): Boolean = batch.batchId.isNotBlank()

    /**
     * 断纱率区间检查：有限且落在 0 到 1 闭区间内。
     * 边界 0 与 1 均放行：零断纱最优，满断纱最差，仍可参与排序。
     */
    fun breakRateInRange(breakRate: Double): Boolean =
        breakRate.isFinite() && breakRate >= 0.0 && breakRate <= 1.0

    /**
     * 综合分直算助手：两段原始得分相加。
     * 与 rankAll 内打分口径一致，便于外部复算单批得分。
     */
    fun compositeScore(normOut: Double, keepBreak: Double, scheme: Scheme): Double =
        scheme.weightOutput * normOut + scheme.weightBreak * keepBreak

    /**
     * 出纱量非负检查：有限且不小于 0。
     * 抽出独立判定，录入端与排序端共用同一放行标准。
     */
    fun outputNonNegative(outputKg: Double): Boolean =
        outputKg.isFinite() && outputKg >= 0.0

    /**
     * 逐批合法性布尔序列。
     * 顺序与入参对齐，前端可据此批量标红非法批号。
     */
    fun isValidList(batches: List<YarnBatch>): List<Boolean> =
        batches.map { isValid(it) }

    /**
     * 单批批号与原始量的快照文本。
     * 用于日志与异常批注；不参与打分，只做留痕。
     */
    fun snapshot(batch: YarnBatch): String =
        "${batch.batchId}: 出纱 ${batch.outputKg}, 断纱 ${batch.breakRate}"
}
