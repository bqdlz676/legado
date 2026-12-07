package io.legado.app.core.host.whetstoneform

/**
 * 磨石形制汇总统计（whetstoneform）。
 * 为什么单独成层：Host 负责单件评定，Stats 负责一批结果的横向对照，
 * 汇总时只认 errorCode 为 OK 的结果进均值，错误件单独计数不摊薄均值。
 */
object WhetstoneformStats {

    // 统计一批评定结果；空列表返回全零快照，不抛异常、不返回 null。
    fun summarize(results: List<FormResult>): FormSummary {
        // 全量件数：含错误件，用于核算登记合格率。
        val total = results.size
        // 合法件：错误码为 OK 才参与面积、寿命、水量的均值与合计。
        val valid = results.filter { it.errorCode == FORM_ERR_OK }
        val validCount = valid.size
        val errorCount = total - validCount

        // 合法件为零时均值记 0，避免空集合除法；寿命合计同样回落到 0。
        val averageArea = if (validCount == 0) 0.0 else
            valid.map { it.areaMm2 }.average()
        val totalLifespan = valid.sumOf { it.lifespanGrinds }
        val averageWater = if (validCount == 0) 0.0 else
            valid.map { it.waterNeedMl }.average()

        return FormSummary(
            total = total,
            validCount = validCount,
            errorCount = errorCount,
            averageAreaMm2 = averageArea,
            totalLifespanGrinds = totalLifespan,
            averageWaterMl = averageWater
        )
    }

    // 合法件计数：供上层看板只画可用磨石数量。
    fun validCount(results: List<FormResult>): Int =
        results.count { it.errorCode == FORM_ERR_OK }

    // 错误件计数：按错误码分组前的总量；分组明细由上层按需再取。
    fun errorCount(results: List<FormResult>): Int =
        results.count { it.errorCode != FORM_ERR_OK }

    // 合格率：合法件 / 全量件；全量为零时记 0，不做除零。
    fun passRate(results: List<FormResult>): Double {
        if (results.isEmpty()) return 0.0
        return validCount(results).toDouble() / results.size
    }

    // 按预计寿命降序取前 k 件；k 小于等于 0 时返回空表，不越界。
    fun topByLifespan(results: List<FormResult>, k: Int): List<FormResult> {
        if (k <= 0) return emptyList()
        // 只把合法件纳入排序，错误件寿命为 0，混进来会污染榜单尾部。
        return results.filter { it.errorCode == FORM_ERR_OK }
            .sortedByDescending { it.lifespanGrinds }
            .take(k)
    }

    // 两块磨石对照：以寿命为主键，寿命相同再比面积；
    // 返回正序比较值，供 Collections 排序与测试断言复用。
    fun compareByCapacity(a: FormResult, b: FormResult): Int {
        // 寿命差优先：寿命长的排前面，故取 b 减 a。
        val byLifespan = b.lifespanGrinds.compareTo(a.lifespanGrinds)
        // 寿命并列时面积大的优先，磨面宽的单次磨削覆盖更稳。
        return if (byLifespan != 0) byLifespan else b.areaMm2.compareTo(a.areaMm2)
    }

    // 平均需水量：单件统计入口，空列表回 0。
    fun averageWater(results: List<FormResult>): Double {
        val valid = results.filter { it.errorCode == FORM_ERR_OK }
        if (valid.isEmpty()) return 0.0
        return valid.map { it.waterNeedMl }.average()
    }

    // 面积离散度（最大减最小）：用于判断一批磨石规格是否齐整；
    // 单件或空表记 0，不抛异常。
    fun areaSpread(results: List<FormResult>): Double {
        val valid = results.filter { it.errorCode == FORM_ERR_OK }
        if (valid.size <= 1) return 0.0
        return valid.maxOf { it.areaMm2 } - valid.minOf { it.areaMm2 }
    }

    // 总寿命换算成整块批次可支撑的磨次上限：直接累加单件寿命，
    // 适用条件：磨石并行轮换使用；若单件连续磨穿口径另算，不在本包。
    fun totalLifespanGrinds(results: List<FormResult>): Long =
        results.filter { it.errorCode == FORM_ERR_OK }
            .sumOf { it.lifespanGrinds }

    // 平均寿命：合法件寿命均值；空表回 0，单位次。
    fun averageLifespan(results: List<FormResult>): Double {
        val valid = results.filter { it.errorCode == FORM_ERR_OK }
        if (valid.isEmpty()) return 0.0
        return valid.map { it.lifespanGrinds }.average()
    }

    // 总需水量：合法件水量累加，供批次备水估算。
    fun totalWater(results: List<FormResult>): Double =
        results.filter { it.errorCode == FORM_ERR_OK }
            .sumOf { it.waterNeedMl }

    // 尺寸档分布：按面积分级计数，错误件不计入任何一档。
    fun areaGradeCounts(results: List<FormResult>): Map<FormSizeGrade, Int> {
        val base = FormSizeGrade.entries.associateWith { 0 }.toMutableMap()
        results.filter { it.errorCode == FORM_ERR_OK }.forEach { r ->
            val grade = WhetstoneformHost.gradeOf(r.areaMm2)
            base[grade] = (base[grade] ?: 0) + 1
        }
        return base
    }

    // 最厚磨石：合法件中厚度口径以面积近似，这里取寿命最长者代表耐久榜首；
    // 无合法件回 null，由上层判空，不造假结果。
    fun mostDurable(results: List<FormResult>): FormResult? =
        results.filter { it.errorCode == FORM_ERR_OK }
            .maxByOrNull { it.lifespanGrinds }

    // 面积升序序列：便于按磨面大小排批次领用顺序。
    fun byAreaAscending(results: List<FormResult>): List<FormResult> =
        results.filter { it.errorCode == FORM_ERR_OK }
            .sortedBy { it.areaMm2 }

    // 目数分组计数：按整百目数归组，观察批次粒度配置是否集中。
    fun gritBandCounts(results: List<FormInput>): Map<Int, Int> {
        val base = mutableMapOf<Int, Int>()
        results.forEach { input ->
            if (input.gritMesh.isFinite() && input.gritMesh >= FORM_GRIT_MIN) {
                val band = (input.gritMesh / 100.0).toInt() * 100
                base[band] = (base[band] ?: 0) + 1
            }
        }
        return base
    }

    // 批次备水建议：总水量加一成损耗余量，空表回 0。
    fun recommendedWaterStock(results: List<FormResult>): Double =
        totalWater(results) * 1.1
}
