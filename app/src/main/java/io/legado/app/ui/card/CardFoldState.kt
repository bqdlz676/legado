package io.legado.app.ui.card

/**
 * WB106 · 卡片正文折叠 / 展开状态机模型（ui/card 层纯 JVM 状态定义）。
 *
 * 职责边界：本件只管「卡片正文按行数阈值折叠、点击展开后按原可见行数恢复、展开态在列表滚动重放时
 * 按卡 id 不串卡」的快照与事件；不挂 Compose 手势、不读系统时钟、不持有正文文本与省略号渲染
 * （归宿主组件），不做分享卡几何裁切（归 core/quote/QuoteCardLayoutPlanner），不做气泡字数截断
 * （归 core/bubble/BubbleTruncator）。
 *
 * 纯 Kotlin：不 import android.* / androidx.* / io.legado.app.ui.*，普通 JVM 单测可直接构造与断言。
 */

/** 折叠 / 展开状态机阈值常量集中处；上层只引用本对象，不在实现里散落魔法数。 */
object CardFoldBudget {

    /**
     * 默认折叠行数阈值：正文可见行数上限；总行数严格大于此值才折叠，等于阈值仍落无需折叠。
     *
     * 兜底取值：`docs/落文-规格切片/切片-25-卡片设计规格.md` 12 类卡片条目（:18–:56）均只给卡片高度 /
     * 字号 / 点击进 Sheet 展开（:42），未给列表内联折叠的行数阈值；`docs/落文-设计规格.md` 卡片条目亦无
     * 内联折行口径。对齐气泡正文「2~3 行解释」上限（`docs/落文-规格切片/切片-02-气泡协议.md:6`）取 3 行；
     * B 段若规格补内联折叠行数，只改本常量。
     */
    const val DEFAULT_FOLD_LINES: Int = 3
}

/** 拒绝原因码；卡 id 空白 / 总行数为负 / 折叠行数非正各占一档，不共用一条笼统失败。 */
enum class CardFoldRejectReason {

    /** 卡 id 空白（空串或纯空白），无法按卡稳定归位，折叠态会在列表滚动时串卡。 */
    BLANK_CARD_ID,

    /** 正文总行数为负；行数是非负计数，负值不进入折叠判定。 */
    NEGATIVE_TOTAL_LINES,

    /** 折叠（可见）行数非正（≤0）；可见行数必须为正整数，否则无从截断。 */
    NON_POSITIVE_FOLD_LINES,
}

/**
 * 卡片内容模型：卡 id、正文总行数、当前是否展开。
 *
 * @property cardId 卡片稳定标识；同一张卡滚动复用前后 id 不变，状态据此归位。
 * @property totalLines 正文总行数（非负；非法值由机器落拒绝态，不进本模型）。
 * @property isExpanded 当前是否展开；true = 全量上屏，false = 按可见行数折叠。
 */
data class CardFoldModel(
    val cardId: String,
    val totalLines: Int,
    val isExpanded: Boolean,
)

/**
 * 卡片折叠 / 展开结论（sealed 四分支；拒绝态带原因码与非空定位说明，禁 null 兜底）。
 *
 * 上层 `when(state)` 须穷尽四分支，不允许把任一结论读成默认折叠或空占位。
 */
sealed class CardFoldState {

    /**
     * 已折叠：正文超过行数阈值，只上屏 [visibleLines] 行；[hiddenLines] 为被隐藏行数，
     * 恒为 [totalLines]−[visibleLines]，不显式置 0 静默。
     *
     * @property cardId 卡片稳定标识。
     * @property totalLines 正文总行数。
     * @property visibleLines 折叠态可见行数（即折叠行阈值）。
     * @property hiddenLines 被隐藏行数 = 总行数 − 可见行数，展开时据此回报。
     * @property foldLines 折叠行阈值快照；收起回折叠时按原可见行数恢复，不另猜。
     */
    data class Folded(
        val cardId: String,
        val totalLines: Int,
        val visibleLines: Int,
        val hiddenLines: Int,
        val foldLines: Int,
    ) : CardFoldState()

