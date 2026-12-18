package io.legado.app.core.widget

/**
 * 组件可展示的内容快照（纯数据，零平台依赖）。
 *
 * 为什么内容与状态分离：占位/隐藏等判定在 [WidgetStateMachine] 里集中做，
 * 本类只承载「成功取到、且允许展示」的字段；空串表示无内容，不携带旧用户数据。
 */
data class WidgetContent(
    val bookTitle: String = "",
    val chapterTitle: String = "",
    val dailyVerse: String = "",
    val audioPlaying: Boolean = false,
    val updateReminder: String = "",
)

/**
 * 一次渲染产出的不可变模型：外壳按它贴控件，不再自行拼装内容。
 *
 * @param placeholder true = 只显示占位（隐私未同意/退出登录/刷新失败 kill switch），
 *        此时所有内容字段必须为空，不残留上一位读者的书名/书单/进度。
 * @param sensitiveHidden true = 后台/锁屏等敏感场景，书名等隐私字段已隐藏。
 * @param themeKey 主题键；主题切换只换本键，内容键一律不动。
 * @param templates 本次尺寸应渲染的槽位；占位态为空列表。
 */
data class WidgetRenderModel(
    val size: WidgetSize,
    val placeholder: Boolean,
    val sensitiveHidden: Boolean,
    val themeKey: String,
    val templates: List<WidgetTemplate>,
    val bookTitle: String,
    val chapterTitle: String,
    val dailyVerse: String,
    val audioPlaying: Boolean,
    val updateReminder: String,
) {

    /** 占位模型的统一工厂：内容字段清空、无槽位、不泄露旧数据。 */
    companion object {
        fun placeholder(size: WidgetSize, themeKey: String): WidgetRenderModel =
            WidgetRenderModel(
                size = size,
                placeholder = true,
                sensitiveHidden = false,
                themeKey = themeKey,
                templates = emptyList(),
                bookTitle = "",
                chapterTitle = "",
                dailyVerse = "",
                audioPlaying = false,
                updateReminder = "",
            )
    }
}
