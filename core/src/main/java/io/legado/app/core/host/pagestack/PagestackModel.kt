package io.legado.app.core.host.pagestack

/**
 * 页堆纯数据模型（为什么这样做：把多标签阅读时的页堆透视——栈位、标题、纵深——收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，三包互不 import）。
 */

/**
 * 栈内一页（不可变，外部只读）。
 *
 * @property slot 栈位序号；同 slot 后开覆盖先开（判据①）。
 * @property title 页标题；空白时由宿主兜底为「未命名页」（判据②）。
 */
data class StackPage(
    val slot: Int,
    val title: String,
)

/**
 * 页堆状态快照（不可变，外部只读）。
 *
 * @property pages 当前栈内页序列，按打开顺序排列，上限 6 页（判据③）。
 * @property depth 栈纵深，钳到 [0, 6]，越界计 clamped（判据④）。
 */
data class PagestackState(
    val pages: List<StackPage>,
    val depth: Int,
)

/** 事件封闭集合：页堆侧发动作，栈位归并 / 兜底 / 挤出 / 纵深钳制规则收口在 [PagestackHost]。 */
sealed interface PagestackEvent {

    /** 载入一批页；同 slot 后到覆盖先到，空白标题兜底，超 6 页挤出最老（判据①②③）。 */
    data class DataReady(val pages: List<StackPage>) : PagestackEvent

    /** 新开一页；空白标题兜底；超上限挤出最老；纵深 +1 钳到 [0,6]（判据②③④）。 */
    data class Push(val title: String) : PagestackEvent

    /** 弹出栈顶；空栈被拒计 rejected（判据⑤）。 */
    data object Pop : PagestackEvent

    /** 复位到空栈；累计统计不清零。 */
    data object Reset : PagestackEvent
}

/** 本包内收口标记：常规接受 / 同位覆盖 / 空白兜底 / 挤出 / 纵深钳制 / 空态拒入。 */
enum class PagestackMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 同 slot 后到覆盖先到。 */
    OVERWRITE,

    /** 标题空白，兜底为「未命名页」。 */
    FILLED,

    /** 超上限，最老的一页被挤出。 */
    EVICTED,

    /** 纵深越界被钳回 [0, 6]。 */
    CLAMPED,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded（有 overwrite / filled / evicted）/ Empty（无页）/ Failed。 */
enum class PagestackStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
