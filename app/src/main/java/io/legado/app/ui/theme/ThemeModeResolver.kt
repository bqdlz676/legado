package io.legado.app.ui.theme

/**
 * WB296 · 深浅色跟随 / 锁定纯函数归约器（零平台依赖、不持有可变状态、同输入幂等）。
 *
 * 为什么存在：把 [ThemeModeState] 各终态之间的推进规则从接线层抽成可单测纯逻辑：
 * 选择模式先过枚举 / 基准校验；跟随系统取系统上报值；手动锁定与自定义忽略系统翻转；
 * 切回跟随立即按当前系统信号出帧；非法输入落 sealed 拒绝态。
 *
 * 确定性口径：同一 (state, event) 两次归约逐字段相等；入参不被修改，输出快照不可变；
 * 不读时钟 / 平台配置、不抛业务运行时异常；不 import `android.*` / `androidx.*`。
 */
object ThemeModeResolver {

    /**
     * 归约入口：上一态 + 事件 → 下一态（纯函数，不读 View / Context）。
     *
     * @param state 上一态；首帧传 [ThemeModeState.PendingFirstFrame]。
     * @param event 判定事件。
     * @return [ThemeModeState] 之一；拒绝态为终端态，后续系统信号不擦除留痕。
     */
    fun reduce(state: ThemeModeState, event: ThemeModeEvent): ThemeModeState = when (event) {
        is ThemeModeEvent.SelectMode -> onSelectMode(state, event)
        is ThemeModeEvent.ObserveSystem -> onObserveSystem(state, event.report)
        is ThemeModeEvent.ResolveFrame -> onResolveFrame(state)
    }

