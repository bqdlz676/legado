package io.legado.app.core.host.pageshow

/** 阅读模式：普通 / 沉浸 / 全屏。 */
enum class ShowMode {
    NORMAL,
    IMMERSIVE,
    FULLSCREEN,
}

/** 可开关的显示元素：页眉 / 页脚 / 章节名 / 工具栏。 */
enum class ShowElement {
    HEADER,
    FOOTER,
    CHAPTER,
    TOOLBAR,
}

/** 单元素可见性条目：当前可见、基线可见、是否被手动覆盖。 */
data class ShowEntry(
    val element: ShowElement,
    val visible: Boolean,
    val baseline: Boolean,
    val overridden: Boolean,
)

/** 可见性矩阵快照：是否已解析、条目列表与当前模式名。 */
data class ShowState(
    val resolved: Boolean,
    val entries: List<ShowEntry>,
    val mode: String,
)

/** 显示总开关事件封闭集合：解析矩阵、手动开关、失败、复位收口在 [PageshowHost]。 */
sealed interface ShowEvent {

    /** 按给定模式解析一版可见性矩阵；nowMs 口径入参。 */
    data class Resolve(val mode: ShowMode, val nowMs: Long) : ShowEvent

    /** 手动覆盖某个元素的可见性；覆盖在下次复位前持续生效。 */
    data class Toggle(val element: ShowElement, val visible: Boolean, val nowMs: Long) : ShowEvent

    /** 解析途中报错；已有矩阵保留不回滚。 */
    data class Fail(val reason: String) : ShowEvent

    /** 复位到初始快照；累计统计不清零。 */
    data object Reset : ShowEvent
}

/** 最近一次处置标记：基线、覆盖、空态、非法等收口枚举。 */
enum class ShowMark {
    PLAIN,
    OVERRIDDEN,
    EMPTY,
    INVALID,
    FAILED,
    DEGRADED,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class ShowStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
