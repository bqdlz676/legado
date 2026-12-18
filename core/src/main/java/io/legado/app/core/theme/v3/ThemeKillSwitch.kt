package io.legado.app.core.theme.v3

/**
 * 主题加载 kill switch（规格 §6.0：主题加载失败回默认主题；配置损坏不抛异常、不留空白）。
 */

/** 主题加载结果。fellBack=true 表示触发 kill switch 回落到默认主题，reason 记录回落原因。 */
data class ThemeLoadOutcome(val themeId: String, val fellBack: Boolean, val reason: String?)

/** 主题兜底加载器：无状态、纯函数，任何坏输入都回内置默认主题。 */
object ThemeKillSwitch {

    /** 全局默认主题 id：任何加载失败 / 未知 id 都回这里，保证不空白、不崩溃。 */
    const val DEFAULT_THEME_ID: String = "default_theme"

    /**
     * 按 id 加载主题。
     *
     * @param corrupted=true 表示配置/素材损坏，直接回落默认主题；
     * 空 id / 可用集为空 / 未知 id 一律回落默认，不抛异常、不留空白。
     */
    fun load(themeId: String?, available: Set<String>?, corrupted: Boolean = false): ThemeLoadOutcome {
        if (corrupted) {
            return ThemeLoadOutcome(
                themeId = DEFAULT_THEME_ID,
                fellBack = true,
                reason = "主题配置损坏，回落默认主题",
            )
        }
        if (themeId.isNullOrBlank()) {
            return ThemeLoadOutcome(
                themeId = DEFAULT_THEME_ID,
                fellBack = true,
                reason = "主题 id 为空",
            )
        }
        if (available.isNullOrEmpty()) {
            return ThemeLoadOutcome(
                themeId = DEFAULT_THEME_ID,
                fellBack = true,
                reason = "可用主题集为空",
            )
        }
        if (themeId !in available) {
            return ThemeLoadOutcome(
                themeId = DEFAULT_THEME_ID,
                fellBack = true,
                reason = "未知主题 id: $themeId",
            )
        }
        return ThemeLoadOutcome(themeId = themeId, fellBack = false, reason = null)
    }
}
