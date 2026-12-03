package io.legado.app.ui.main

/**
 * WB36 · 书架滚动锚点状态机（ui/main 层纯 JVM 状态定义）。
 *
 * 职责边界：本件只管书架列表「滚动位置保存 / 恢复 / 双击顶部回滚」的生命周期快照与事件；
 * 不筛书目、不做排序、不持有 RecyclerView / Compose 状态。书目列表与生命周期归
 * `core/shelf/ShelfState.kt`（core 侧 `ShelfAnchor` 字段 + `ShelfReducer` 夹界），
 * 筛选与排序归 WB14 [ShelfFilterState]，导航壳归 WB05 [NavShellState]；本件只登记滚动位置
 * 及其恢复 / 回顶过程，接入层把快照交给视觉组件落地。
 *
 * 纯 Kotlin：不 import android.* / androidx.* / io.legado.app.ui.*，可在普通 JVM 单测内
 * 直接构造与断言。
 */

/**
 * 滚动锚点模型：首可见条目索引 + 该项顶部之上偏移像素 + 存盘时间戳。
 *
 * 偏移为抽象像素口径，dp / px 换算归视觉层；本件只校验非负与区间，不读平台窗口。
 *
 * @property firstVisibleIndex 首可见条目位置（0-based，保存时必须落在在册区间内）
 * @property offsetPixels 首可见条目顶部之上的偏移像素（≥ [ScrollAnchorState.OFFSET_MIN_PIXELS]）
 * @property savedAtMillis 存锚点时刻毫秒时间戳；时钟由宿主注入，本件不取系统时钟
 */
data class ScrollAnchor(
    val firstVisibleIndex: Int,
    val offsetPixels: Int,
    val savedAtMillis: Long,
)

/**
 * 钳回原因：恢复时锚点相对当前列表越界，按策略收敛到合法区间后显式登记。
 *
 * 钳回不许静默：每一条收敛分支都必须落到本枚举的一个取值，供宿主落日志与回退展示。
 */
enum class AnchorClampReason {

    /** 保存后条目数下降：索引按新旧条目数比例换算，换算后仍越界再截断到末位。 */
    ITEMS_SHRANK,

    /** 条目数未降但索引漂移 / 被替换到末尾之后：直接钳到末位。 */
    INDEX_AFTER_END,
}

/**
 * 拒绝原因：每条边界分支显式登记，禁 null 兜底、禁静默吞事件。
 *
 * 被拒绝的事件不写入锚点；拒绝前快照随 [ScrollAnchorState.Rejected] 原样保留。
 */
enum class AnchorRejectReason {

    /** 空书架：在册条目数为 0，没有可锚定的位置。 */
    EMPTY_SHELF,

    /** 偏移像素为负：滚动偏移不允许倒退到条目顶部之上。 */
    NEGATIVE_OFFSET,

    /** 索引为负：条目位置不允许倒退到列表之前。 */
    NEGATIVE_INDEX,

    /** 保存时索引已越界：保存只允许落在在册条目区间 [0, itemCount) 内。 */
    INDEX_AFTER_END_ON_SAVE,

    /** 无锚点可恢复：当前态不存在可还原的滚动位置。 */
    NO_ANCHOR_TO_RESTORE,
}

/**
 * 滚动锚点快照（sealed 六态）。
 *
 * 态族：无锚点 → 已存锚点 → 恢复中 / 恢复越界钳回 → 回顶中 → 无锚点；非法输入落
 * [Rejected] 并携带原因码。带锚点的态只有 [Saved] / [Restoring] / [RestoredClamped]；
 * [NoAnchor] / [Topping] 不保留任何旧位置，回顶后旧锚点不得回潮。
 */
sealed class ScrollAnchorState {

    /** 无锚点：初始态 / 回顶落地后；不携带任何位置字段。 */
    object NoAnchor : ScrollAnchorState()

    /**
     * 已存锚点：位置已落盘，等待配置变更 / 回栈后恢复。
     *
     * @param anchor 已存滚动锚点
     * @param itemCountAtSave 保存时在册条目数；恢复时据此判定数据源是否变短
     */
    data class Saved(
        val anchor: ScrollAnchor,
        val itemCountAtSave: Int,
    ) : ScrollAnchorState()