    /**
     * 模式名解析：接受枚举原名与中文别名；去空白后空串 / 不匹配返回 null，由入口落 MODE_UNKNOWN。
     *
     * @param raw 端口传入的模式名串；null / 空白 / 未知名一律返回 null，不猜默认档。
     */
    fun parseUserMode(raw: String?): ThemeUserMode? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        return when (text) {
            "FOLLOW_SYSTEM", "跟随系统", "follow" -> ThemeUserMode.FOLLOW_SYSTEM
            "LOCKED_LIGHT", "锁亮色", "light" -> ThemeUserMode.LOCKED_LIGHT
            "LOCKED_DARK", "锁暗色", "dark" -> ThemeUserMode.LOCKED_DARK
            "CUSTOM", "自定义", "custom" -> ThemeUserMode.CUSTOM
            else -> null
        }
    }

    // ─────────────────────────── 事件编排 ───────────────────────────

    private fun onSelectMode(state: ThemeModeState, event: ThemeModeEvent.SelectMode): ThemeModeState {
        val mode = event.mode
            ?: return ThemeModeState.Rejected(
                ThemeModeRejectReason.MODE_UNKNOWN,
                "选择模式枚举未知值（null）；须显式传入 ThemeUserMode 之一",
            )
        if (mode == ThemeUserMode.CUSTOM) {
            val baseline = event.baseline
            if (baseline == null || baseline.baselineColor.trim().isEmpty()) {
                return ThemeModeState.Rejected(
                    ThemeModeRejectReason.CUSTOM_BASELINE_MISSING,
                    "自定义模式缺基准色：基准为空或基准色串空白；须先给基准明暗与基准色值",
                )
            }
            return ThemeModeState.Resolved(
                selection = ThemeUserMode.CUSTOM,
                effective = baseline.scheme,
                baseline = ThemeCustomBaselineSlot.Defined(baseline),
                lastReport = lastReportOf(state),
                systemFlipIgnored = false,
            )
        }
        return when (mode) {
            ThemeUserMode.LOCKED_LIGHT -> ThemeModeState.Resolved(
                selection = ThemeUserMode.LOCKED_LIGHT,
                effective = ThemeScheme.LIGHT,
                baseline = ThemeCustomBaselineSlot.None,
                lastReport = lastReportOf(state),
                systemFlipIgnored = false,
            )
            ThemeUserMode.LOCKED_DARK -> ThemeModeState.Resolved(
                selection = ThemeUserMode.LOCKED_DARK,
                effective = ThemeScheme.DARK,
                baseline = ThemeCustomBaselineSlot.None,
                lastReport = lastReportOf(state),
                systemFlipIgnored = false,
            )
            ThemeUserMode.FOLLOW_SYSTEM -> followWithReport(lastReportOf(state))
            ThemeUserMode.CUSTOM -> ThemeModeState.Rejected(
                ThemeModeRejectReason.CUSTOM_BASELINE_MISSING,
                "自定义模式缺基准色：基准为空或基准色串空白；须先给基准明暗与基准色值",
            )
        }
    }

    private fun onObserveSystem(state: ThemeModeState, report: SystemReport): ThemeModeState = when (state) {
        is ThemeModeState.Rejected -> state
        is ThemeModeState.PendingFirstFrame -> ThemeModeState.PendingFirstFrame(report)
        is ThemeModeState.Resolved -> observeOnResolved(state, report)
    }

    private fun onResolveFrame(state: ThemeModeState): ThemeModeState {
        if (state is ThemeModeState.Rejected) return state
        if (state is ThemeModeState.PendingFirstFrame) return state
        val resolved = state as ThemeModeState.Resolved
        if (resolved.selection != ThemeUserMode.FOLLOW_SYSTEM) return resolved
        return when (resolved.lastReport) {
            is SystemReport.Reported -> resolved.copy(
                effective = (resolved.lastReport as SystemReport.Reported).scheme.toScheme(),
            )
            is SystemReport.Absent -> resolved
            is SystemReport.Invalid -> ThemeModeState.Rejected(
                ThemeModeRejectReason.SYSTEM_SCHEME_INVALID,
                "跟随系统时系统值非法：原始上报 ${(resolved.lastReport as SystemReport.Invalid).raw}；" +
                    "须先修正系统信号，不就近猜亮暗",
            )
        }
    }

    // ─────────────────────────── 跟随与锁定规则 ───────────────────────────

    private fun followWithReport(report: SystemReport): ThemeModeState = when (report) {
        is SystemReport.Reported -> ThemeModeState.Resolved(
            selection = ThemeUserMode.FOLLOW_SYSTEM,
            effective = report.scheme.toScheme(),
            baseline = ThemeCustomBaselineSlot.None,
            lastReport = report,
            systemFlipIgnored = false,
        )
        is SystemReport.Absent -> ThemeModeState.PendingFirstFrame(report)
        is SystemReport.Invalid -> ThemeModeState.Rejected(
            ThemeModeRejectReason.SYSTEM_SCHEME_INVALID,
            "跟随系统时系统值非法：原始上报 ${report.raw}；须先修正系统信号，不就近猜亮暗",
        )
    }

    private fun observeOnResolved(
        resolved: ThemeModeState.Resolved,
        report: SystemReport,
    ): ThemeModeState {
        if (resolved.selection == ThemeUserMode.FOLLOW_SYSTEM) {
            return when (report) {
                is SystemReport.Reported -> resolved.copy(
                    effective = report.scheme.toScheme(),
                    lastReport = report,
                    systemFlipIgnored = false,
                )
                is SystemReport.Absent -> resolved.copy(lastReport = report)
                is SystemReport.Invalid -> ThemeModeState.Rejected(
                    ThemeModeRejectReason.SYSTEM_SCHEME_INVALID,
                    "跟随系统时系统值非法：原始上报 ${report.raw}；须先修正系统信号，不就近猜亮暗",
                )
            }
        }
        // 锁定 / 自定义：系统翻转忽略，生效值不变；与锁定方案相反的上报记 flipIgnored。
        val opposite = report is SystemReport.Reported &&
            report.scheme.toScheme() != resolved.effective
        return resolved.copy(
            lastReport = report,
            systemFlipIgnored = resolved.systemFlipIgnored || opposite,
        )
    }

    // ─────────────────────────── 快照取值 ───────────────────────────

    private fun lastReportOf(state: ThemeModeState): SystemReport = when (state) {
        is ThemeModeState.Resolved -> state.lastReport
        is ThemeModeState.PendingFirstFrame -> state.lastReport
        is ThemeModeState.Rejected -> SystemReport.Absent
    }

    private fun SystemScheme.toScheme(): ThemeScheme = when (this) {
        SystemScheme.LIGHT -> ThemeScheme.LIGHT
        SystemScheme.DARK -> ThemeScheme.DARK
    }
}
