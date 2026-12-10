package io.legado.app.core.host.posthorseform

import kotlin.math.max

/**
 * 形制推算宿主。
 * 职责边界：只做参数校验与纯函数推算，产出 FormState；不存库、不计时、不调平台接口。
 * 所有越界入口在第一步校验拦截，非法结果归零返回，保证调用方拿到的对象永不为 null。
 */
class PosthorseformHost {

    // 面积与承重模型系数。基准肩高取 120 厘米，作为里程折减的参照系；
    // 系数只在本包口径内成立，跨包复用时必须连同注释一起复核。
    private val padWidthRatio = 0.26
    private val padLengthRatio = 0.40
    private val cantleReliefRatio = 0.15
    private val shoulderLoadKgPerCm = 1.6
    private val baseRangeKm = 40.0
    private val referenceShoulderCm = 120.0
    private val loadRangePenalty = 0.55

    /** 空状态：用于复位与统计初值，输出量全部归零，code 标记为非法输入。 */
    fun emptyState(): FormState = FormState(
        bearingAreaCm2 = 0.0,
        loadRatio = 0.0,
        rangeKm = 0.0,
        code = FormCode.INVALID_SHOULDER,
        message = "空状态，未提交规格"
    )

    /**
     * 推算入口。
     * @param spec 形制规格；nowMs 仅作追溯占位入参，本包不读系统钟，时间由上层传入。
     * @return 确定的 FormState；任何非法情形都返回错误码，不抛异常。
     */
    fun evaluate(spec: FormSpec, nowMs: Long): FormState {
        val report = evaluateReport(spec, nowMs)
        return report.state
    }

    /**
     * 完整报告入口：状态之外附带推算明细与负荷等级。
     * 为什么单独拆报告接口：纯推算只要状态，复盘归因要明细，两类调用各取所需。
     */
    fun evaluateReport(spec: FormSpec, nowMs: Long): FormReport {
        // 第一步：肩高先行校验。肩高是面积与承重的共同基数，
        // 基数为零或非法会让后续每一步都变成除零或乱算，所以最先拦。
        val shoulder = spec.shoulderHeightCm
        if (shoulder.isNaN() || shoulder.isInfinite()) {
            return reportOf(fail(FormCode.INVALID_SHOULDER, "肩高非有限值"))
        }
        if (shoulder == 0.0) {
            // 零肩高单独成码：这是除零保护触发点，不是量纲越界。
            return reportOf(fail(FormCode.ZERO_SHOULDER, "肩高为零，无法作为基数"))
        }
        if (shoulder < FormBounds.SHOULDER_LOWER_CM || shoulder > FormBounds.SHOULDER_UPPER_CM) {
            return reportOf(
                fail(FormCode.INVALID_SHOULDER, "肩高超出 ${FormBounds.SHOULDER_LOWER_CM}–${FormBounds.SHOULDER_UPPER_CM} 厘米")
            )
        }

        // 第二步：鞍桥高校验。鞍桥是后鞍弓，高度决定支撑点位置；
        // 低于下限等于无防护，高于上限会顶压马背，两端都不接受。
        val cantle = spec.cantleHeightCm
        if (cantle.isNaN() || cantle.isInfinite() ||
            cantle < FormBounds.CANTLE_LOWER_CM || cantle > FormBounds.CANTLE_UPPER_CM
        ) {
            return reportOf(
                fail(FormCode.INVALID_CANTLE, "鞍桥高超出 ${FormBounds.CANTLE_LOWER_CM}–${FormBounds.CANTLE_UPPER_CM} 厘米")
            )
        }

        // 第三步：驮载量校验。零驮载合法（空载马具也要能推面积与基准里程），
        // 负值与超载非法；NaN 与无穷一并拦截。
        val load = spec.loadKg
        if (load.isNaN() || load.isInfinite() ||
            load < FormBounds.LOAD_LOWER_KG || load > FormBounds.LOAD_UPPER_KG
        ) {
            return reportOf(
                fail(FormCode.INVALID_LOAD, "驮载量超出 ${FormBounds.LOAD_LOWER_KG}–${FormBounds.LOAD_UPPER_KG} 千克")
            )
        }

        // 承压面积：鞍宽与鞍长都按肩高比例展开，再乘鞍桥抬高带来的支撑外移系数。
        // 为什么用比例而不是定值：不同肩高的马，鞍具适配尺寸随骨架缩放，
        // 定值面积会对小马过大、对大马过小。
        val padWidth = shoulder * padWidthRatio
        val padLength = shoulder * padLengthRatio
        val relief = 1.0 + (cantle / shoulder) * cantleReliefRatio
        val bearingArea = padWidth * padLength * relief

        // 承重上限按肩高线性估：肩高每厘米约承重 shoulderLoadKgPerCm 千克。
        // 负荷比 = 实驮 / 上限；空载时为零，超载在入参层已被拦截，比值不会为负。
        val loadLimit = shoulder * shoulderLoadKgPerCm
        val loadRatio = if (loadLimit == 0.0) 0.0 else load / loadLimit

        // 可续航里程：基准里程按肩高系数放大缩小，再按负荷比折减。
        // 折减取 1 - 负荷比 × 惩罚系数，下限截到零，避免重载里程算出负值；
        // 肩高系数以 120 厘米为参照，高于参照提速、低于参照降速。
        val shoulderFactor = shoulder / referenceShoulderCm
        val penalty = max(0.0, 1.0 - loadRatio * loadRangePenalty)
        val rangeKm = baseRangeKm * shoulderFactor * penalty

        // 鞍面压强：驮载除以承压面积。面积由合法肩高展开必为正，仍留除零兜底。
        val pressure = if (bearingArea == 0.0) 0.0 else load / bearingArea
        val breakdown = FormBreakdown(
            padWidthCm = padWidth,
            padLengthCm = padLength,
            relief = relief,
            shoulderFactor = shoulderFactor,
            penaltyFactor = penalty,
            pressureKgPerCm2 = pressure,
            loadLimitKg = loadLimit
        )
        val state = FormState(
            bearingAreaCm2 = bearingArea,
            loadRatio = loadRatio,
            rangeKm = rangeKm,
            code = FormCode.OK,
            message = "推算完成（nowMs=$nowMs）"
        )
        return FormReport(state = state, breakdown = breakdown, assess = assessOf(loadRatio))
    }

