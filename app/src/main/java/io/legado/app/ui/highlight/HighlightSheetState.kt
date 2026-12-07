package io.legado.app.ui.highlight

/**
 * 高亮半屏 Sheet 的三段高度（切片-04 §2 BottomSheet：三段高度 30% / 60% / 90%）。
 *
 * 为什么存在：Sheet 拖拽抬停与展开 / 收起手势只认本枚举的高度档位；高度比例集中在此一处，
 * 手势裁决器与外层接线不得各自写 0.3 / 0.6 / 0.9 魔法数。
 *
 * 口径冲突留痕：切片-11 §5.1 另写「Sheet 最大高度 = 屏幕 × 60%」，与 90% 展开档相左；
 * 本件按切片-04 三段高度落地，冲突待总控裁决，裁决后只改本枚举比例一处。
 */
enum class HighlightSheetStage(
    /** 该档高度占屏幕高度的比例，闭区间 (0, 1]。 */
    val heightRatio: Float,
) {
    /** 收起：下段贴边，仅露顶部金杠与首行预览。 */
    COLLAPSED(0.30f),

    /** 默认：半屏停留高度；加载成功且有内容后的落地态。 */
    DEFAULT(0.60f),

    /** 展开：全高阅读高亮清单。 */
    EXPANDED(0.90f),
}

/**
 * 加载失败的归类；每个分支对应一类显式边界，禁止用 null 或静默降级兜底。
 */
enum class HighlightSheetFailureReason {
    /** 高亮数据源不可用（库 / 查询链路异常），条目未能取回。 */
    SOURCE_UNAVAILABLE,

    /** 取回条目含畸形区间 / 非法档位，整批不进入展示态。 */
    DATA_MALFORMED,
}

/**
 * 事件被状态机拒收的归类；与加载失败原因分开，描述手势 / 阶段竞态的边界。
 */
enum class HighlightSheetRejectReason {
    /** 会话已关闭（Closed 终态）：除重新 Open 外的事件一律拒收。 */
    SESSION_CLOSED,

    /** 会话已在场：重复打开请求被拒收；新开判重的宿主口径在 ReaderSheetGuard，本闸不替代。 */
    ALREADY_OPEN,

    /** 离场手势动画进行中：阶段切换、刷新、重复关闭事件被锁，待回弹或收束。 */
    DISMISSING_LOCK,

    /** 目标阶段与当前阶段相同：重复手势不产生迁移，连点幂等。 */
    ALREADY_IN_STAGE,

    /** 当前内容态不接纳该事件：加载中不接阶段 / 关闭手势；空态 / 错误态不接阶段切换。 */
    NOT_LOADABLE_STAGE,

    /** 重试只允许从错误态 / 空态进入；其余态发起重试拒收。 */
    RETRY_NOT_ALLOWED,
}

/**
 * 一次被拒收事件的留痕；状态本体不变，仅累计计数并记录最近一次归类与人读明细。
 *
 * @property reason 拒收归类。
 * @property message 人读明细，记录触发拒收时的所处态与事件名。
 */
data class HighlightSheetRejection(
    val reason: HighlightSheetRejectReason,
    val message: String,
)

/**
 * 高亮半屏 Sheet 列表条目；复用既有 [HighlightHit] 定位模型，不另造第二套条目结构。
 */
typealias HighlightSheetItem = HighlightHit

/**
 * 五档标记在 Sheet 上的一行展示描述；样式字段（显示名 / 语义 / 色 token / 优先级）
 * 只读引用 [HighlightMark]，本类不写第二套档位表、不派生新 token。
 *
 * @property mark 五档标记之一，口径以 [HighlightMark] 为唯一来源，古籍与现代文共用。
 * @property displayName 档位展示名，透传自 [HighlightMark.displayName]。
 * @property semantic 档位语义，透传自 [HighlightMark.semantic]。
 * @property colorToken 设计 token 名，透传自 [HighlightMark.colorToken]，本类不持裸色值。
 * @property priority 重叠裁决优先级，透传自 [HighlightMark.priority]。
 * @property count 本档当前清单条数；属加载数据，不是样式口径。
 */
data class HighlightSheetRow(
    val mark: HighlightMark,
    val displayName: String,
    val semantic: String,
    val colorToken: String,
    val priority: Int,
    val count: Int,
)

/**
 * Sheet 行描述的单源派生处：五档顺序、显示名、语义、色 token、优先级全部只读引用
 * [HighlightMark]，本对象不另立档位表、不派生第二套样式；条数 [HighlightSheetRow.count]
 * 是加载数据，由条目清单聚合，不属于样式口径。
 */
object HighlightSheetMarks {

    /** 按 [HighlightMark.entries] 声明序生成五档行描述；未出现的档位条数记 0。 */
    fun rowsOf(items: List<HighlightSheetItem>): List<HighlightSheetRow> {
        val counts = items.groupingBy { it.mark }.eachCount()
        return HighlightMark.entries.map { mark ->
            HighlightSheetRow(
                mark = mark,
                displayName = mark.displayName,
                semantic = mark.semantic,
                colorToken = mark.colorToken,
                priority = mark.priority,
                count = counts[mark] ?: 0,
            )
        }
    }

