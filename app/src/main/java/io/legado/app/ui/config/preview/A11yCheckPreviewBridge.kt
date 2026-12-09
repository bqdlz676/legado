package io.legado.app.ui.config.preview

import io.legado.app.core.a11y.deepen.touch.TouchItemReport
import io.legado.app.core.a11y.deepen.touch.TouchReport
import io.legado.app.core.a11y.deepen.touch.TouchTarget
import io.legado.app.core.a11y.deepen.touch.TouchTargetValidator
import io.legado.app.core.a11y.guard.GuardResult
import io.legado.app.core.a11y.guard.ReadabilityGuard
import io.legado.app.core.a11y.preference.A11yPreferenceSnapshot

/**
 * 无障碍适配检查面板桥（纯 JVM，无 Android / Compose 依赖）。
 *
 * 职责边界：
 *  - 字号 / 行距 / 前后景对比度判定与建议色全部留在 core [ReadabilityGuard]；
 *    控件触达尺寸（48dp）校验留在 core [TouchTargetValidator]，本桥只做入参翻译与结果回读。
 *  - 面板为只读查看型：不接既有朗读 / 大字 / 高对比设置链路，不改既有无障碍开关落盘。
 *
 * 持有方式：core 规则件为纯对象，桥内部私有可变快照；面板不直接改 core 内部表，
 * 快照经只读访问器回读。初始为空态：偏好出厂默认，可读性 / 触达两组结果均为 null。
 */
class A11yCheckPreviewBridge {

    /**
     * 一帧可读性裁决上屏模型（app 纯数据）。
     *
     * @param ready core 裁决是否就绪；false 表示入参非法（字号 / 行距 / 阈值越界）。
     * @param passed 对比度达标且字号 / 行距均在可读区间。
     * @param ratio 实算对比度比值。
     * @param threshold 命中阈值。
     * @param large 是否按大字档判级。
     * @param lineSpacingOk 行距倍数是否在合法区间。
     * @param fontSizeOk 字号是否达到可读下限。
     * @param suggestionFg 建议替代前景色；达标或非法时为 null。
     * @param suggestionRatio 建议色复算对比度；无建议为 null。
     * @param reachedEndpoint 抵端点仍未达标；true 表示明度轴无解须换色相。
     * @param invalidReason 非法输入人读原因；就绪态为 null。
     */
    data class ReadabilityView(
        val ready: Boolean,
        val passed: Boolean,
        val ratio: Double,
        val threshold: Double,
        val large: Boolean,
        val lineSpacingOk: Boolean,
        val fontSizeOk: Boolean,
        val suggestionFg: Long?,
        val suggestionRatio: Double?,
        val reachedEndpoint: Boolean,
        val invalidReason: String?,
    )

    /**
     * 一帧触达校验上屏模型（app 纯数据）。
     *
     * @param validated 目标表非空且已逐项校验；false 为空表。
     * @param items 逐项回报（达标 / 过小 / 非法尺寸）。
     * @param densityUsed 本次实际采用密度（px / dp）。
     * @param densityFallback 入参密度非法、已回落默认密度。
     * @param noTargetsReason 空表原因；非空表为 null。
     */
    data class TouchView(
        val validated: Boolean,
        val items: List<TouchItemReport>,
        val densityUsed: Float,
        val densityFallback: Boolean,
        val noTargetsReason: String?,
    )

    /**
     * 面板整帧视图。
     *
     * @param prefs 无障碍偏好快照；初始为出厂默认。
     * @param readability 字号 / 行距 / 对比度裁决；null = 尚未评估（空态）。
     * @param touch 控件触达校验；null = 尚未校验（空态）。
     */
    data class View(
        val prefs: A11yPreferenceSnapshot,
        val readability: ReadabilityView?,
        val touch: TouchView?,
    )

    private var prefs: A11yPreferenceSnapshot = A11yPreferenceSnapshot.DEFAULT
    private var readability: ReadabilityView? = null
    private var touch: TouchView? = null

    /** 录入四开关偏好；null 项由 core `derive` 回落出厂默认。 */
    fun applyPreferences(
        readAloud: Boolean?,
        largeText: Boolean?,
        highContrast: Boolean?,
        reduceMotion: Boolean?,
    ): View {
        prefs = A11yPreferenceSnapshot.derive(readAloud, largeText, highContrast, reduceMotion)
        return snapshot()
    }

    /** 评估字号 / 行距 / 前后景对比度；非法输入落 Invalid 分支并透出原因。 */
    fun evaluateReadability(
        textSizeSp: Double,
        lineSpacing: Double,
        foreground: Long,
        background: Long,
        threshold: Double? = null,
    ): View {
        readability = when (val result = ReadabilityGuard.evaluate(
            textSizeSp = textSizeSp,
            lineSpacing = lineSpacing,
            foreground = foreground,
            background = background,
            threshold = threshold,
        )) {
            is GuardResult.Ready -> {
                val v = result.verdict
                ReadabilityView(
                    ready = true,
                    passed = v.passed,
                    ratio = v.ratio,
                    threshold = v.threshold,
                    large = v.large,
                    lineSpacingOk = v.lineSpacingOk,
                    fontSizeOk = v.fontSizeOk,
                    suggestionFg = v.suggestion?.foreground,
                    suggestionRatio = v.suggestion?.achievedRatio,
                    reachedEndpoint = v.suggestion?.reachedEndpoint ?: false,
                    invalidReason = null,
                )
            }
            is GuardResult.Invalid -> ReadabilityView(
                ready = false,
                passed = false,
                ratio = 0.0,
                threshold = 0.0,
                large = false,
                lineSpacingOk = false,
                fontSizeOk = false,
                suggestionFg = null,
                suggestionRatio = null,
                reachedEndpoint = false,
                invalidReason = result.reason,
            )
        }
        return snapshot()
    }

    /** 校验一批控件触达尺寸；空表落 NoTargets 分支并透出原因。 */
    fun checkTargets(targets: List<TouchTarget>, density: Float, nowMs: Long): View {
        touch = when (val report = TouchTargetValidator.validate(targets, density, nowMs)) {
            is TouchReport.Validated -> TouchView(
                validated = true,
                items = report.items,
                densityUsed = report.densityUsed,
                densityFallback = report.densityFallback,
                noTargetsReason = null,
            )
            is TouchReport.NoTargets -> TouchView(
                validated = false,
                items = emptyList(),
                densityUsed = 0f,
                densityFallback = false,
                noTargetsReason = report.reason,
            )
        }
        return snapshot()
    }

    /** 复位：偏好回出厂默认，两组结果清空回空态。 */
    fun reset(): View {
        prefs = A11yPreferenceSnapshot.DEFAULT
        readability = null
        touch = null
        return snapshot()
    }

    /** 当前面板视图只读快照。 */
    fun snapshot(): View = View(
        prefs = prefs,
        readability = readability,
        touch = touch,
    )
}
