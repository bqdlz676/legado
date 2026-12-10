package io.legado.app.core.host.milestonestep

/**
 * 驿铺阶次判定宿主：把两亭之间的里距归入十里至五十里五档。
 * 归属口径：每档上界含、下界不含；零头里数（如 3.5 里、17 里）不另设半阶，
 * 就近归入上界所含档；超过五十里的间距写死归五十里档并标注超长，不新开第六阶。
 */
class MilestoneStepHost {

    /** 落阶主入口：先剔非数值，再剔非正，最后按上界顺序归属。 */
    fun assign(distanceLi: Double): MilestoneStepModel {
        // 非数值最先拦：NaN 与无穷做大小比较会得到错误归属，必须前置
        if (isNonNumeric(distanceLi)) {
            return MilestoneStepModel.invalid(
                distanceLi,
                MilestoneStepModel.ERROR_NUMERIC,
                "距离含 NaN 或无穷，无法落阶"
            )
        }
        // 非正距离说明位置记录有误：零里是同点，负里方向颠倒，均不设阶
        if (distanceLi <= 0.0) {
            return MilestoneStepModel.invalid(
                distanceLi,
                MilestoneStepModel.ERROR_NON_POSITIVE,
                "距离非正：应大于 0 里"
            )
        }
        // 逐档比较上界：枚举按十里到五十里升序，首次命中即归属，保证上界含
        val tier = tierFor(distanceLi)
        return if (tier != null) {
            // 未超长：距离落在五十里上界以内，正常落阶
            MilestoneStepModel(
                distanceLi = distanceLi,
                tier = tier,
                tierIndex = tier.index,
                overExtended = false,
                errorCode = MilestoneStepModel.ERROR_OK,
                message = "归${tier.label}档"
            )
        } else {
            // 超长写死归属：古驿铺只设五阶，超出五十里仍记五十里档并标 overExtended，
            // 适用条件：超长里程只做标注不扩张阶表，避免个别长距离撑出第六档污染统计
            MilestoneStepModel(
                distanceLi = distanceLi,
                tier = MilestoneStepTier.FIFTY,
                tierIndex = MilestoneStepTier.FIFTY.index,
                overExtended = true,
                errorCode = MilestoneStepModel.ERROR_OK,
                message = "超五十里，按五十里档标注"
            )
        }
    }

    /** 纯阶次查找：供测试与统计直引，非法距离返回空。 */
    fun tierFor(distanceLi: Double): MilestoneStepTier? {
        if (isNonNumeric(distanceLi) || distanceLi <= 0.0) return null
        for (tier in MilestoneStepTier.values()) {
            if (distanceLi <= tier.upperLi) return tier
        }
        return null
    }

    /** 数值无效判定：NaN 与正负无穷均不可比较。 */
    fun isNonNumeric(value: Double): Boolean = value.isNaN() || value.isInfinite()

    /** 导出五阶边界表：按十里到五十里升序，供地图刻度与表头对齐。 */
    fun boundaries(): List<Double> = MilestoneStepModel.BOUNDARIES

    /** 是否恰为阶界：用于识别标准铺距记录，零头里数不算标准界。 */
    fun isStandardBoundary(distanceLi: Double): Boolean {
        if (isNonNumeric(distanceLi)) return false
        return MilestoneStepModel.BOUNDARIES.any { kotlin.math.abs(it - distanceLi) < 1e-9 }
    }

    /** 阶次描述串：有效注记报档名与序号，超长追加标注，非法报错误码。 */
    fun describe(model: MilestoneStepModel): String = when {
        !model.isValid() -> "无效（码 ${model.errorCode}）：${model.message}"
        model.overExtended -> "${model.tier?.label}档（超长 ${model.distanceLi} 里）"
        else -> "${model.tier?.label}档 · 间距 ${model.distanceLi} 里"
    }

    /** 阶间距档位名称表：按序号 1 至 5 返回档名，供统计列对齐。 */
    fun tierLabels(): List<String> = MilestoneStepTier.values().map { it.label }

    /** 阶次枚举表：按十里到五十里升序导出，供刻度与归档顺序对齐。 */
    fun tiers(): List<MilestoneStepTier> = MilestoneStepTier.values().toList()

    /** 按序号取档名：序号越界返回空串，避免上层再判空。 */
    fun labelOf(index: Int): String = tiers().firstOrNull { it.index == index }?.label ?: ""

    /** 两阶先后比较：序号小者靠前，供排序与档位对照直引。 */
    fun compareTiers(a: MilestoneStepTier, b: MilestoneStepTier): Int = a.index - b.index

