package io.legado.app.core.host.detailanchor

/**
 * 章节滚动锚点契约：按章节号换算 0–1000 的整数滚动位置与命中章节下标，
 * 纯 JVM ViewState，不碰 Compose、不碰文件；本包与其他 host 子目录互不 import。
 */

/**
 * 锚点快照（不可变，外部只读）。
 *
 * @property chapterCount 已登记章节总数。
 * @property chapterNo 最近一次定位采用的章节号（1 起）。
 * @property chapterIndex 命中章节下标（0 起；无定位时为 -1，判据③）。
 * @property position 归一化滚动位置，恒在 [0, 1000]（判据①）。
 */
data class AnchorSnapshot(
    val chapterCount: Int,
    val chapterNo: Int,
    val chapterIndex: Int,
    val position: Int,
)

/** 宿主显式四态：Ready / Degraded / Empty / Failed；不使用 null 兜底。 */
sealed interface DetailanchorStage {

    /** 章节齐全、定位无钳制。 */
    data object Ready : DetailanchorStage

    /** 章节可用但定位号曾被钳制，渲染时给出弱化提示。 */
    data object Degraded : DetailanchorStage

    /** 尚未登记任何章节。 */
    data object Empty : DetailanchorStage

    /** 不可恢复的锚点失败；[reason] 为非空描述。 */
    data class Failed(val reason: String) : DetailanchorStage
}

/** 事件封闭集合：登记章节总数、定位章节号、复位；迁移收口在 [DetailanchorHost]。 */
sealed interface DetailanchorEvent {

    /** 登记章节总数；≤0 视为清空。 */
    data class SetChapters(val count: Int) : DetailanchorEvent

    /** 定位到指定章节号；越界钳到 [1, count]。 */
    data class Locate(val chapterNo: Int) : DetailanchorEvent

    /** 复位到无章节态。 */
    data object Reset : DetailanchorEvent
}

/** 处置标记：常规 / 钳制 / 拒入 / 非法输入。 */
enum class DetailanchorMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 章节号越界被钳回。 */
    CLAMPED,

    /** 事件被挡回（无章节时定位 / 非法章节号）。 */
    REJECTED,

    /** 状态机内部不变量失守，进 Failed。 */
    INVALID,
}
