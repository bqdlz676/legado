package io.legado.app.core.theme

/**
 * FEED-THEME-01 主题优先级状态机与动效持久化内核。
 *
 * 规格落点（§6.0 FEED-THEME-01）：日夜成对资源；主题别名只改映射不改页面 key；主题素材版本提示；
 * 定时深色；主题优先级状态机=手动 > 定时 > 跟随系统；手动切换 toast「已关闭深色跟随系统」；
 * 定时失败下次启动补齐；强动效遵循「减弱动效」开关退化为静态进度指示；加载动效不阻塞操作与阅读。
 * 断言：任意顺序操作后最终主题可预测；减弱动效开启后全部动效降级。
 *
 * 基线差距：`AppConfig.themeMode` 只读 0/3 等档，无三级状态机；`PreferKey` 无 reduceMotion 持久化键。
 * 本件把优先级裁决、别名映射、素材版本提示与减弱动效键收口为纯内核，上层接配置层。
 *
 * 二阶影响：
 *  - 优先级只决定有效明暗，不改页面 key；别名映射表单独维护，避免换皮肤丢页面路由；
 *  - 定时失败不阻塞启动：标记下次启动补齐，主题回落手动/系统档；
 *  - 减弱动效落盘后，翻页/高亮动画统一让位静态切换，不逐控件各判一次。
 */
enum class ThemeSource {

    /** 用户手动选择（最高优先级）。 */
    MANUAL,

    /** 定时深色策略（次优先级）。 */
    SCHEDULED,

    /** 跟随系统（最低优先级）。 */
    SYSTEM,
}

/**
 * 主题裁决结果。
 *
 * @param effectiveDark 最终是否深色。
 * @param source 生效来源（优先级最高的一档）。
 * @param aliasApplied 本次是否经别名映射换肤（只改映射，不改页面 key）。
 */
data class ThemeResolution(
    val effectiveDark: Boolean,
    val source: ThemeSource,
    val aliasApplied: Boolean,
)

/**
 * 主题优先级裁决纯内核：手动 > 定时 > 跟随系统。
 */
object ThemePriorityPolicy {

    /** 手动切换关闭跟随系统的提示文案。 */
    const val MANUAL_SWITCH_TOAST = "已关闭深色跟随系统"

    /** 主题素材版本过低提示文案（QQ「当前主题需要更新素材」口径）。 */
    const val MATERIAL_VERSION_HINT = "当前主题素材需要更新，已切换到内置版本"

    /**
     * 裁决有效明暗。
     *
     * @param manualDark 手动选择；null 表示用户未手动覆盖。
     * @param scheduledDark 定时策略判定；null 表示定时未生效/失败。
     * @param systemDark 系统明暗；null 表示未知，回落亮色兜底。
     */
    fun resolve(
        manualDark: Boolean?,
        scheduledDark: Boolean?,
        systemDark: Boolean?,
    ): ThemeResolution = when {
        manualDark != null -> ThemeResolution(manualDark, ThemeSource.MANUAL, false)
        scheduledDark != null -> ThemeResolution(scheduledDark, ThemeSource.SCHEDULED, false)
        else -> ThemeResolution(systemDark ?: false, ThemeSource.SYSTEM, false)
    }

    /**
     * 定时失败是否下次启动补齐：本次定时策略异常时置 true，启动后重试。
     */
    fun shouldRetryScheduledNextLaunch(scheduledFailed: Boolean): Boolean = scheduledFailed

    /**
     * 别名映射：别名 → 页面 key。别名只换映射不改页面 key；未登记别名回落原 key。
     */
    fun aliasMap(): Map<String, String> = mapOf(
        "silk-gold-dark" to "skin_silk_gold",
        "celadon-night" to "skin_celadon",
        "paper-white" to "skin_paper",
    )

    /** 取别名对应的页面 key；未登记返回原 key。 */
    fun pageKeyFor(aliasOrKey: String): String =
        aliasMap()[aliasOrKey] ?: aliasOrKey
}

/**
 * 减弱动效持久化键注册表：键名与 `PreferKey` 对齐，落盘口径集中在本件。
 */
object ReduceMotionPrefKeys {

    /** 减弱动效总开关（对应 PreferKey.reduceMotion）。 */
    const val REDUCE_MOTION = "reduceMotion"

    /** 减弱动效开启后：翻页/高亮动画退化为静态进度指示。 */
    const val DEGRADE_TO_STATIC_PROGRESS = true

    /** 加载动效是否阻塞阅读操作：必须为 false（规格：加载动效不阻塞操作与阅读）。 */
    const val LOADING_BLOCKS_READING = false
}
