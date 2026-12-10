package io.legado.app.ui.bookmark

/**
 * 书签列表拖拽重排状态模型（纯 Kotlin，零平台 / 视图依赖）。
 *
 * 为什么存在：书签条目在平铺列表内被拖拽换位时，接入层只发「源下标 + 目标下标」手势，
 * 新序列、夹取留痕与边界拒收必须由纯规则收口。本件只定义标识模型、留痕记录、sealed
 * 状态与拒绝原因码；下标裁决与序列组装见 [BookmarkReorderPlanner]。
 *
 * 〔分工〕本件不读数据库、不接 RecyclerView、不读写持久化顺序；既有书签页
 * `app/src/main/java/io/legado/app/ui/book/bookmark/` 的适配器与对话框不在本件引用面内，
 * 两者分属「手势事件转发」与「下标裁决内核」两个面。
 *
 * 〔边界口径〕空列表、重复标识、源下标为负、目标下标为负、源下标越出末尾均显式成拒绝态，
 * 带原因码与原值回显；不返回 `null`、不造空白壳、不静默降级。目标下标越过末尾按结构边界
 * 夹取到末位并独立成 [Clamped] 分支留痕，不压成普通 [Reordered] 静默交换。
 */

/**
 * 拖拽重排拒绝原因码封闭集合；合法边界输入被挡回，细节文案进 [BookmarkReorderState.Rejected.detail]。
 *
 * 为什么用枚举码而不是自由文案：拒绝分支要被接入层逐字对账 / 埋点 / 单测断言，文案可改，
 * 原因码必须稳定；码本身不散落魔法字符串。
 */
enum class BookmarkReorderRejectReason {

    /** 标识列表为空：没有可移动条目，整批拒收，不造空白占位序列。 */
    EMPTY_LIST,

    /** 标识重复：同一标识在列表内出现不止一次，无法唯一定位被拖拽条目。 */
    DUPLICATE_ID,

    /** 源下标为负：手势给出的拖拽起点不在列表下标区间内。 */
    SOURCE_NEGATIVE,

    /** 目标下标为负：手势给出的落点不在列表下标区间内；负向落点不做夹取，直接拒收。 */
    TARGET_NEGATIVE,

    /** 源下标越过末尾：拖拽起点大于等于列表长度，列表内不存在该位置。 */
    SOURCE_OUT_OF_RANGE,
}

/**
 * 一次落位的留痕记录：源下标、手势原始目标下标、夹取后槽位与最终插入位逐项回挂，
 * 供接入层埋点与排查，不靠结果序列反推手势原值。
 *
 * @property sourceIndex 被拖拽条目在输入列表中的原始下标
 * @property requestedTargetIndex 手势原始请求目标下标（未夹取）
 * @property clampedTargetIndex 目标下标夹取后的槽位，必在 [0, size-1] 内
 * @property finalTargetIndex 摘出源条目后实际插入位；源小于夹取槽位时已按规则减一
 * @property clamped 是否发生过末尾越界夹取；`false` 表示请求下标本就在合法区间内
 */
data class BookmarkReorderTrace(
    val sourceIndex: Int,
    val requestedTargetIndex: Int,
    val clampedTargetIndex: Int,
    val finalTargetIndex: Int,
    val clamped: Boolean,
)

/**
 * 拖拽重排裁决结果封闭集合（不可变快照）；一切迁移只走 [BookmarkReorderPlanner.plan]。
 *
 * 〔不可变承诺〕进入结果的序列均为快照副本；同一输入两次裁决逐位一致；结果只依赖输入列表
 * 的显式次序，不依赖 Set / Map 的 hash 迭代序；无 IO、无 clock、无随机、无可变全局。
 */
sealed interface BookmarkReorderState {

    /**
     * 已重排：条目落入合法目标槽位，携带重排后的新标识序列与落位留痕。
     *
     * 新序列内其余条目相对输入保持原相对顺序；序列长度与输入一致，下标自 0 连续回填。
     *
     * @property order 重排后标识快照（含被移动条目，次序即建议展示次序）
     * @property trace 本次落位留痕；未发生夹取时 [BookmarkReorderTrace.clamped] 为 `false`
     */
    data class Reordered(
        val order: List<String>,
        val trace: BookmarkReorderTrace,
    ) : BookmarkReorderState

    /**
     * 原位：拖拽目标下标即条目当前下标，列表顺序不变；快照原样回带。
     *
     * @property index 条目当前下标（不变）
     * @property order 输入列表的不可变快照，次序与输入一致
     */
    data class KeptInPlace(
        val index: Int,
        val order: List<String>,
    ) : BookmarkReorderState

    /**
     * 越界夹取：请求目标下标越过末尾，夹取到末位后落位；留痕同时回报原始请求下标与夹取槽位。
     *
     * 为什么夹取态独立成分支：越界手势必须被接入层 / 埋点感知，不能压成普通 [Reordered]
     * 静默交换；序列仍为夹取落位后的新序列，供视觉层直接回放。
     *
     * @property order 夹取落位后的标识快照
     * @property trace 夹取留痕；[BookmarkReorderTrace.clamped] 恒为 `true`
     */
    data class Clamped(
        val order: List<String>,
        val trace: BookmarkReorderTrace,
    ) : BookmarkReorderState

    /**
     * 显式拒绝：空列表 / 重复标识 / 源下标为负 / 目标下标为负 / 源下标越出末尾；
     * 不静默忽略、不回退默认态。
     *
     * @property reason 拒绝原因码
     * @property detail 人机可读的拒收细节，点名涉事标识与实测下标，供提示与单测逐字断言
     * @property sourceIndex 手势回显的源下标（未归一，保留原值供排查）
     * @property targetIndex 手势回显的目标下标（未归一，保留原值供排查）
     */
    data class Rejected(
        val reason: BookmarkReorderRejectReason,
        val detail: String,
        val sourceIndex: Int,
        val targetIndex: Int,
    ) : BookmarkReorderState
}
