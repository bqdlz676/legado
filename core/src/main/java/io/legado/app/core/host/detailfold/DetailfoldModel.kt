package io.legado.app.core.host.detailfold

/**
 * 长文段落折叠契约：按段落预算切出可见段与折叠段，并给出「展开更多」阈值，
 * 纯 JVM ViewState，不碰 Compose、不碰文件；本包与其他 host 子目录互不 import。
 */

/**
 * 折叠快照（不可变，外部只读）。
 *
 * @property total 段落总数。
 * @property budget 单次可见段落预算（钳到 [1, 200]，判据①）。
 * @property visible 当前可见段数（判据②）。
 * @property folded 被折叠段数；恒等于 total - visible（判据③）。
 * @property expandThreshold 「展开更多」阈值：可见段数达到预算且仍有折叠段时展示入口。
 */
data class FoldSnapshot(
    val total: Int,
    val budget: Int,
    val visible: Int,
    val folded: Int,
    val expandThreshold: Int,
)

/** 宿主显式四态：Ready / Degraded / Empty / Failed；不使用 null 兜底。 */
sealed interface DetailfoldStage {

    /** 段落齐全、预算无钳制。 */
    data object Ready : DetailfoldStage

    /** 段落可用但预算曾被钳制，渲染时给出弱化提示。 */
    data object Degraded : DetailfoldStage

    /** 段落总数为 0。 */
    data object Empty : DetailfoldStage

    /** 不可恢复的折叠失败（预留，尚未接线：当前 Host 仅判 `is Failed`，未构造置位）。 */
    data class Failed(val reason: String) : DetailfoldStage
}

/** 事件封闭集合：登记段落总数与预算、展开全部、复位；迁移收口在 [DetailfoldHost]。 */
sealed interface DetailfoldEvent {

    /** 登记段落总数与可见预算；总数 <0 视为非法输入。 */
    data class SetParagraphs(val total: Int, val budget: Int) : DetailfoldEvent

    /** 展开全部折叠段，可见段数回到段落总数。 */
    data object Expand : DetailfoldEvent

    /** 复位到空文。 */
    data object Reset : DetailfoldEvent
}

/** 处置标记：常规 / 钳制 / 拒入 / 展开 / 非法输入。 */
enum class DetailfoldMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 预算越界被钳回。 */
    CLAMPED,

    /** 事件被挡回（非法总数 / Failed 态）。 */
    REJECTED,

    /** 一次展开全部被接受。 */
    EXPANDED,

    /** 状态机内部不变量失守，进 Failed（预留，尚未接线：当前 Host 未置本标记）。 */
    INVALID,
}
