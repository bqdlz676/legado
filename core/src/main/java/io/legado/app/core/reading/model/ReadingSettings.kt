package io.legado.app.core.reading.model

/**
 * 阅读排版偏好：字号倍率、行距、两端对齐、主题槽位、保持常亮。
 *
 * 本类只存偏好快照，不触碰视图 / 主题资源；主题用槽位 id（如 `silkInkGold`）引用，
 * 真正的色值绑定归主题层另单接。数值边界由 [clamped] 收口，脏配置（0.5 倍字、3 倍行距）
 * 先夹到可用区间再交给排版，避免断行 / 分页算出不可读版面。
 *
 * @param fontScale 字号倍率，合法区间 `0.8f..1.6f`，默认 1f
 * @param lineSpacing 行距倍率，合法区间 `1.0f..2.0f`，默认 1.5f
 * @param justified 是否两端对齐，默认 true
 * @param themeId 主题槽位 id，默认绢帛墨金
 * @param keepScreenOn 是否保持屏幕常亮，默认 false（仅偏好标记，亮屏控制归视图层）
 */
data class ReadingSettings(
    val fontScale: Float = 1f,
    val lineSpacing: Float = 1.5f,
    val justified: Boolean = true,
    val themeId: String = "silkInkGold",
    val keepScreenOn: Boolean = false,
) {

    /**
     * 夹取到合法排版区间：[fontScale] `0.8f..1.6f`、[lineSpacing] `1.0f..2.0f`；
     * 布尔与主题槽位不夹。返回新快照，不改原值（偏好层可回退上一版）。
     */
    fun clamped(): ReadingSettings = copy(
        fontScale = fontScale.coerceIn(0.8f, 1.6f),
        lineSpacing = lineSpacing.coerceIn(1.0f, 2.0f),
    )
}
