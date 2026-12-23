package io.legado.app.core.host.pagethumb

/**
 * 页脊缩略纯数据模型：双击页边时浮出的页脊缩略条，标出当前页与书签 / 笔记页。
 * 为什么这样做：归一状态与事件收口在本包，Host 只做纯函数迁移，不持有 UI / 平台类型；
 * 适用条件：三包互不 import，本包独立声明事件、角色标记与阶段枚举，不引用其他 host 包。
 */

/**
 * 页脊标记（不可变）。
 *
 * @property page 书页序号，域 [1, total]；越界条目在 Host 侧丢弃。
 * @property kind 标记种类："BOOKMARK"（书签）或 "NOTE"（笔记）；其余回落 "BOOKMARK"。
 */
data class ThumbMark(
    val page: Int,
    val kind: String,
)

/**
 * 页脊缩略状态快照。
 *
 * @property total 总页数；<1 视为无书（Empty）。
 * @property current 当前页，钳到 [1, total]。
 * @property marks 标记序列，按 page 升序稳定排序。
 */
data class ThumbState(
    val total: Int,
    val current: Int,
    val marks: List<ThumbMark>,
)

/** 事件封闭集合：缩略条侧发动作，迁移规则收口在 [PagethumbHost]。 */
sealed interface PagethumbEvent {
    /** 设置总页数；<1 视为无书，回到空态。 */
    data class SetTotal(val n: Int) : PagethumbEvent

    /** 跳到指定页；无书时被拒（判据①），页码越界钳到 [1, total]（判据②）。 */
    data class MoveTo(val page: Int) : PagethumbEvent

    /** 载入标记序列；越界丢弃、种类回落、同页去重后升序（判据③④⑤）。 */
    data class DataReady(val marks: List<ThumbMark>) : PagethumbEvent

    /** 复位到未设 total 的空态。 */
    data object Reset : PagethumbEvent
}

/** 本包内收口标记：常规 / 越界丢弃 / 种类非法回落 / 同页去重 / 页码钳制 / 输入被拒。 */
enum class ThumbRole {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 标记页越界被丢弃。 */
    DROPPED,

    /** kind 非 BOOKMARK / NOTE，回落 BOOKMARK。 */
    INVALID,

    /** 同页重复标记，保留先到者。 */
    DEDUPED,

    /** 当前页越界被钳回。 */
    CLAMPED,

    /** 无书状态下动作被挡回。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded（有 dropped / invalid / deduped / clamped）/ Empty（未设 total）/ Failed。 */
enum class ThumbStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
