package io.legado.app.core.host.themepresets

/**
 * 主题预设面板状态机模型（包 A · themepresets）。
 *
 * 解决什么：把内置主题色板与用户自定义主题预设收口成一份不可变快照；Host 只做纯数据
 * 裁决（内置不可删、重名改名、对比度提示、自定义上限），不读系统时钟、不加载真实
 * 资源、不触碰视觉层。本件只声明数据契约、事件封闭集合与状态枚举。
 *
 * 口径（对齐派单判据）：
 * - 内置预设不可删除，`DeleteCustom` 对 builtin 被拒（判据①）；
 * - 自定义名称与既有预设重名时追加「(2)」「(3)」后缀并计 renamed（判据②）；
 * - `Apply` 后 appliedId 更新、dirty=false（判据③）；
 * - bg 与 fg 的 RGB 三通道差值绝对值之和低于 [CONTRAST_DIFF_FLOOR] 判对比不足，
 *   计 lowContrast 但仍允许应用（判据④）；
 * - 自定义预设上限 [CUSTOM_PRESET_CAP]，超出被拒（判据⑤）；
 * - 宿主四态：Ready / Degraded（有 renamed 或 lowContrast）/ Empty（无预设）/ Failed（判据⑥）。
 */

/** 自定义预设条数上限：内置预设不计入此预算。 */
const val CUSTOM_PRESET_CAP: Int = 20

/** 对比度下限：RGB 差值绝对值之和低于该值判对比不足（仅提示，不拦截应用）。 */
const val CONTRAST_DIFF_FLOOR: Int = 120

/**
 * 一条主题预设。
 *
 * @property id 预设稳定标识，内置与自定义均须唯一。
 * @property name 展示名，重名时由 Host 追加序号后缀。
 * @property bgArgb 背景色 ARGB 整值。
 * @property fgArgb 前景（文字）色 ARGB 整值。
 * @property builtin true 为内置预设，不可删除；false 为用户自定义。
 */
data class PresetItem(
    val id: String,
    val name: String,
    val bgArgb: Int,
    val fgArgb: Int,
    val builtin: Boolean,
)

/**
 * 预设面板快照（不可变，外部只读）。
 *
 * @property items 全部预设（内置在前，自定义在后）。
 * @property appliedId 当前应用中的预设 id；尚无应用时为 null。
 * @property dirty 快照是否相对最近一次应用被改动过。
 */
data class PresetsState(
    val items: List<PresetItem>,
    val appliedId: String?,
    val dirty: Boolean,
)

/** 预设面板事件封闭集合：迁移规则收口在 [ThemePresetsHost]。 */
sealed interface ThemePresetsEvent {

    /** 数据源就绪：一次性载入预设列表。 */
    data class DataReady(val list: List<PresetItem>) : ThemePresetsEvent

    /** 应用指定 id 的预设。 */
    data class Apply(val id: String) : ThemePresetsEvent

    /** 追加一条自定义预设。 */
    data class AddCustom(val item: PresetItem) : ThemePresetsEvent

    /** 删除一条自定义预设；内置预设被拒。 */
    data class DeleteCustom(val id: String) : ThemePresetsEvent

    /** 清空全部预设与应用状态。 */
    data object Reset : ThemePresetsEvent
}

/** 最近一次事件的处置标记，供观测打点与单测断言。 */
enum class ThemePresetsMark {
    /** 常规处置。 */
    PLAIN,

    /** 找不到对象 / 内置不可删 / 超上限 / 输入非法。 */
    REJECTED,

    /** 重名预设被追加序号后缀。 */
    RENAMED,

    /** 应用了对比不足的预设（仍允许应用）。 */
    LOW_CONTRAST,
}

/**
 * 宿主显式状态。
 * [Ready] 常规；[Degraded] 发生过改名或对比不足；[Empty] 无预设；[Failed] 输入非法。
 */
enum class ThemePresetsStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