    /** 负荷等级判定：阈值与 FormAssess 枚举说明一一对应，只在此处集中。 */
    private fun assessOf(loadRatio: Double): FormAssess = when {
        loadRatio < 0.3 -> FormAssess.LIGHT
        loadRatio < 0.6 -> FormAssess.SUITABLE
        loadRatio < 0.85 -> FormAssess.HEAVY
        else -> FormAssess.OVERLOAD_WARN
    }

    /** 承重上限直查：给定肩高返回千克上限，供上层装载提示复用。 */
    fun loadLimitOf(shoulderHeightCm: Double): Double =
        if (shoulderHeightCm <= 0.0) 0.0 else shoulderHeightCm * shoulderLoadKgPerCm

    /**
     * 两匹马形制对比：按可续航里程定先后，里程相同再比负荷比（轻者靠前）。
     * 返回正数表示前者续航更远，负数反之，零表示两者持平。
     */
    fun compareRange(a: FormSpec, b: FormSpec, nowMs: Long): Int {
        val sa = evaluate(a, nowMs)
        val sb = evaluate(b, nowMs)
        if (sa.rangeKm != sb.rangeKm) {
            return if (sa.rangeKm > sb.rangeKm) 1 else -1
        }
        return when {
            sa.loadRatio < sb.loadRatio -> 1
            sa.loadRatio > sb.loadRatio -> -1
            else -> 0
        }
    }

    /** 状态文案直述：把关键量拼成一行说明，供列表展示，不做格式化以外的处理。 */
    fun describe(state: FormState): String = when (state.code) {
        FormCode.OK -> "面积 ${state.bearingAreaCm2} 平方厘米，负荷比 ${"%.2f".format(state.loadRatio)}，续航 ${state.rangeKm} 公里"
        else -> "不可推算：${state.message}"
    }

    /** 规格是否可推算：只做合法性预检，不产出明细，供表单即时校验使用。 */
    fun isValid(spec: FormSpec): Boolean = evaluate(spec, 0L).code == FormCode.OK

    /** 从状态反推负荷等级：与报告入口同一套阈值，避免两处口径漂移。 */
    fun assessOfState(state: FormState): FormAssess = assessOf(state.loadRatio)

    /** 载重余量：一减去负荷比，正值表示离上限还有空间，负值在入参层已被拦截。 */
    fun remainingMargin(state: FormState): Double =
        if (state.code == FormCode.OK) max(0.0, 1.0 - state.loadRatio) else 0.0

    /** 是否进入重载预警：阈值与统计件 warn 口径一致，集中在此处判定。 */
    fun isOverloaded(state: FormState): Boolean =
        state.code == FormCode.OK && state.loadRatio >= 0.85

    /**
     * 用途适配判定。
     * 长途要求续航不低于基准七成且负荷比不过六成；短途只要求可推算；
     * 驮载允许重载，但负荷比超八成五判不适配并提示减载。
     */
    fun decideFit(state: FormState, role: FormRole): FitDecision {
        if (state.code != FormCode.OK) {
            return FitDecision(role = role, suitable = false, reason = "形制不可推算")
        }
        return when (role) {
            FormRole.LONG_HAUL -> if (state.rangeKm >= baseRangeKm * 0.7 && state.loadRatio < 0.6) {
                FitDecision(role, true, "续航与余量满足长途")
            } else {
                FitDecision(role, false, "续航不足或负荷偏重，不宜长途")
            }
            FormRole.SHORT_HAUL -> FitDecision(role, true, "可推算即可短途使用")
            FormRole.PACK_BEAST -> if (state.loadRatio < 0.85) {
                FitDecision(role, true, "重载在可接受范围")
            } else {
                FitDecision(role, false, "负荷超八成五，建议减载")
            }
        }
    }

    /** 边界口径直述：把合法区间拼成一行，供帮助文案与测试对照。 */
    fun boundsDescription(): String =
        "鞍桥 ${FormBounds.CANTLE_LOWER_CM}–${FormBounds.CANTLE_UPPER_CM} 厘米，" +
            "驮载 ${FormBounds.LOAD_LOWER_KG}–${FormBounds.LOAD_UPPER_KG} 千克，" +
            "肩高 ${FormBounds.SHOULDER_LOWER_CM}–${FormBounds.SHOULDER_UPPER_CM} 厘米"

    /** 批量推算：逐条独立校验，单条非法不影响其余条目，用于统计汇总。 */
    fun evaluateAll(specs: List<FormSpec>, nowMs: Long): List<FormState> =
        specs.map { evaluate(it, nowMs) }

    /** 统一失败构造：输出量归零，错误码与说明文案随附，保证对象确定。 */
    private fun fail(code: FormCode, message: String): FormState = FormState(
        bearingAreaCm2 = 0.0,
        loadRatio = 0.0,
        rangeKm = 0.0,
        code = code,
        message = message
    )

    /** 失败报告包装：明细为空、等级记超载预警以外的轻载空态。 */
    private fun reportOf(state: FormState): FormReport = FormReport(
        state = state,
        breakdown = null,
        assess = FormAssess.LIGHT
    )
}
