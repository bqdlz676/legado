package io.legado.app.core.host.aqueductblank

import kotlin.math.abs

/**
 * 空态兜底宿主：六类输入各归一档，洗出全有限的确定报告。
 * 判定顺序从强到弱：全 NaN → 极巨 → 极微 → 零深 → 负桶容 → 空井 → 正常。
 * 为什么这个顺序：全 NaN 是数据缺测，优先级最高；数值口径错误优先于水量状态。
 */
object AqueductblankHost {

    /** 极巨阈值：超过即视为贴近 Double 上界，相乘易溢出 */
    private const val HUGE_LIMIT = 1e300

    /** 极微阈值：非零绝对值小于此值即浮点噪声量级 */
    private const val MICRO_EPS = 1e-12

    /** 零深/空井判定阈值：小于此值按近零处理 */
    private const val ZERO_EPS = 1e-12

    /**
     * 主入口：先判定场景，再按场景清洗出 safe 字段，全程不抛异常。
     */
    fun inspect(spec: AqueductblankSpec): AqueductblankState {
        val scenario = detect(spec)

        val safeDiameter = finiteOrZero(spec.diameterM)
        val safeDepth = finiteOrZero(spec.depthM)
        val safeCapacity = sanitizeCapacity(spec.capacityL)
        val safeRatio = clampRatio(spec.waterRatio)
        val safeMargin = sanitizeMargin(spec.ropeLengthM, spec.depthM)

        val severity = severityOf(scenario)
        val suggestion = suggestionOf(scenario)
        val recovered = scenario == AqueductblankScenario.Ok || safeDepth > 0.0 || safeCapacity > 0.0
        val finiteFields = countFinite(spec)
        val severityCode = severityCodeOf(severity)

        val report = AqueductblankReport(
            scenario = scenario,
            severity = severity,
            safeDiameterM = safeDiameter,
            safeDepthM = safeDepth,
            safeCapacityL = safeCapacity,
            safeRopeMarginM = safeMargin,
            safeRatio = safeRatio,
            suggestion = suggestion,
            recovered = recovered,
            finiteFields = finiteFields,
            severityCode = severityCode,
            scenarioCode = scenario.ordinal
        )
        return AqueductblankState.Ready(report, scenario)
    }

    /**
     * 场景判定：纯比较，不改写入参。
     */
    private fun detect(spec: AqueductblankSpec): AqueductblankScenario {
        val allNonFinite = !spec.diameterM.isFinite() && !spec.depthM.isFinite() &&
            !spec.capacityL.isFinite() && !spec.ropeLengthM.isFinite() &&
            !spec.waterRatio.isFinite()
        if (allNonFinite) {
            return AqueductblankScenario.AllNaN
        }

        if (isHuge(spec.diameterM) || isHuge(spec.depthM) || isHuge(spec.capacityL) ||
            isHuge(spec.ropeLengthM) || isHuge(spec.waterRatio)
        ) {
            return AqueductblankScenario.ExtremeHuge
        }

        if (isMicro(spec.diameterM) || isMicro(spec.depthM) || isMicro(spec.capacityL) ||
            isMicro(spec.ropeLengthM) || isMicro(spec.waterRatio)
        ) {
            return AqueductblankScenario.ExtremeMicro
        }

        if (abs(spec.depthM) <= ZERO_EPS) {
            return AqueductblankScenario.ZeroDepth
        }

        if (spec.capacityL < 0.0) {
            return AqueductblankScenario.NegativeCapacity
        }

        if (abs(spec.waterRatio) <= ZERO_EPS) {
            return AqueductblankScenario.EmptyWell
        }

        return AqueductblankScenario.Ok
    }

    /** 极巨：有限且幅值超阈值；NaN 不归这里，归 AllNaN 分支 */
    private fun isHuge(value: Double): Boolean = value.isFinite() && abs(value) > HUGE_LIMIT

    /** 极微：非零且幅值小于阈值；严格为零不算微，避免把空井误判成噪声 */
    private fun isMicro(value: Double): Boolean = value.isFinite() && abs(value) > 0.0 && abs(value) < MICRO_EPS

    /** 有限性清洗：非有限一律落零，保证下游算术不再感染 NaN/无穷 */
    private fun finiteOrZero(value: Double): Double = if (value.isFinite()) value else 0.0

    /** 桶容清洗：负值落零；非有限落零；正值原样保留 */
    private fun sanitizeCapacity(value: Double): Double {
        if (!value.isFinite() || value < 0.0) {
            return 0.0
        }
        return value
    }

    /** 比值裁剪：非有限落零；超出 [0,1] 裁到端值；界内原样 */
    private fun clampRatio(value: Double): Double {
        if (!value.isFinite()) {
            return 0.0
        }
        if (value < 0.0) {
            return 0.0
        }
        if (value > 1.0) {
            return 1.0
        }
        return value
    }

