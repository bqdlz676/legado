package io.legado.app.core.host.ingotblank

/**
 * 空态兜底宿主：纯 JVM 判定，不依赖平台类型；任何入参都收成确定 Result，不返 null。
 * 类别判定有固定先后：全 NaN 先于单项 NaN，零厚先于负穿，极巨先于极微，避免重复贴标。
 */
class IngotBlankHost(private val spec: IngotBlankSpec? = null) {

    private var state: IngotBlankState = IngotBlankState.Idle
    private var lastResult: IngotBlankResult? = null
    private var lastFlags: IngotBlankFieldFlags = IngotBlankFieldFlags(false, false, false)

    /** 当前状态只读出口：上层按 State 分流，不摸内部可变字段。 */
    fun state(): IngotBlankState = state

    /** 动作分派：Assess 走分类加兜底，Reset 归零；分派收口在一处，新增动作只改这一处分支。 */
    fun dispatch(action: IngotBlankAction): IngotBlankState {
        return when (action) {
            is IngotBlankAction.Assess -> assess(action.diameterMm, action.holeMm, action.thicknessMm)
            IngotBlankAction.Reset -> reset()
        }
    }

    /** 判定主流程：先定类别，再配安全值，最后按类别映射到 Ready/Degraded/Failed。 */
    private fun assess(d: Double, h: Double, t: Double): IngotBlankState {
        val s = thresholds()
        val kind = classify(d, h, t, s)
        val safeD = safeDiameter(d, s)
        val safeH = safeHole(h, safeD, s)
        val safeT = safeThickness(t, s)
        val status = statusOf(kind)
        val note = noteOf(kind)
        val result = IngotBlankResult(
            rawDiameterMm = d,
            rawHoleMm = h,
            rawThicknessMm = t,
            kind = kind,
            status = status,
            safeDiameterMm = safeD,
            safeHoleMm = safeH,
            safeThicknessMm = safeT,
            note = note,
        )
        lastFlags = fieldFlags(d, h, t, s)
        lastResult = result
        state = when (status) {
            IngotBlankStatus.OK -> IngotBlankState.Ready(result)
            IngotBlankStatus.DEGRADED -> IngotBlankState.Degraded(result)
            IngotBlankStatus.REJECTED -> IngotBlankState.Failed(result)
        }
        return state
    }

    /** 取兜底规格：未注入时用默认口径，保证判定与安全值同源。 */
    private fun thresholds(): IngotBlankSpec = spec ?: IngotBlankSpec()

    /** 类别分类：全 NaN 最先拦；单项非有限归空钱径；其后按零厚、负穿、极巨、极微依次落标。 */
    private fun classify(d: Double, h: Double, t: Double, s: IngotBlankSpec): IngotBlankKind {
        val allNan = !d.isFinite() && !h.isFinite() && !t.isFinite()
        if (allNan) return IngotBlankKind.ALL_NAN
        if (!d.isFinite()) return IngotBlankKind.EMPTY_DIAMETER
        if (t == 0.0) return IngotBlankKind.ZERO_THICKNESS
        if (h < 0.0) return IngotBlankKind.NEGATIVE_HOLE
        if (d >= s.hugeThresholdMm) return IngotBlankKind.EXTREME_HUGE
        if (d <= s.microThresholdMm) return IngotBlankKind.EXTREME_MICRO
        return IngotBlankKind.NORMAL
    }

    /** 状态映射：正常成立；极巨极微降级可复算；其余异常拒绝入库。 */
    private fun statusOf(kind: IngotBlankKind): IngotBlankStatus = when (kind) {
        IngotBlankKind.NORMAL -> IngotBlankStatus.OK
        IngotBlankKind.EXTREME_HUGE -> IngotBlankStatus.DEGRADED
        IngotBlankKind.EXTREME_MICRO -> IngotBlankStatus.DEGRADED
        else -> IngotBlankStatus.REJECTED
    }

