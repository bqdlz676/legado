package io.legado.app.core.host.fontlistpane

/**
 * 字体列表面板状态机模型（包 B · fontlistpane）。
 *
 * 解决什么：把已扫描到的字体家族、筛选词与缺失家族收口成一份不可变快照；Host 只做纯
 * 数据裁决（大小写不敏感筛选、单选独占、缺失标记、非法尺寸归一），不读系统时钟、
 * 不扫描真实磁盘、不触碰视觉层。本件只声明数据契约、事件封闭集合与状态枚举。
 *
 * 口径（对齐派单判据）：
 * - filter 对 family 大小写不敏感包含匹配，空 filter 不过滤（判据①）；
 * - `Select` 单选：置中目标的同时清除其余 selected，计 exclusive（判据②）；
 * - `Select` 不存在的 family 被拒，计 rejected（判据③）；
 * - `MarkMissing` 把对应项标记为缺失：从可选集合移除但保留在 items，计 missing（判据④）；
 * - sizeBytes < 0 按 0 计并计 invalid（判据⑤）；
 * - 宿主四态：Ready / Degraded（有 missing 或 invalid）/ Empty（无字体）/ Failed（判据⑥）。
 */

/**
 * 一条字体条目。
 *
 * @property family 字体家族名，列表内唯一。
 * @property path 字体文件路径（仅记录，Host 不读取）。
 * @property sizeBytes 字体文件字节数；小于 0 在载入时归一为 0。
 * @property selected 当前是否被选中。
 */
data class FontItem(
    val family: String,
    val path: String,
    val sizeBytes: Long,
    val selected: Boolean,
)

/**
 * 字体列表快照（不可变，外部只读）。
 *
 * @property items 全部字体条目（含已标记缺失者）。
 * @property filter 当前筛选词；空串表示不过滤。
 * @property missing 已标记缺失的家族名集合。
 */
data class FontListState(
    val items: List<FontItem>,
    val filter: String,
    val missing: List<String>,
)

/** 字体列表面板事件封闭集合：迁移规则收口在 [FontListPaneHost]。 */
sealed interface FontListPaneEvent {

    /** 数据源就绪：一次性载入字体列表。 */
    data class DataReady(val list: List<FontItem>) : FontListPaneEvent

    /** 设置筛选词。 */
    data class SetFilter(val text: String) : FontListPaneEvent

    /** 选中指定家族（单选独占）。 */
    data class Select(val family: String) : FontListPaneEvent

    /** 把一批家族标记为缺失。 */
    data class MarkMissing(val list: List<String>) : FontListPaneEvent

    /** 清空字体列表与筛选状态。 */
    data object Reset : FontListPaneEvent
}

/** 最近一次事件的处置标记，供观测打点与单测断言。 */
enum class FontListPaneMark {
    /** 常规处置。 */
    PLAIN,

    /** 找不到对象 / 缺失项不可选。 */
    REJECTED,

    /** 单选独占：清除了其余选中态。 */
    EXCLUSIVE,

    /** 新标记一条缺失字体。 */
    MISSING,

    /** 尺寸非法（sizeBytes < 0）已归一。 */
    INVALID,
}

/**
 * 宿主显式状态。
 * [Ready] 常规；[Degraded] 发生过缺失标记或非法尺寸；[Empty] 无字体；[Failed] 输入非法。
 */
enum class FontListPaneStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