    /**
     * 已展开：正文全量上屏；[hiddenLines] 保留展开前被隐藏的行数，收起回折叠时据此定位，不丢弃折叠上下文。
     *
     * @property cardId 卡片稳定标识。
     * @property totalLines 正文总行数（展开态上屏行数）。
     * @property hiddenLines 展开前被隐藏行数；收起后回到折叠态仍按此差值复原。
     * @property foldLines 折叠行阈值快照，收起时恢复为该可见行数。
     */
    data class Expanded(
        val cardId: String,
        val totalLines: Int,
        val hiddenLines: Int,
        val foldLines: Int,
    ) : CardFoldState()

    /**
     * 无需折叠：总行数未达（含等于）行数阈值，正文本就全量上屏；点展开不改变本态。
     *
     * @property cardId 卡片稳定标识。
     * @property totalLines 正文总行数。
     * @property foldLines 折叠行阈值快照，供上层核对口径。
     */
    data class NoFold(
        val cardId: String,
        val totalLines: Int,
        val foldLines: Int,
    ) : CardFoldState()

    /**
     * 拒绝：输入未通过校验，未写入折叠快照；拒绝前状态原样保留，改输入后可直接重试。
     *
     * @property reason 拒绝原因码。
     * @property detail 非空定位说明，带实际非法值与阈值口径，供上层留痕。
     * @property stateBefore 拒绝前快照；归约后从该态继续，无前快照时为 null。
     */
    data class Rejected(
        val reason: CardFoldRejectReason,
        val detail: String,
        val stateBefore: CardFoldState?,
    ) : CardFoldState()

    /** 当前内容模型；拒绝态回退到拒绝前快照再取，无前快照时返回 null。 */
    val model: CardFoldModel?
        get() = when (this) {
            is Folded -> CardFoldModel(cardId, totalLines, isExpanded = false)
            is Expanded -> CardFoldModel(cardId, totalLines, isExpanded = true)
            is NoFold -> CardFoldModel(cardId, totalLines, isExpanded = false)
            is Rejected -> stateBefore?.model
        }

    /**
     * 被隐藏行数：折叠 / 展开态携带实际差值；无需折叠态显式为 0；拒绝态回退到前快照取值。
     * 隐藏行数不允许静默缺省，上层据此判断是否需要「展开 N 行」入口。
     */
    val hiddenLineCount: Int
        get() = when (this) {
            is Folded -> hiddenLines
            is Expanded -> hiddenLines
            is NoFold -> 0
            is Rejected -> stateBefore?.hiddenLineCount ?: 0
        }

    companion object {

        /** 初始空态：尚未绑定任何卡片；首个 [CardFoldEvent.Bind] 落正式结论。 */
        val Initial: CardFoldState = NoFold(
            cardId = "",
            totalLines = 0,
            foldLines = CardFoldBudget.DEFAULT_FOLD_LINES,
        )
    }
}

/**
 * 折叠 / 展开事件：状态机唯一入口；宿主只发事件、不直接改 [CardFoldState]。
 * 归约规则见 `CardFoldMachine`，纯函数，不碰平台 / 网络 / Compose。
 */
sealed interface CardFoldEvent {

    /**
     * 绑定：卡片进入视图 / 行数刷新时上报卡 id 与正文总行数；先校验合法性，再按行数阈值出初始折叠结论。
     *
     * @param cardId 卡片稳定标识；空白（空串 / 纯空白）落 [CardFoldRejectReason.BLANK_CARD_ID]。
     * @param totalLines 正文总行数；负值落 [CardFoldRejectReason.NEGATIVE_TOTAL_LINES]。
     * @param foldLines 折叠可见行数阈值；≤0 落 [CardFoldRejectReason.NON_POSITIVE_FOLD_LINES]，
     * 缺省取 [CardFoldBudget.DEFAULT_FOLD_LINES]。
     */
    data class Bind(
        val cardId: String,
        val totalLines: Int,
        val foldLines: Int = CardFoldBudget.DEFAULT_FOLD_LINES,
    ) : CardFoldEvent

    /** 展开事件：折叠态回到全量正文并回报隐藏行数；已展开态重复展开幂等；无需折叠态原样返回。 */
    object Expand : CardFoldEvent

    /** 收起事件：展开态回到原可见行数的折叠态；已折叠 / 无需折叠态原样返回。 */
    object Collapse : CardFoldEvent
}
