package io.legado.app.ui2.settingspage.state

/**
 * 设置分组：标题下挂一组条目，[id] 用于列表 key 与草稿定位，不参与展示。
 * 纯 Kotlin 数据类，零 Compose 依赖，便于单测与序列化。
 */
data class SettingGroup(
    val id: String,
    val title: String,
    val items: List<SettingItem>,
)

/**
 * 单条设置：[title] 主文案、[subtitle] 副文案（可为空串），[kind] 决定行内控件形态。
 * [id] 全局唯一，草稿改动、回写、埋点都以它为准。
 */
data class SettingItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val kind: SettingKind,
)

/**
 * 设置条目形态四分派：开关 / 滑杆 / 选项 / 只读文本。
 * sealed 保证渲染层 `when` 穷尽，不允许出现第五个隐式分支。
 */
sealed interface SettingKind {

    /** 开关：[on] 当前是否开启。 */
    data class Toggle(val on: Boolean) : SettingKind

    /** 滑杆：[value] 当前值，[min]/[max] 夹取区间，[step] 步进（≤0 视为连续不取值）。 */
    data class Slider(
        val value: Float,
        val min: Float,
        val max: Float,
        val step: Float,
    ) : SettingKind

    /** 选项：[options] 候选项文案，[selected] 当前下标；越界由草稿层兜底。 */
    data class Choice(
        val options: List<String>,
        val selected: Int,
    ) : SettingKind

    /** 只读文本：[value] 直接展示，不可改，不进草稿脏标记。 */
    data class Plain(val value: String) : SettingKind
}
