package io.legado.app.core.host.cagedoorblank

import kotlin.math.abs
import kotlin.math.isNaN

/**
 * 兜底宿主。
 * 六类输入各自落到确定类别并给出可落算的安全值；全流程不返回 null、不抛异常。
 * 分类优先级：全 NaN → 全零空笼 → 零条距 → 负笼径 → 极巨 → 极微 → 成立。
 */
class CagedoorblankHost {

    /** 主入口：原始三件套 → 兜底结果。 */
    fun guard(diameter: Double, height: Double, spacing: Double): CagedoorblankGuard {
        if (diameter.isNaN() && height.isNaN() && spacing.isNaN()) {
            return build(CagedoorblankCase.ALL_NAN, diameter, height, spacing, safeDefaults())
        }
        if (diameter == 0.0 && height == 0.0 && spacing == 0.0) {
            return build(CagedoorblankCase.EMPTY_CAGE, diameter, height, spacing, safeDefaults())
        }
        if (spacing == 0.0) {
            val safe = Triple(coerceDiameter(diameter), coerceHeight(height), SAFE_SPACING)
            return build(CagedoorblankCase.ZERO_SPACING, diameter, height, spacing, safe)
        }
        if (diameter < 0.0) {
            val safeD = coerceDiameter(abs(diameter))
            val safe = Triple(safeD, coerceHeight(height), coerceSpacing(spacing))
            return build(CagedoorblankCase.NEG_DIAMETER, diameter, height, spacing, safe)
        }

        // 局部 NaN 先用安全值补上，再按区间判极巨 / 极微；补值件标记为已兜底。
        val dd = if (diameter.isNaN()) SAFE_DIAMETER else diameter
        val hh = if (height.isNaN()) SAFE_HEIGHT else height
        val ss = if (spacing.isNaN()) SAFE_SPACING else spacing

        if (dd > BLANK_DIAMETER_MAX || hh > BLANK_HEIGHT_MAX || ss > BLANK_SPACING_MAX) {
            val safe = Triple(coerceDiameter(dd), coerceHeight(hh), coerceSpacing(ss))
            return build(CagedoorblankCase.HUGE, diameter, height, spacing, safe)
        }
        if (dd < BLANK_DIAMETER_MIN || hh < BLANK_HEIGHT_MIN || ss < BLANK_SPACING_MIN) {
            val safe = Triple(coerceDiameter(dd), coerceHeight(hh), coerceSpacing(ss))
            return build(CagedoorblankCase.TINY, diameter, height, spacing, safe)
        }

        val recovered = diameter.isNaN() || height.isNaN() || spacing.isNaN()
        val ok = build(CagedoorblankCase.OK, diameter, height, spacing, Triple(dd, hh, ss))
        return if (recovered) ok.copy(recovered = true, message = "局部非数已补安全值：${ok.message}") else ok
    }

    /** 安全默认三件套：常规中小笼形制，保证下游几何函数有确定输入。 */
    internal fun safeDefaults(): Triple<Double, Double, Double> =
        Triple(SAFE_DIAMETER, SAFE_HEIGHT, SAFE_SPACING)

    /** 夹取笼径到可行区间；NaN 回退安全默认。 */
    internal fun coerceDiameter(value: Double): Double =
        if (value.isNaN()) SAFE_DIAMETER else value.coerceIn(BLANK_DIAMETER_MIN, BLANK_DIAMETER_MAX)

    /** 夹取笼高到可行区间；NaN 回退安全默认。 */
    internal fun coerceHeight(value: Double): Double =
        if (value.isNaN()) SAFE_HEIGHT else value.coerceIn(BLANK_HEIGHT_MIN, BLANK_HEIGHT_MAX)

    /** 夹取条距到可行区间；NaN 回退安全默认。 */
    internal fun coerceSpacing(value: Double): Double =
        if (value.isNaN()) SAFE_SPACING else value.coerceIn(BLANK_SPACING_MIN, BLANK_SPACING_MAX)

    /** 组装结果：成立件 recovered=false，其余 recovered=true。 */
    private fun build(
        case: CagedoorblankCase,
        rawD: Double,
        rawH: Double,
        rawS: Double,
        safe: Triple<Double, Double, Double>
    ): CagedoorblankGuard = CagedoorblankGuard(
        caseCode = case.code,
        caseLabel = case.label,
        recovered = case != CagedoorblankCase.OK,
        message = case.description,
        rawDiameter = rawD,
        rawHeight = rawH,
        rawSpacing = rawS,
        safeDiameter = safe.first,
        safeHeight = safe.second,
        safeSpacing = safe.third
    )

    /** 结果压成一行兜底注记。 */
    fun describe(guard: CagedoorblankGuard): String =
        "[${guard.caseLabel}] ${guard.message}（兜底口径 ${guard.safeDiameter} / ${guard.safeHeight} / ${guard.safeSpacing}）"

