package io.legado.app.core.host.reviewpanel

/**
 * 评论面板状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明自己的
 * 事件、标记与状态枚举，不引用同批另外两包（bookdetailpane / authorpage）。
 *
 * 主线：评论装载、筛选与排序收口在
 * [io.legado.app.core.host.reviewpanel.ReviewPanelHost]，外部只消费不可变 [ReviewState]。
 */

/** 空内容占位：评论正文为空白时界面显示本串。 */
const val CONTENT_PLACEHOLDER = "该读者未写内容"

/** 评论情感倾向；最终以 stars 推导值为准，外部传入值仅作对照。 */
enum class Sentiment {
    POSITIVE,
    NEUTRAL,
    NEGATIVE,
}

/**
 * 单条读者评论。
 *
 * @property id 评论唯一标识。
 * @property user 读者昵称。
 * @property stars 星级，归一化后落在 [1,5]。
 * @property content 评论正文；空白兜底 [CONTENT_PLACEHOLDER]。
 * @property sentiment 归一化后的情感倾向（由 stars 推导）。
 */
data class Review(
    val id: String,
    val user: String,
    val stars: Int,
    val content: String,
    val sentiment: Sentiment,
)

/**
 * 评论面板不可变快照。
 *
 * @property reviews 归一化后的评论全量；可见筛选 / 排序由 Host 读取时施加。
 * @property filter 情感筛选；null 表示不过滤。
 * @property sortByStars 是否按星级排序；开启时降序，同星按正文长度升序。
 */
data class ReviewState(
    val reviews: List<Review>,
    val filter: Sentiment?,
    val sortByStars: Boolean,
)

/** 事件封闭集合：动作只经此进入 Host，不允许外部就地改 [ReviewState]。 */
sealed interface ReviewEvent {
    /** 评论列表装载完成；星级钳制、情感推导、空内容占位在此归一化。 */
    data class DataReady(val list: List<Review>) : ReviewEvent

    /** 数据缺失；已有评论时进 Failed 并保留，无评论时进 Empty。 */
    data class DataMissing(val reason: String) : ReviewEvent

    /** 设置情感筛选；null 表示清空筛选。 */
    data class SetFilter(val sentiment: Sentiment?) : ReviewEvent

    /** 开关星级排序。 */
    data class SetSortByStars(val on: Boolean) : ReviewEvent

    /** 复位到初始空快照；累计统计不清零。 */
    data object Reset : ReviewEvent
}

/** 事件处置标记：最近一次事件被 Host 如何收口。 */
enum class ReviewMark {
    /** 常规落账。 */
    PLAIN,

    /** 事件被拒绝（本包预留，恒 PLAIN 收口）。 */
    REJECTED,

    /** 星级越界已钳到 [1,5]。 */
    CLAMPED,

    /** 情感倾向以推导值为准，覆盖外部传入值。 */
    DERIVED,

    /** 正文为空已落占位。 */
    FALLBACK,

    /** 结果按星级 / 正文长度确定性排序。 */
    ORDERED,
}

/** 宿主显式状态：Ready / Degraded（有 clamped / derived / fallback）/ Empty（无评论）/ Failed（数据缺失且已有评论）。 */
enum class ReviewStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