    /** 单档行描述（条数 0）；供档位筛选 / 空清单预览使用。 */
    fun rowOf(mark: HighlightMark): HighlightSheetRow =
        rowsOf(emptyList()).first { it.mark == mark }
}

/**
 * 高亮半屏 Sheet 状态机的全部状态；消费方必须穷尽分支，禁漏分支后回退默认值。
 *
 * 六态口径（DoD）：[Default] / [Expanded] / [Collapsed] / [Loading] / [Empty] / [Error]
 * 各有显式出口；另附会话终态 [Closed] 与离场手势过渡态 [Dismissing] 承接动画中断竞态。
 *
 * 生命周期：[Closed] → [Loading] → 终态之一（[Default] / [Expanded] / [Collapsed] /
 * [Empty] / [Error]）；在场态可经 [Dismissing] 回弹回原态或收束到 [Closed]。
 */
sealed interface HighlightSheetState {

    /** 被拒收事件累计次数；每次非法迁移 +1，合法迁移不回冲计数。 */
    val rejectedCount: Int

    /** 最近一次被拒收事件的留痕；从未拒收为 null。 */
    val lastRejected: HighlightSheetRejection?

    /** 会话关闭终态：Sheet 未挂载；仅 [HighlightSheetEvent.Open] 可放行；其余事件累计拒收留痕。 */
    data class Closed(
        override val rejectedCount: Int = 0,
        override val lastRejected: HighlightSheetRejection? = null,
    ) : HighlightSheetState

    /** 加载中：条目尚未取回；阶段 / 关闭手势 / 重试事件一律拒收。 */
    data class Loading(
        override val rejectedCount: Int = 0,
        override val lastRejected: HighlightSheetRejection? = null,
    ) : HighlightSheetState

    /** 默认态：已加载且有内容，停在默认半屏高度。 */
    data class Default(
        val items: List<HighlightSheetItem>,
        override val rejectedCount: Int = 0,
        override val lastRejected: HighlightSheetRejection? = null,
    ) : HighlightSheetState

    /** 展开态：已加载且有内容，停在展开高度。 */
    data class Expanded(
        val items: List<HighlightSheetItem>,
        override val rejectedCount: Int = 0,
        override val lastRejected: HighlightSheetRejection? = null,
    ) : HighlightSheetState

    /** 收起态：已加载且有内容，停在收起高度。 */
    data class Collapsed(
        val items: List<HighlightSheetItem>,
        override val rejectedCount: Int = 0,
        override val lastRejected: HighlightSheetRejection? = null,
    ) : HighlightSheetState

    /** 空态：加载完成但无任何高亮条目；不按空默认集兜底，可发起重试。 */
    data class Empty(
        override val rejectedCount: Int = 0,
        override val lastRejected: HighlightSheetRejection? = null,
    ) : HighlightSheetState

    /** 错误态：加载失败，带归类与人读明细；不回退默认清单、不静默降级。 */
    data class Error(
        val reason: HighlightSheetFailureReason,
        val message: String,
        override val rejectedCount: Int = 0,
        override val lastRejected: HighlightSheetRejection? = null,
    ) : HighlightSheetState

    /**
     * 离场手势过渡态：跟手下拉关闭动画播放中；[previous] 为手势起点的在场快照，
     * 回弹事件恢复原态，收束事件落到 [Closed]。此段阶段 / 刷新 / 重复关闭事件上锁。
     */
    data class Dismissing(
        val previous: HighlightSheetState,
        override val rejectedCount: Int = 0,
        override val lastRejected: HighlightSheetRejection? = null,
    ) : HighlightSheetState
}

/**
 * 高亮半屏 Sheet 状态机事件；消费方把手势 / 数据回调归一成事件后交给机器收敛，
 * 状态机本身不监听触摸与数据源。
 */
sealed interface HighlightSheetEvent {

    /** 新开会话：仅 [HighlightSheetState.Closed] 放行进入加载中；重开时上一轮拒收计数清零。 */
    object Open : HighlightSheetEvent

    /** 条目取回成功；非空进默认态，空集进空态。 */
    data class LoadSucceeded(
        /** 取回的高亮条目；顺序由外层排序，机器不重排。 */
        val items: List<HighlightSheetItem>,
    ) : HighlightSheetEvent

    /** 条目取回失败；带归类与人读明细进错误态。 */
    data class LoadFailed(
        val reason: HighlightSheetFailureReason,
        val message: String,
    ) : HighlightSheetEvent

    /** 手势 / 按钮：抬停到展开高度。 */
    object Expand : HighlightSheetEvent

    /** 手势 / 按钮：收起到收起高度。 */
    object Collapse : HighlightSheetEvent

    /** 手势 / 按钮：回到默认半屏高度。 */
    object RestoreDefault : HighlightSheetEvent

    /** 错误态 / 空态下发起重试，重新进入加载中。 */
    object Retry : HighlightSheetEvent

    /** 跟手下拉关闭手势起手：进入离场过渡态并留存起点快照。 */
    object DismissDragStart : HighlightSheetEvent

    /** 离场手势中断回弹：恢复起手快照，不关闭会话。 */
    object DismissDragCancel : HighlightSheetEvent

    /** 离场手势收束：关闭会话，落到关闭终态。 */
    object DismissDragComplete : HighlightSheetEvent
}
