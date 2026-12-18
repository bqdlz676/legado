package io.legado.app.core.theme.v3

/**
 * 主题优先级状态机（纯函数、确定性）。
 *
 * 优先级：手动 > 定时 > 跟随系统（规格 §6.0 原文口径）。
 * - 手动选明/暗：以手动为准，关闭跟随系统，toast「已关闭深色跟随系统」；定时信号不得覆盖手动。
 * - 定时：定时规则当前生效并给出深色/浅色；定时本次失败则降级跟随系统，并打标
 *   [ResolvedTheme.repairPending]，下次启动补齐（[resolveAtStartup] 消费该标记）。
 * - 跟随系统：以上都未命中时按系统明暗解析。
 *
 * 〔边界口径〕所有入参可空/缺省：null 布尔按 false 兜底，不抛异常、不留空白；
 * 同输入两次结论逐项相等，任意操作顺序后的最终主题只由最终输入状态决定，可预测。
 */

/** 主题解析输入；null 表示该选择项未设置。 */
data class ThemeInputs(
    val manualOverride: ThemeMode? = null,
    val scheduledActive: Boolean = false,
    val scheduledDark: Boolean? = null,
    val scheduledFailed: Boolean = false,
    val systemDark: Boolean = false,
)

/**
 * 解析结论。
 *
 * @param finalMode 终态，只落 LIGHT/DARK，不落 SYSTEM。
 * @param source 生效来源（手动 / 定时 / 系统）。
 * @param followSystemDisabled 手动显式选明/暗后，跟随系统已被关闭。
 * @param toastMessage 手动切换提示文案；非手动场景为 null。
 * @param repairPending 定时本次失败，待下次启动补齐。
 */
data class ResolvedTheme(
    val finalMode: ThemeMode,
    val source: ThemeSource,
    val followSystemDisabled: Boolean,
    val toastMessage: String?,
    val repairPending: Boolean,
)

/** 主题优先级解析器：无状态、纯函数，不读系统时钟、不持有平台类型。 */
object ThemePriorityResolver {

    /** 手动切到明/暗时关闭跟随系统的 toast 文案（规格 §6.0 原文口径，不可改写）。 */
    const val TOAST_DISABLE_FOLLOW_SYSTEM: String = "已关闭深色跟随系统"

    /** 纯函数解析：同输入两次结论逐项相等。 */
    fun resolve(inputs: ThemeInputs): ResolvedTheme {
        val sysDark = inputs.systemDark

        // 优先级 1：手动。用户明确选明/暗就以手动为准，定时与系统都不得覆盖。
        when (inputs.manualOverride) {
            ThemeMode.LIGHT -> return ResolvedTheme(
                finalMode = ThemeMode.LIGHT,
                source = ThemeSource.MANUAL,
                followSystemDisabled = true,
                toastMessage = TOAST_DISABLE_FOLLOW_SYSTEM,
                repairPending = false,
            )
            ThemeMode.DARK -> return ResolvedTheme(
                finalMode = ThemeMode.DARK,
                source = ThemeSource.MANUAL,
                followSystemDisabled = true,
                toastMessage = TOAST_DISABLE_FOLLOW_SYSTEM,
                repairPending = false,
            )
            ThemeMode.SYSTEM -> return ResolvedTheme(
                finalMode = if (sysDark) ThemeMode.DARK else ThemeMode.LIGHT,
                source = ThemeSource.SYSTEM,
                followSystemDisabled = false,
                toastMessage = null,
                repairPending = false,
            )
            null -> Unit
        }

        // 定时失败：降级跟随系统，标记下次启动补齐（规格：定时失败下次启动补齐）。
        if (inputs.scheduledFailed) {
            return ResolvedTheme(
                finalMode = if (sysDark) ThemeMode.DARK else ThemeMode.LIGHT,
                source = ThemeSource.SYSTEM,
                followSystemDisabled = false,
                toastMessage = null,
                repairPending = true,
            )
        }

        // 优先级 2：定时。定时规则生效，或给出了当前深浅状态，都按定时解析。
        if (inputs.scheduledActive || inputs.scheduledDark != null) {
            val dark = inputs.scheduledDark == true
            return ResolvedTheme(
                finalMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT,
                source = ThemeSource.SCHEDULED,
                followSystemDisabled = false,
                toastMessage = null,
                repairPending = false,
            )
        }

        // 优先级 3：跟随系统。
        return ResolvedTheme(
            finalMode = if (sysDark) ThemeMode.DARK else ThemeMode.LIGHT,
            source = ThemeSource.SYSTEM,
            followSystemDisabled = false,
            toastMessage = null,
            repairPending = false,
        )
    }

    /**
     * 下次启动补齐：上一轮定时失败留下 [previousRepairPending]，本轮启动重新评估定时。
     * 定时本轮恢复成功 → 按定时解析并清掉补齐标记；仍失败 → 回落系统并保留补齐标记。
     */
    fun resolveAtStartup(previousRepairPending: Boolean, inputs: ThemeInputs): ResolvedTheme {
        val base = resolve(inputs)
        if (!previousRepairPending) return base
        return if (inputs.scheduledFailed) {
            base.copy(repairPending = true)
        } else {
            base.copy(repairPending = false)
        }
    }
}
