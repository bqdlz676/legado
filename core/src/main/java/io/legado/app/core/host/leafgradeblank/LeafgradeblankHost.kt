package io.legado.app.core.host.leafgradeblank

/**
 * 六种兜底判定宿主。
 * 铁律：任何输入都返回确定的 [LeafgradeblankRecord]，不返回 null、不抛异常；
 * 进入记录的量值一律先修复到合法区间，下游拿到即可挂账。
 */
class LeafgradeblankHost {

    /** 空茶焙工厂：投料记录整体缺失时使用，全字段置零并标明空焙。 */
    fun empty(): LeafgradeblankRecord = LeafgradeblankRecord(
        freshLeafWeightKg = 0.0,
        moistureRate = 0.0,
        leafThicknessCm = 0.0,
        fallbackCode = LeafgradeblankFallback.EMPTY_ROAST.code,
        fallbackLabel = LeafgradeblankFallback.EMPTY_ROAST.label,
        reason = "无投料记录，按空茶焙挂账",
        repairedWeightKg = 0.0,
        usable = false
    )

    /**
     * 主入口：识别六类兜底并返回修复后的记录。
     * 判定顺序：全 NaN → 负鲜叶重 → 零含水率 → 极巨超上限 → 极微低于下限 → 正常。
     * 顺序依据：先堵数据类型错误（NaN），再堵符号错误（负重），最后才是区间错误。
     */
    fun normalize(
        freshLeafWeightKg: Double,
        moistureRate: Double,
        leafThicknessCm: Double
    ): LeafgradeblankRecord {
        val code = classify(freshLeafWeightKg, moistureRate, leafThicknessCm)
        val fallback = LeafgradeblankFallback.byCode(code)

        if (fallback == LeafgradeblankFallback.NORMAL) {
            // 正常记录：原样保留，修复值即原鲜叶重，可直接挂账。
            return LeafgradeblankRecord(
                freshLeafWeightKg = freshLeafWeightKg,
                moistureRate = moistureRate,
                leafThicknessCm = leafThicknessCm,
                fallbackCode = fallback.code,
                fallbackLabel = fallback.label,
                reason = "正常投料",
                repairedWeightKg = freshLeafWeightKg,
                usable = true
            )
        }

        return repair(fallback, reasonFor(fallback), freshLeafWeightKg, moistureRate, leafThicknessCm)
    }

    /**
     * 纯分类出口：只判类别码，不修值。
     * 适用条件：录入侧先做分流提示，修复动作另走 [normalize]。
     */
    fun classify(weight: Double, moisture: Double, thickness: Double): Int {
        val allNan = weight.isNaN() && moisture.isNaN() && thickness.isNaN()
        if (allNan) return LeafgradeblankFallback.ALL_NAN.code
        if (weight.isFinite() && weight < 0.0) return LeafgradeblankFallback.NEGATIVE_WEIGHT.code
        if (moisture.isFinite() && moisture == LeafgradeblankConst.MOISTURE_MIN) {
            return LeafgradeblankFallback.ZERO_MOISTURE.code
        }
        if (isOverLimit(weight, moisture, thickness)) return LeafgradeblankFallback.OVER_LIMIT.code
        if (isBelowLimit(weight, moisture, thickness)) return LeafgradeblankFallback.BELOW_LIMIT.code
        return LeafgradeblankFallback.NORMAL.code
    }

    /** 批量归一入口：逐条兜底，任一条出错都不影响其余记录。 */
    fun normalizeAll(
        inputs: List<Triple<Double, Double, Double>>
    ): List<LeafgradeblankRecord> = inputs.map { (w, m, t) -> normalize(w, m, t) }

    /** 类别码反查标签；非法码回 NORMAL 标签。 */
    fun labelOf(code: Int): String = LeafgradeblankFallback.byCode(code).label

    /** NaN 替换默认值快照：供录入侧展示缺省补什么料。 */
    fun repairDefaults(): Triple<Double, Double, Double> = Triple(
        LeafgradeblankConst.DEFAULT_WEIGHT_KG,
        LeafgradeblankConst.DEFAULT_MOISTURE,
        LeafgradeblankConst.DEFAULT_THICKNESS_CM
    )

    /** 是否为正常投料记录；空焙与各类兜底均返回 false。 */
    fun isNormal(record: LeafgradeblankRecord): Boolean =
        record.fallbackCode == LeafgradeblankFallback.NORMAL.code

    /** 一批输入中各类兜底的计数表，供录入环节定位高发错误类型。 */
    fun fallbackCounts(inputs: List<Triple<Double, Double, Double>>): Map<Int, Int> =
        inputs.groupingBy { (w, m, t) -> classify(w, m, t) }.eachCount()

    /** 修复后是否可挂账：修复重有限、为正且在合法区间内。 */
    fun isUsable(record: LeafgradeblankRecord): Boolean {
        val w = record.repairedWeightKg
        return w.isFinite() &&
            w > LeafgradeblankConst.USABLE_WEIGHT_MIN_KG &&
            w <= LeafgradeblankConst.FRESH_WEIGHT_MAX_KG
    }