    /** 默认安全口径对象。 */
    fun safeSpec(): CagedoorblankSafeSpec =
        CagedoorblankSafeSpec(SAFE_DIAMETER, SAFE_HEIGHT, SAFE_SPACING)

    /** 批量兜底：逐件走同一分类，非法输入各自落到确定类别，不中断整批。 */
    fun batchGuard(inputs: List<Triple<Double, Double, Double>>): List<CagedoorblankGuard> =
        inputs.map { guard(it.first, it.second, it.third) }

    /** 某类别是否属于兜底处置；成立类不算兜底。 */
    fun isRecovered(caseCode: Int): Boolean = caseCode != CASE_OK

    /** 类别码到类别名；未知码记“未定类”，保证文案非空。 */
    fun labelOf(caseCode: Int): String = CagedoorblankCase.of(caseCode).label

    /** 全部类别列表，供复盘表逐项对齐。 */
    fun caseList(): List<CagedoorblankCase> = CagedoorblankCase.entries

    /** 安全口径压成一行数值注记。 */
    fun describeSafe(guard: CagedoorblankGuard): String =
        "${guard.safeDiameter} × ${guard.safeHeight} × ${guard.safeSpacing} mm"

    /**
     * 原始三件套是否全零空笼体。
     * 单独抽出便于上层在兜底前先判断是否缺录。
     */
    fun isEmptyCage(diameter: Double, height: Double, spacing: Double): Boolean =
        diameter == 0.0 && height == 0.0 && spacing == 0.0

    /** 原始三件套是否全 NaN。 */
    fun isAllNan(diameter: Double, height: Double, spacing: Double): Boolean =
        diameter.isNaN() && height.isNaN() && spacing.isNaN()

    /** 是否有参数超上限（极巨）；NaN 不参与超大判断，先按缺值处理。 */
    fun isHuge(diameter: Double, height: Double, spacing: Double): Boolean {
        if (diameter.isNaN() || height.isNaN() || spacing.isNaN()) return false
        return diameter > BLANK_DIAMETER_MAX || height > BLANK_HEIGHT_MAX || spacing > BLANK_SPACING_MAX
    }

    /** 是否有参数低于下限（极微，非负）；零与负值另由其他类别认领。 */
    fun isTiny(diameter: Double, height: Double, spacing: Double): Boolean {
        if (diameter <= 0.0 || height <= 0.0 || spacing <= 0.0) return false
        if (diameter.isNaN() || height.isNaN() || spacing.isNaN()) return false
        return diameter < BLANK_DIAMETER_MIN || height < BLANK_HEIGHT_MIN || spacing < BLANK_SPACING_MIN
    }

    /** 三件套分别夹到可行区间，返回安全口径对象；NaN 回退默认值。 */
    fun coerceSpec(diameter: Double, height: Double, spacing: Double): CagedoorblankSafeSpec =
        CagedoorblankSafeSpec(
            diameter = coerceDiameter(diameter),
            height = coerceHeight(height),
            spacing = coerceSpacing(spacing)
        )

    /** 把兜底结果转成原始留痕注记，供复盘落盘。 */
    fun toRawNote(guard: CagedoorblankGuard): CagedoorblankRawNote =
        CagedoorblankRawNote(guard.rawDiameter, guard.rawHeight, guard.rawSpacing, guard.caseCode)

    /** 类别处置思路文案；与枚举描述保持同一口径。 */
    fun recoveryMessage(caseCode: Int): String =
        CagedoorblankCase.of(caseCode).description

    /** 由一批兜底结果生成简报计数，分类计数附类别名。 */
    fun batchReport(guards: List<CagedoorblankGuard>): CagedoorblankBatchReport {
        val recovered = guards.filter { it.recovered }
        val byCase = guards.groupingBy { it.caseCode }.eachCount()
            .map { (code, count) ->
                CagedoorblankCaseCount(code, CagedoorblankCase.of(code).label, count)
            }.sortedByDescending { it.count }
        return CagedoorblankBatchReport(
            total = guards.size,
            okCount = guards.size - recovered.size,
            recoveredCount = recovered.size,
            byCase = byCase
        )
    }

    /** 安全口径三件套是否都落在可行区间内；兜底值必然满足，成立件复核用。 */
    fun safeWithinBounds(spec: CagedoorblankSafeSpec): Boolean =
        spec.diameter in BLANK_DIAMETER_MIN..BLANK_DIAMETER_MAX &&
            spec.height in BLANK_HEIGHT_MIN..BLANK_HEIGHT_MAX &&
            spec.spacing in BLANK_SPACING_MIN..BLANK_SPACING_MAX
}