    /** 备注文案：按类别给一句处置提示，空态页直接展示，不再由上层拼字符串。 */
    private fun noteOf(kind: IngotBlankKind): String = when (kind) {
        IngotBlankKind.NORMAL -> "测量值在常规区间"
        IngotBlankKind.EMPTY_DIAMETER -> "钱径缺失，已用安全直径占位，待复测"
        IngotBlankKind.ZERO_THICKNESS -> "厚度为零，无法估算体积，待复测"
        IngotBlankKind.NEGATIVE_HOLE -> "穿径为负，测量记录有误，待复测"
        IngotBlankKind.ALL_NAN -> "三项尺寸均非数值，整组记录待补测"
        IngotBlankKind.EXTREME_HUGE -> "尺寸超极巨阈值，已截到安全区间，待复核"
        IngotBlankKind.EXTREME_MICRO -> "尺寸低至极微阈值，已截到安全区间，待复核"
    }

    /** 安全直径：有限且落在极微–极巨区间内沿用原值，否则回落缺省安全直径。 */
    private fun safeDiameter(d: Double, s: IngotBlankSpec): Double {
        if (!d.isFinite()) return s.saneDiameterMm
        if (d <= s.microThresholdMm || d >= s.hugeThresholdMm) return s.saneDiameterMm
        return d
    }

    /** 安全穿径：有限、非负且小于安全直径沿用原值，否则回落缺省安全穿径。 */
    private fun safeHole(h: Double, safeD: Double, s: IngotBlankSpec): Double {
        if (!h.isFinite()) return s.saneHoleMm
        if (h < IngotBlankRules.MIN_SANE_HOLE_MM) return s.saneHoleMm
        if (h >= safeD) return s.saneHoleMm
        return h
    }

    /** 安全厚度：有限且大于零沿用原值，否则回落缺省安全厚度。 */
    private fun safeThickness(t: Double, s: IngotBlankSpec): Double {
        if (!t.isFinite()) return s.saneThicknessMm
        if (t <= 0.0) return s.saneThicknessMm
        return t
    }

    /** 逐字段有效性：直径有限且在阈值内；穿径有限非负（直径缺失时跨径比较不成立，只查自身）；厚度有限且大于零。 */
    private fun fieldFlags(d: Double, h: Double, t: Double, s: IngotBlankSpec): IngotBlankFieldFlags {
        val diameterValid = d.isFinite() && d > s.microThresholdMm && d < s.hugeThresholdMm
        val holeValid = h.isFinite() && h >= IngotBlankRules.MIN_SANE_HOLE_MM && (!d.isFinite() || h < d)
        val thicknessValid = t.isFinite() && t > 0.0
        return IngotBlankFieldFlags(diameterValid, holeValid, thicknessValid)
    }

    /** 可复算判定：极巨/极微属测量量级异常，截档后可复算；其余拒绝类不可复算。 */
    fun recoverable(kind: IngotBlankKind): Boolean = when (kind) {
        IngotBlankKind.EXTREME_HUGE -> true
        IngotBlankKind.EXTREME_MICRO -> true
        else -> false
    }

    /** 批次审计：遍历结果按三态与可复算条数汇总；空批各项记零，不抛异常。 */
    fun audit(results: List<IngotBlankResult>): IngotBlankAudit {
        var normal = 0
        var degraded = 0
        var rejected = 0
        var recoverable = 0
        for (r in results) {
            when (r.status) {
                IngotBlankStatus.OK -> normal += 1
                IngotBlankStatus.DEGRADED -> degraded += 1
                IngotBlankStatus.REJECTED -> rejected += 1
            }
            if (recoverable(r.kind)) recoverable += 1
        }
        return IngotBlankAudit(
            total = results.size,
            normal = normal,
            degraded = degraded,
            rejected = rejected,
            recoverable = recoverable,
        )
    }

    /** 最近一次逐字段标记直读；空态返回三项皆假的兜底标记。 */
    fun lastFlags(): IngotBlankFieldFlags = lastFlags

    private fun reset(): IngotBlankState {
        lastResult = null
        lastFlags = IngotBlankFieldFlags(false, false, false)
        state = IngotBlankState.Idle
        return state
    }

    /** 最近一次结果供统计件取用；空态返回 null，由 Stats 兜底。 */
    fun lastResult(): IngotBlankResult? = lastResult

    /** 最近类别直读；空态返回正常类兜底，避免上层拆箱判空。 */
    fun lastKind(): IngotBlankKind = lastResult?.kind ?: IngotBlankKind.NORMAL
}