    /**
     * 恢复中：宿主已按锚点发起回滚，落地确认前的过渡态。
     *
     * @param anchor 本次恢复采用的锚点（未越界命中口径）
     * @param itemCountAtSave 保存时在册条目数
     */
    data class Restoring(
        val anchor: ScrollAnchor,
        val itemCountAtSave: Int,
    ) : ScrollAnchorState()

    /**
     * 恢复越界钳回：锚点已收敛到合法区间，[reason] 记钳回口径，[original] 留越界原值。
     *
     * @param anchor 钳回后采用的锚点（索引已落在 [0, itemCount) 内）
     * @param reason 钳回原因码，禁静默
     * @param original 越界原值；追溯是哪一条原始位置触发了钳回分支
     * @param itemCountAtSave 保存时在册条目数
     */
    data class RestoredClamped(
        val anchor: ScrollAnchor,
        val reason: AnchorClampReason,
        val original: ScrollAnchor,
        val itemCountAtSave: Int,
    ) : ScrollAnchorState()

    /** 回顶中：双击顶部回滚进行中；旧锚点已清空，本态不携带任何锚点字段。 */
    object Topping : ScrollAnchorState()

    /**
     * 拒绝：事件未通过校验，未写入锚点。
     *
     * @param reason 拒绝原因码
     * @param stateBefore 拒绝前快照原样保留，便于改输入后直接重试
     */
    data class Rejected(
        val reason: AnchorRejectReason,
        val stateBefore: ScrollAnchorState,
    ) : ScrollAnchorState()

    companion object {

        /**
         * 锚点叠加上限：只保留最近 1 条，新存覆盖旧存。
         *
         * 兜底取值：`docs/落文-规格切片/切片-10-书架页.md`（全文 22 行）未给滚动锚点
         * 缓存条数，切片目录 grep「锚点 / 滚动位置 / 回顶」亦无缓存口径；书架单列表只需
         * 记住当前一路滚动位置，多条缓存无消费方，故封顶 1 条。
         */
        const val ANCHOR_SLOT_LIMIT: Int = 1

        /** 偏移像素下限：条目顶部对齐为 0，不允许负偏移。 */
        const val OFFSET_MIN_PIXELS: Int = 0

        /** 初始态：无锚点。 */
        val Initial: ScrollAnchorState = NoAnchor
    }
}

/**
 * 滚动锚点事件：状态机唯一入口。
 *
 * UI / 宿主只发事件、不直接改 [ScrollAnchorState]；事件分保存、恢复、落地确认、回顶四组。
 * 归约规则见 [io.legado.app.ui.main.ScrollAnchorKeeper]，归约器纯函数，不碰平台 / 网络 / Compose。
 */
sealed interface ScrollAnchorEvent {

    /**
     * 保存当前滚动位置。
     *
     * @param firstVisibleIndex 首可见条目索引
     * @param offsetPixels 条目顶部之上偏移像素
     * @param itemCount 当前在册条目数（空书架拒绝保存）
     * @param savedAtMillis 存盘时刻毫秒时间戳（宿主注入时钟）
     */
    data class Save(
        val firstVisibleIndex: Int,
        val offsetPixels: Int,
        val itemCount: Int,
        val savedAtMillis: Long,
    ) : ScrollAnchorEvent

    /**
     * 请求恢复：宿主上报当前在册条目数；归约器按当前列表判定命中 / 钳回。
     *
     * @param itemCount 恢复时在册条目数
     */
    data class Restore(val itemCount: Int) : ScrollAnchorEvent

    /** 恢复落地确认：恢复中 / 钳回态收口回已存锚点态，锚点保留以备再次回栈。 */
    object RestoreConfirmed : ScrollAnchorEvent

    /** 双击顶部回顶：旧锚点立即清空，进回顶中态。 */
    object ScrollToTop : ScrollAnchorEvent

    /** 回顶落地：回顶中态收口为无锚点。 */
    object TopReached : ScrollAnchorEvent
}
