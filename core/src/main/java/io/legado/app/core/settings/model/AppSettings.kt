package io.legado.app.core.settings.model

/**
 * 应用偏好的不可变纯数据快照（纯 JVM，零平台依赖：不碰 android / 协程 / IO / 时钟 / 日志 / 随机 / JSON）。
 *
 * 为什么允许「越界或坏值」进入构造器、再由 [clamped] 收口：偏好可能来自旧版本备份、手工编辑的
 * 配置文件或对端同步包，任何一处坏值都不该让设置层抛异常崩掉入口；clamped 把越界值夹回合法
 * 区间、把非法组合归回默认，保证下游渲染拿到的一定是自洽快照。
 *
 * @param themeId 主题标识；空串归默认 [DEFAULT_THEME_ID]。
 * @param fontScale 字号倍率，合法区间 [MIN_FONT_SCALE, MAX_FONT_SCALE]。
 * @param lineSpacing 行距倍数，合法区间 [MIN_LINE_SPACING, MAX_LINE_SPACING]。
 * @param pageAnim 翻页动画标识，原样保留，非法值由 UI 层兜底。
 * @param keepScreenOn 阅读时常亮。
 * @param autoNight 是否随时段自动切夜间模式。
 * @param nightStartHour 夜间起始小时，0–23。
 * @param nightEndHour 夜间结束小时，0–23；与起始相等视为非法组合，归默认 22/7。
 * @param syncEnabled 是否开启偏好同步。
 */
data class AppSettings(
    val themeId: String,
    val fontScale: Float,
    val lineSpacing: Float,
    val pageAnim: String,
    val keepScreenOn: Boolean,
    val autoNight: Boolean,
    val nightStartHour: Int,
    val nightEndHour: Int,
    val syncEnabled: Boolean,
) {

    /** 夹取并归正后的自洽快照；本函数不抛异常。 */
    fun clamped(): AppSettings {
        val safeTheme = themeId.ifBlank { DEFAULT_THEME_ID }
        val safeFont = fontScale.coerceIn(MIN_FONT_SCALE, MAX_FONT_SCALE)
        val safeLine = lineSpacing.coerceIn(MIN_LINE_SPACING, MAX_LINE_SPACING)
        val start = nightStartHour.coerceIn(0, 23)
        val end = nightEndHour.coerceIn(0, 23)
        // 起止相等说明时段区间为空，属于非法组合：不归零、不报错，直接回到出厂默认时段。
        val (finalStart, finalEnd) = if (start == end) {
            DEFAULT_NIGHT_START to DEFAULT_NIGHT_END
        } else {
            start to end
        }
        return copy(
            themeId = safeTheme,
            fontScale = safeFont,
            lineSpacing = safeLine,
            nightStartHour = finalStart,
            nightEndHour = finalEnd,
        )
    }

    companion object {
        /** 默认主题：绢帛墨金。 */
        const val DEFAULT_THEME_ID = "silkInkGold"
        const val MIN_FONT_SCALE = 0.8f
        const val MAX_FONT_SCALE = 1.6f
        const val MIN_LINE_SPACING = 1.0f
        const val MAX_LINE_SPACING = 2.0f
        const val DEFAULT_NIGHT_START = 22
        const val DEFAULT_NIGHT_END = 7

        /** 出厂默认快照；解码缺键、坏值时回退到它。 */
        val DEFAULT: AppSettings = AppSettings(
            themeId = DEFAULT_THEME_ID,
            fontScale = 1.0f,
            lineSpacing = 1.5f,
            pageAnim = "slide",
            keepScreenOn = false,
            autoNight = false,
            nightStartHour = DEFAULT_NIGHT_START,
            nightEndHour = DEFAULT_NIGHT_END,
            syncEnabled = true,
        )
    }
}
