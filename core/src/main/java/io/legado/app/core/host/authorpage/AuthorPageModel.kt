package io.legado.app.core.host.authorpage

/**
 * 作者主页状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明自己的
 * 事件、标记与状态枚举，不引用同批另外两包（bookdetailpane / reviewpanel）。
 *
 * 主线：作者资料装载、关注切换与重试收口在
 * [io.legado.app.core.host.authorpage.AuthorPageHost]，外部只消费不可变 [AuthorState]。
 */

/** 简介为空占位：bio 为 null 时界面显示本串。 */
const val BIO_PLACEHOLDER = "暂无简介"

/** 未关注（唯一合法关注态之一）。 */
const val FOLLOW_NONE = "NONE"

/** 已关注（唯一合法关注态之一）。 */
const val FOLLOW_FOLLOWING = "FOLLOWING"

/**
 * 作者资料。
 *
 * @property name 作者名。
 * @property bio 作者简介；null 由 Host 兜底为 [BIO_PLACEHOLDER]。
 * @property bookCount 著述计数；归一化后以实际 books 数量为准。
 * @property followState 关注态，仅允许 [FOLLOW_NONE] / [FOLLOW_FOLLOWING]。
 */
data class AuthorInfo(
    val name: String,
    val bio: String?,
    val bookCount: Int,
    val followState: String,
)

/**
 * 作者主页不可变快照。
 *
 * @property info 作者资料；无作者为 null。
 * @property books 作者名下作品名表。
 * @property loading 是否正在重试 / 装载；由事件驱动，不取系统时钟。
 */
data class AuthorState(
    val info: AuthorInfo?,
    val books: List<String>,
    val loading: Boolean,
)

/** 事件封闭集合：动作只经此进入 Host，不允许外部就地改 [AuthorState]。 */
sealed interface AuthorEvent {
    /** 数据装载完成；非法关注态回落 NONE，计数以 books.size 对账。 */
    data class DataReady(val info: AuthorInfo, val books: List<String>) : AuthorEvent

    /** 数据缺失；已有作者时进 Failed 并保留，无作者时进 Empty；开启重试资格。 */
    data class DataMissing(val reason: String) : AuthorEvent

    /** 关注 / 取关切换；无作者时被拒。 */
    data object ToggleFollow : AuthorEvent

    /** 重试；仅在 DataMissing 之后有效，否则被拒。 */
    data object Retry : AuthorEvent

    /** 复位到初始空快照；累计统计不清零。 */
    data object Reset : AuthorEvent
}

/** 事件处置标记：最近一次事件被 Host 如何收口。 */
enum class AuthorMark {
    /** 常规落账。 */
    PLAIN,

    /** 事件被拒绝（无作者 / 重试资格已耗尽等）。 */
    REJECTED,

    /** 关注态非法已回落 NONE。 */
    INVALID,

    /** bookCount 已与 books.size 对账归一。 */
    RECONCILED,

    /** 简介为空已落占位。 */
    FALLBACK,

    /** 关注态发生一次有效切换。 */
    TOGGLED,
}

/** 宿主显式状态：Ready / Degraded（有 invalid / reconciled）/ Empty（无作者）/ Failed（数据缺失且已有作者）。 */
enum class AuthorStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
