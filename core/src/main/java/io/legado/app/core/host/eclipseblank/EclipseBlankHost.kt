package io.legado.app.core.host.eclipseblank

/**
 * 空态兜底宿主。
 * 六种输入各返回确定报告：亮度先夹取到 [0,1]，时长非有限或负值归零，计数负数归零；
 * 任何分支都不返回 null、不抛异常，notes 写明迂回处置口径。
 */
class EclipseBlankHost(
    private val policy: EclipseBlankPolicy = EclipseBlankPolicy.Default
) {

    /** 解析入口：按情形分发兜底口径，输入清洗在分发前统一完成。 */
    fun resolve(input: EclipseBlankInput): EclipseBlankState.Resolved {
        val count = input.sampleCount.coerceAtLeast(0)
        val brightness = guardBrightness(input.brightness)
        val duration = guardDuration(input.durationSec)
        val report = when (input.case) {
            EclipseBlankCase.EMPTY_SAMPLES -> EclipseBlankReport(
                caseTag = EclipseBlankCase.EMPTY_SAMPLES.tag,
                sampleCount = 0,
                safeBrightness = 0.0,
                safeDuration = 0.0,
                levelTag = "无观测",
                fallbackApplied = true,
                notes = listOf("采样列表为空，返回零值兜底对象，不产生轨迹拟合。")
            )
            EclipseBlankCase.SINGLE_POINT -> EclipseBlankReport(
                caseTag = EclipseBlankCase.SINGLE_POINT.tag,
                sampleCount = count,
                safeBrightness = brightness,
                safeDuration = 0.0,
                levelTag = "单点不可成轨",
                fallbackApplied = true,
                notes = listOf("单点无法拟合轨迹，时长记零，亮度保留入参并夹取到标度内。")
            )
            EclipseBlankCase.STATIONARY -> EclipseBlankReport(
                caseTag = EclipseBlankCase.STATIONARY.tag,
                sampleCount = count,
                safeBrightness = brightness,
                safeDuration = duration,
                levelTag = "静止目标",
                fallbackApplied = true,
                notes = listOf("所有采样点坐标重合，位移为零，按静止目标处理，不计算漂移斜率。")
            )
            EclipseBlankCase.ALL_NAN -> EclipseBlankReport(
                caseTag = EclipseBlankCase.ALL_NAN.tag,
                sampleCount = count,
                safeBrightness = 0.0,
                safeDuration = 0.0,
                levelTag = "角度无效",
                fallbackApplied = true,
                notes = listOf("方位角与高度角全部为 NaN，角度信息丢弃，亮度与时长一并归零。")
            )
            EclipseBlankCase.EXTREME_BRIGHT -> EclipseBlankReport(
                caseTag = EclipseBlankCase.EXTREME_BRIGHT.tag,
                sampleCount = count,
                safeBrightness = 1.0,
                safeDuration = duration,
                levelTag = "极亮截断",
                fallbackApplied = true,
                notes = listOf("亮度超出标度上限，截断到 1.0，避免下游归一化与比较时溢出。")
            )
            EclipseBlankCase.EXTREME_DARK -> EclipseBlankReport(
                caseTag = EclipseBlankCase.EXTREME_DARK.tag,
                sampleCount = count,
                safeBrightness = 0.0,
                safeDuration = duration,
                levelTag = "极暗归零",
                fallbackApplied = true,
                notes = listOf("亮度低于下限，归零处理，不参与峰值排序与可见时长统计。")
            )
        }
        return EclipseBlankState.Resolved(report)
    }

    /** 空采样快捷构造：计数与标度全部置零。 */
    fun empty(): EclipseBlankState.Resolved = resolve(
        EclipseBlankInput(EclipseBlankCase.EMPTY_SAMPLES, 0, 0.0, 0.0)
    )

    /** 单点快捷构造：时长在兜底口径内强制记零。 */
    fun single(sampleCount: Int, brightness: Double, durationSec: Double): EclipseBlankState.Resolved = resolve(
        EclipseBlankInput(EclipseBlankCase.SINGLE_POINT, sampleCount, brightness, durationSec)
    )

    /** 静止快捷构造：保留清洗后的亮度与时长，标记位移为零。 */
    fun stationary(sampleCount: Int, brightness: Double, durationSec: Double): EclipseBlankState.Resolved = resolve(
        EclipseBlankInput(EclipseBlankCase.STATIONARY, sampleCount, brightness, durationSec)
    )

    /** 角度全 NaN 快捷构造：只保留计数，亮度时长归零。 */
    fun allNaN(sampleCount: Int): EclipseBlankState.Resolved = resolve(
        EclipseBlankInput(EclipseBlankCase.ALL_NAN, sampleCount, Double.NaN, 0.0)
    )

    /** 极亮快捷构造：亮度截断到上限 1.0。 */
    fun extremeBright(sampleCount: Int, brightness: Double, durationSec: Double): EclipseBlankState.Resolved = resolve(
        EclipseBlankInput(EclipseBlankCase.EXTREME_BRIGHT, sampleCount, brightness, durationSec)
    )

    /** 极暗快捷构造：亮度归零，时长保留清洗结果。 */
    fun extremeDark(sampleCount: Int, brightness: Double, durationSec: Double): EclipseBlankState.Resolved = resolve(
        EclipseBlankInput(EclipseBlankCase.EXTREME_DARK, sampleCount, brightness, durationSec)
    )

    /** 亮度清洗：非有限值归零，其余夹取到 [0,1]，保证下游拿到确定标度。 */
    private fun guardBrightness(x: Double): Double {
        if (!isFinite(x)) {
            return 0.0
        }
        return x.coerceIn(0.0, 1.0)
    }

    /** 时长清洗：非有限或负值归零，时长不允许出现负区间。 */
    private fun guardDuration(x: Double): Double {
        if (!isFinite(x) || x < 0.0) {
            return 0.0
        }
        return x
    }

    /** 诊断入口：按情形给出严重度、迂回路径与可否重试，不依赖清洗后的标度值。 */
    fun diagnose(input: EclipseBlankInput): EclipseBlankDiagnosis {
        val severity = severityOf(input.case)
        return EclipseBlankDiagnosis(
            caseTag = input.case.tag,
            severity = severity,
            recoveryPath = recoveryPathOf(input.case),
            retryable = retryableOf(input.case)
        )
    }

    /** 全部六种标准情形：供空态面板逐项注册兜底分支，防止新增情形漏接。 */
    fun canonicalCases(): List<EclipseBlankCase> = EclipseBlankCase.values().toList()

    /** 全部标准情形的标签列表：供统计与面板枚举使用，顺序与枚举一致。 */
    fun canonicalCaseTags(): List<String> = canonicalCases().map { it.tag }

    /** 批量诊断：逐个独立生成诊断记录，保持入参顺序，互不影响。 */
    fun batchDiagnose(inputs: List<EclipseBlankInput>): List<EclipseBlankDiagnosis> = inputs.map { diagnose(it) }

    /** 公开可重试判定：供补采队列过滤不可重试的静止与极值情形。 */
    fun isRetryable(case: EclipseBlankCase): Boolean = retryableOf(case)

    /** 公开严重度标签：供面板按标签选择提示样式。 */
    fun severityLabel(case: EclipseBlankCase): String = severityOf(case).label

    /** 情形描述：标签与严重度拼成一行，供空态列表直接展示。 */
    fun describeCase(case: EclipseBlankCase): String = "${case.tag}（${severityLabel(case)}）"

    /** 直取报告：解析入口的薄封装，省去上层再解一次 Resolved 状态。 */
    fun resolveQuietly(input: EclipseBlankInput): EclipseBlankReport = resolve(input).report

    /** 极亮判定：亮度有限且达到或超过截断线即视为极亮。 */
    fun isExtremeBright(brightness: Double): Boolean {
        return isFinite(brightness) && brightness >= policy.brightCeiling
    }

    /** 极暗判定：亮度有限且不高于归零线即视为极暗。 */
    fun isExtremeDark(brightness: Double): Boolean {
        return isFinite(brightness) && brightness <= policy.darkFloor
    }

    /** 清洗三元组：计数、亮度、时长一并走兜底口径，供批量预处理复用同一套规则。 */
    fun guardInput(sampleCount: Int, brightness: Double, durationSec: Double): Triple<Int, Double, Double> {
        return Triple(
            sampleCount.coerceAtLeast(0),
            guardBrightness(brightness),
            guardDuration(durationSec)
        )
    }

    /** 严重度映射写死：缺失采样为 WARN，无效角度与极值为 FALLBACK，静止为 INFO。 */
    private fun severityOf(case: EclipseBlankCase): EclipseBlankSeverity = when (case) {
        EclipseBlankCase.EMPTY_SAMPLES -> EclipseBlankSeverity.WARN
        EclipseBlankCase.SINGLE_POINT -> EclipseBlankSeverity.WARN
        EclipseBlankCase.STATIONARY -> EclipseBlankSeverity.INFO
        EclipseBlankCase.ALL_NAN -> EclipseBlankSeverity.FALLBACK
        EclipseBlankCase.EXTREME_BRIGHT -> EclipseBlankSeverity.FALLBACK
        EclipseBlankCase.EXTREME_DARK -> EclipseBlankSeverity.FALLBACK
    }

    /** 迂回路径逐条写死：说明该情形被如何收敛，供诊断文案直接取用。 */
    private fun recoveryPathOf(case: EclipseBlankCase): String = when (case) {
        EclipseBlankCase.EMPTY_SAMPLES -> "等待重新采样后再进入轨迹拟合"
        EclipseBlankCase.SINGLE_POINT -> "补采第二点后再计算轨迹与时长"
        EclipseBlankCase.STATIONARY -> "按静止目标展示，不计算漂移斜率"
        EclipseBlankCase.ALL_NAN -> "丢弃无效角度，亮度与时长一并归零"
        EclipseBlankCase.EXTREME_BRIGHT -> "截断到标度上限 1.0，防止下游溢出"
        EclipseBlankCase.EXTREME_DARK -> "归零处理，不参与峰值排序与可见时长统计"
    }

    /** 可重试性：采样不足与角度无效可补采；静止与极值是数据本身属性，不可重试。 */
    private fun retryableOf(case: EclipseBlankCase): Boolean = when (case) {
        EclipseBlankCase.EMPTY_SAMPLES -> true
        EclipseBlankCase.SINGLE_POINT -> true
        EclipseBlankCase.STATIONARY -> false
        EclipseBlankCase.ALL_NAN -> true
        EclipseBlankCase.EXTREME_BRIGHT -> false
        EclipseBlankCase.EXTREME_DARK -> false
    }

    private fun isFinite(x: Double): Boolean = !x.isNaN() && !x.isInfinite()
}