    /** 最近阶界：返回与距离差值最小的上界；非数值返回 -1.0 占位。 */
    fun nearestBoundary(distanceLi: Double): Double {
        if (isNonNumeric(distanceLi)) return -1.0
        return MilestoneStepModel.BOUNDARIES.minByOrNull { kotlin.math.abs(it - distanceLi) }
            ?: MilestoneStepModel.BOUNDARIES.last()
    }

    /** 是否标准可落阶：距离为正且不超五十里上界，超长单列标注不算标准。 */
    fun isWithinStandard(distanceLi: Double): Boolean {
        if (isNonNumeric(distanceLi) || distanceLi <= 0.0) return false
        return distanceLi <= MilestoneStepModel.BOUNDARIES.last()
    }

    /** 零头里注记：距上界不足一里提示为零头，满整界提示为标准铺距。 */
    fun halfLiNote(distanceLi: Double): String {
        if (isNonNumeric(distanceLi) || distanceLi <= 0.0) return "距离不可用"
        val boundary = nearestBoundary(distanceLi)
        val residual = kotlin.math.abs(boundary - distanceLi)
        return if (residual < 1.0) "近阶界" else "零头里数，就近归档"
    }

    /** 档位区间写法：返回如 (10,20] 的可读区间，供地图图例展示。 */
    fun intervalLabel(tier: MilestoneStepTier): String {
        val lower = if (tier.index == 1) 0.0 else MilestoneStepModel.BOUNDARIES[tier.index - 2]
        return "($lower, ${tier.upperLi}]"
    }

    /** 单模型问题清单：有效返空表，非法按错误码给一条可读原因。 */
    fun issuesOf(model: MilestoneStepModel): List<String> = when (model.errorCode) {
        MilestoneStepModel.ERROR_OK -> emptyList()
        MilestoneStepModel.ERROR_NON_POSITIVE -> listOf("距离非正")
        else -> listOf("距离数值无效")
    }

    /** 批量落阶：逐条调用 assign，非法距离也落成占位模型，不在批处理中断。 */
    fun batchAssign(distances: List<Double>): List<MilestoneStepModel> =
        distances.map { assign(it) }

    /** 批量标准条数：落在标准五阶以内的样本数，供汇总侧直引。 */
    fun standardCount(models: List<MilestoneStepModel>): Int =
        models.count { it.isValid() && !it.overExtended }

    /** 有效距离升序列表：非法样本剔除，供极差与位次计算直引。 */
    fun sortedValidDistances(models: List<MilestoneStepModel>): List<Double> =
        models.filter { it.isValid() }.map { it.distanceLi }.sorted()

    /** 最大有效间距；无有效样本记 0.0。 */
    fun maxDistance(models: List<MilestoneStepModel>): Double =
        sortedValidDistances(models).lastOrNull() ?: 0.0

    /** 最小有效间距；无有效样本记 0.0。 */
    fun minDistance(models: List<MilestoneStepModel>): Double =
        sortedValidDistances(models).firstOrNull() ?: 0.0

    /** 是否恰落阶界：与某条上界差值在容差内即视为标准铺距记录。 */
    fun isBoundaryExact(distanceLi: Double): Boolean {
        if (isNonNumeric(distanceLi)) return false
        return MilestoneStepModel.BOUNDARIES.any {
            kotlin.math.abs(it - distanceLi) < BOUNDARY_TOLERANCE
        }
    }

    /** 上一阶次：当前档序号减一，十里档返回空。 */
    fun previousTier(model: MilestoneStepModel): MilestoneStepTier? {
        if (!model.isValid()) return null
        val prevIndex = model.tierIndex - 1
        return tiers().firstOrNull { it.index == prevIndex }
    }

    /** 下一阶次：当前档序号加一，五十里档返回空。 */
    fun nextTier(model: MilestoneStepModel): MilestoneStepTier? {
        if (!model.isValid()) return null
        val nextIndex = model.tierIndex + 1
        return tiers().firstOrNull { it.index == nextIndex }
    }

    /** 批量描述：拼成一行阶次分布，供路线概览卡片直接展示。 */
    fun describeBatch(models: List<MilestoneStepModel>): String {
        val valid = models.count { it.isValid() }
        val invalid = models.size - valid
        return "有效 $valid · 非法 $invalid · 主导档 ${dominantLabel(models)}"
    }

    /** 主导档名：复用汇总口径取条数最多的档，无有效样本记空串。 */
    private fun dominantLabel(models: List<MilestoneStepModel>): String {
        val stats = MilestoneStepStats.summarize(models)
        return labelOf(stats.dominantTierIndex)
    }

    companion object {
        // 阶界判定容差（里）：浮点距离与整界之差在此范围内视为恰落阶界
        const val BOUNDARY_TOLERANCE: Double = 1e-9
    }
}