    /** 余量清洗：绳长或井深非有限则落零；余量为负落零，不把负余量传下游 */
    private fun sanitizeMargin(ropeLengthM: Double, depthM: Double): Double {
        if (!ropeLengthM.isFinite() || !depthM.isFinite()) {
            return 0.0
        }
        val margin = ropeLengthM - depthM
        return if (margin < 0.0) 0.0 else margin
    }

    /** 有限值计数：五个入参逐一判有限，缺测面以个数落账，不拼接文案 */
    private fun countFinite(spec: AqueductblankSpec): Int {
        var count = 0
        if (spec.diameterM.isFinite()) count += 1
        if (spec.depthM.isFinite()) count += 1
        if (spec.capacityL.isFinite()) count += 1
        if (spec.ropeLengthM.isFinite()) count += 1
        if (spec.waterRatio.isFinite()) count += 1
        return count
    }

    /** 严重度映射：缺测致命，口径错误拦截，量级异常告警，空井提示 */
    private fun severityOf(scenario: AqueductblankScenario): AqueductblankSeverity {
        return when (scenario) {
            AqueductblankScenario.Ok -> AqueductblankSeverity.Info
            AqueductblankScenario.EmptyWell -> AqueductblankSeverity.Info
            AqueductblankScenario.ZeroDepth -> AqueductblankSeverity.Error
            AqueductblankScenario.NegativeCapacity -> AqueductblankSeverity.Error
            AqueductblankScenario.AllNaN -> AqueductblankSeverity.Fatal
            AqueductblankScenario.ExtremeHuge -> AqueductblankSeverity.Warn
            AqueductblankScenario.ExtremeMicro -> AqueductblankSeverity.Warn
        }
    }

    /** 严重度序数：供统计件按数值分栏，避免反复枚举比较 */
    private fun severityCodeOf(severity: AqueductblankSeverity): Int {
        return when (severity) {
            AqueductblankSeverity.Info -> 0
            AqueductblankSeverity.Warn -> 1
            AqueductblankSeverity.Error -> 2
            AqueductblankSeverity.Fatal -> 3
        }
    }

    /** 建议文案：每档一条可执行方向，不写空话 */
    private fun suggestionOf(scenario: AqueductblankScenario): String {
        return when (scenario) {
            AqueductblankScenario.Ok -> "入参在界内，可直接进入折算"
            AqueductblankScenario.EmptyWell -> "井内无水，待来水后再折算提水次数"
            AqueductblankScenario.ZeroDepth -> "补录井深；零深无法计算容积与绳长余量"
            AqueductblankScenario.NegativeCapacity -> "桶容口径录反或符号错误，须改为正值"
            AqueductblankScenario.AllNaN -> "上游数据缺测，需重新采集井径/井深/桶容"
            AqueductblankScenario.ExtremeHuge -> "数值量级异常，请核对单位（米/升）是否混用"
            AqueductblankScenario.ExtremeMicro -> "数值贴近浮点噪声，请核对是否漏录有效位数"
        }
    }

    /**
     * 场景标签：中文短名，供展示层直接落账，不拼接判定逻辑。
     */
    fun labelOf(scenario: AqueductblankScenario): String {
        return when (scenario) {
            AqueductblankScenario.Ok -> "正常"
            AqueductblankScenario.EmptyWell -> "空井"
            AqueductblankScenario.ZeroDepth -> "零井深"
            AqueductblankScenario.NegativeCapacity -> "负桶容"
            AqueductblankScenario.AllNaN -> "全缺测"
            AqueductblankScenario.ExtremeHuge -> "量级极巨"
            AqueductblankScenario.ExtremeMicro -> "量级极微"
        }
    }

    /**
     * 严重度标签：与序数一一对应，展示层只取文案。
     */
    fun labelOf(severity: AqueductblankSeverity): String {
        return when (severity) {
            AqueductblankSeverity.Info -> "提示"
            AqueductblankSeverity.Warn -> "警告"
            AqueductblankSeverity.Error -> "错误"
            AqueductblankSeverity.Fatal -> "致命"
        }
    }

    /**
     * 报告描述：场景标签加严重度标签加建议，一行成文；不改写报告内 safe 字段。
     */
    fun describe(report: AqueductblankReport): String {
        val scenarioLabel = labelOf(report.scenario)
        val severityLabel = labelOf(report.severity)
        return "[$severityLabel] $scenarioLabel：${report.suggestion}"
    }

    /**
     * 便捷重载：五个数值直接入参，内部包成 spec；判定与清洗口径与 spec 入口完全一致，避免两条链路分叉。
     */
    fun inspect(
        diameterM: Double,
        depthM: Double,
        capacityL: Double,
        ropeLengthM: Double,
        waterRatio: Double
    ): AqueductblankState = inspect(
        AqueductblankSpec(
            diameterM = diameterM,
            depthM = depthM,
            capacityL = capacityL,
            ropeLengthM = ropeLengthM,
            waterRatio = waterRatio
        )
    )
}
