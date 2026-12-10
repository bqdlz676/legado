package io.legado.app.ui.rss

/**
 * RSS 订阅文章列表排序与置顶状态机的 sealed 状态、事件、文章快照与阈值定义
 * （纯 Kotlin，不碰平台 / 视图类型）。
 *
 * 为什么存在：文章列表要在「时间倒序 / 未读优先 / 置顶优先」三种口径间切换，且置顶在非纯时间口径下
 * 恒居最前。若把次序藏进 ViewModel 的可空字段，重复 id、负时间戳、非法键名这些脏数据会静默降级成
 * 默认排序；本件把每个出口钉成 sealed 分支，排序结果只携 id 序列，消费方按态穷尽，禁 `null` 兜底、
 * 禁静默降级、禁空白态。
 *
 * 〔分工〕本件只定义文章模型、排序键、状态、事件与集中阈值；比较与守卫规则见 [FeedOrderMachine]。
 * 已读判定归 [ReadMarkMachine]、未读计数归 [UnreadCounter]，本件只读快照字段，不翻转已读、不改计数。
 */

/**
 * 排序链路集中阈值：魔法数只在此处出现一次，改口径只改本对象，调用方与测试都回源这里。
 */
object FeedOrderLimits {

    /**
     * 时间戳合法下界：发布时间 epoch 毫秒，小于此值视为脏数据整批拒绝。
     *
     * 〔W21 锚点〕规格切片 `docs/落文-规格切片/` 全目录检索无 RSS 文章时间戳合法区间条目
     * （切片-10 书架页、切片-25 卡片设计规格只定阅读进度色态，不定时间戳区间）；仓内亦无 RSS
     * 文章时间戳既有常量。兜底取 0：epoch 毫秒非负是通用口径，负数时间戳无现实语义，待规格件确认
     * 后回源改一处。
     */
    const val MIN_PUBLISH_TIME: Long = 0L
}

/**
 * 订阅文章排序键枚举：时间倒序 / 未读优先 / 置顶优先。
 *
 * 为什么独立成枚举：键名与比较规则解耦，切换排序键只换枚举值；禁散落字符串键名，避免
 * 「time / TIME_DESC / 最新优先」混用导致次序漂移。
 */
enum class FeedOrderKey {

    /** 纯时间倒序：只按发布时间新者在前；置顶与已读状态不参与层级。 */
    TIME_DESC,

    /** 未读优先：置顶仍最前，置顶组与未置顶组内各自未读在前；组内再按时间倒序。 */
    UNREAD_FIRST,

    /** 置顶优先：置顶组恒在最前，组内与未置顶组内各自按时间倒序。 */
    PINNED_FIRST,
    ;

    companion object {
        /** 解析枚举名；大小写敏感，未知名返回 `null`（落 [FeedOrderState.Rejected] 非法键分支）。 */
        fun fromName(name: String?): FeedOrderKey? =
            values().firstOrNull { it.name == name }
    }
}

/**
 * 单篇订阅文章排序快照：稳定标识、发布时间、已读标记、置顶标记。只携纯数据字段，不挂视图对象、
 * 数据库实体或源引用。
 *
 * @property id 文章稳定标识（源链接或原始标识归一形式）；同批快照内不得重复，并列时作为最终兜底次序基准
 * @property publishTime 发布时间（epoch 毫秒）；不得小于 [FeedOrderLimits.MIN_PUBLISH_TIME]
 * @property isRead `true` 表示已读；未读优先口径下未读在前
 * @property isPinned `true` 表示置顶；非纯时间口径下置顶组恒居最前
 */
data class FeedOrderArticle(
    val id: String,
    val publishTime: Long,
    val isRead: Boolean,
    val isPinned: Boolean,
)

/** 拒绝细分码：与 [FeedOrderState.Rejected] 一一对应，供上层按码分支提示，不靠匹配字符串猜状态。 */
enum class FeedOrderRejectReason {

    /** 重复 id：同批快照内出现两个及以上相同标识；整批拒绝，不静默去重。 */
    DUPLICATE_ID,

    /** 时间戳负值：存在小于 [FeedOrderLimits.MIN_PUBLISH_TIME] 的发布时间；整批拒绝。 */
    NEGATIVE_TIME,

    /** 排序键非法：键名解析不到三键枚举内；整批拒绝，不静默回退默认键。 */
    INVALID_KEY,
}

/**
 * 排序链路状态（sealed 三态；调用方按分支穷尽，禁 `null` 兜底、禁静默降级）。
 */
sealed interface FeedOrderState {

    /**
     * 已排序：按当前排序键排出的文章 id 序列；为新列表，入参列表不被就地改写。
     *
     * @property orderedIds 排好序的文章 id 序列（与排序后文章一一对应，确定性次序，不依赖 hash 序）
     * @property key 本次排序实际采用的排序键
     */
    data class Sorted(
        val orderedIds: List<String>,
        val key: FeedOrderKey,
    ) : FeedOrderState

    /** 空列表：入参文章为空，无文章可排；不出空组壳、不造占位文章。 */
    data object EmptyList : FeedOrderState

    /**
     * 拒绝：入参被守卫挡回；不产出排序序列。
     *
     * @property reason 拒绝细分码
     * @property reasonText 可展示的拒绝原因说明（中文短句，可直接展示给上层核对）
     * @property duplicateIds 重复 id 清单（仅 [FeedOrderRejectReason.DUPLICATE_ID] 携带；原值不丢）
     * @property invalidKey 解析失败的原始键名（仅 [FeedOrderRejectReason.INVALID_KEY] 携带，原值保留备查）
     */
    data class Rejected(
        val reason: FeedOrderRejectReason,
        val reasonText: String,
        val duplicateIds: List<String> = emptyList(),
        val invalidKey: String? = null,
    ) : FeedOrderState
}

/**
 * 排序链路事件（sealed 两类：按键排序、切换排序键）。
 */
sealed interface FeedOrderEvent {

    /**
     * 按键排序：按指定排序键对文章快照出序。
     *
     * @property key 排序键枚举；非法键名入口见 [FeedOrderMachine.orderByName]
     */
    data class SortByKey(
        val key: FeedOrderKey,
    ) : FeedOrderEvent

    /**
     * 切换排序键：在同一文章快照上换键重排；幂等——同快照同键两次调用结论逐字段一致。
     *
     * @property key 切换后的排序键枚举
     */
    data class SwitchKey(
        val key: FeedOrderKey,
    ) : FeedOrderEvent
}