    /** 生成可读注记一行：类别、修复重、原因。 */
    fun describe(record: LeafgradeblankRecord): String =
        "${record.fallbackLabel}｜修复重 ${"%.2f".format(record.repairedWeightKg)} kg｜${record.reason}"

    /** 极巨判定：任一参数超过上限，或鲜叶重/含水率为无穷大。 */
    private fun isOverLimit(weight: Double, moisture: Double, thickness: Double): Boolean {
        if (!weight.isFinite() || !moisture.isFinite()) return true
        if (weight > LeafgradeblankConst.FRESH_WEIGHT_MAX_KG) return true
        if (moisture > LeafgradeblankConst.MOISTURE_MAX) return true
        if (thickness.isFinite() && thickness > LeafgradeblankConst.THICKNESS_MAX_CM) return true
        return false
    }

    /** 极微判定：鲜叶重落在 (0, 下限) 区间，或摊叶厚度低于下限。 */
    private fun isBelowLimit(weight: Double, moisture: Double, thickness: Double): Boolean {
        if (weight.isFinite() && weight > LeafgradeblankConst.FRESH_WEIGHT_MIN_KG &&
            weight < LeafgradeblankConst.WEIGHT_FLOOR_KG
        ) {
            return true
        }
        if (thickness.isFinite() && thickness < LeafgradeblankConst.THICKNESS_MIN_CM) return true
        return false
    }

    /**
     * 修复出口：NaN 字段填默认值，有限字段钳到合法区间。
     * 为什么统一在这里修：各兜底类别只负责识别，修复口径单一，避免六类各写一套钳制。
     */
    private fun repair(
        fallback: LeafgradeblankFallback,
        reason: String,
        weight: Double,
        moisture: Double,
        thickness: Double
    ): LeafgradeblankRecord {
        val repairedWeight = repairWeight(weight)
        val repairedMoisture = repairMoisture(moisture)
        val repairedThickness = repairThickness(thickness)
        val record = LeafgradeblankRecord(
            freshLeafWeightKg = repairedWeight,
            moistureRate = repairedMoisture,
            leafThicknessCm = repairedThickness,
            fallbackCode = fallback.code,
            fallbackLabel = fallback.label,
            reason = reason,
            repairedWeightKg = repairedWeight,
            usable = false
        )
        return record.copy(usable = isUsable(record))
    }

    /** 各类别对应的可读原因；新增类别在此补一句工艺解释。 */
    private fun reasonFor(fallback: LeafgradeblankFallback): String = when (fallback) {
        LeafgradeblankFallback.EMPTY_ROAST -> "无投料记录，按空茶焙挂账"
        LeafgradeblankFallback.ZERO_MOISTURE -> "含水率为零，鲜叶偏干，按默认含水率修复"
        LeafgradeblankFallback.NEGATIVE_WEIGHT -> "鲜叶重为负，按投料归零修复"
        LeafgradeblankFallback.ALL_NAN -> "三个关键参数均为 NaN，按默认鲜叶状态修复"
        LeafgradeblankFallback.OVER_LIMIT -> "参数超上限或为无穷大，钳到上限修复"
        LeafgradeblankFallback.BELOW_LIMIT -> "参数低于下限，钳到下限修复"
        LeafgradeblankFallback.NORMAL -> "正常投料"
    }

    private fun repairWeight(weight: Double): Double = when {
        weight.isNaN() -> LeafgradeblankConst.DEFAULT_WEIGHT_KG
        !weight.isFinite() -> LeafgradeblankConst.FRESH_WEIGHT_MAX_KG
        weight < 0.0 -> LeafgradeblankConst.FRESH_WEIGHT_MIN_KG
        else -> weight.coerceIn(LeafgradeblankConst.FRESH_WEIGHT_MIN_KG, LeafgradeblankConst.FRESH_WEIGHT_MAX_KG)
    }

    private fun repairMoisture(moisture: Double): Double = when {
        moisture.isNaN() -> LeafgradeblankConst.DEFAULT_MOISTURE
        !moisture.isFinite() -> LeafgradeblankConst.MOISTURE_MAX
        else -> moisture.coerceIn(LeafgradeblankConst.MOISTURE_MIN, LeafgradeblankConst.MOISTURE_MAX)
    }

    private fun repairThickness(thickness: Double): Double = when {
        thickness.isNaN() -> LeafgradeblankConst.DEFAULT_THICKNESS_CM
        !thickness.isFinite() -> LeafgradeblankConst.THICKNESS_MAX_CM
        thickness < 0.0 -> LeafgradeblankConst.THICKNESS_MIN_CM
        else -> thickness.coerceIn(LeafgradeblankConst.THICKNESS_MIN_CM, LeafgradeblankConst.THICKNESS_MAX_CM)
    }
}
