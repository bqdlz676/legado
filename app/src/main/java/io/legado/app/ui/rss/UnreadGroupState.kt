package io.legado.app.ui.rss

/**
 * 订阅未读计数与分组链路的 sealed 状态、事件、分组桶快照与阈值定义（纯 Kotlin，不碰平台 / 视图类型）。
 *
 * 为什么存在：订阅源按分组聚合未读数，出口分「无未读 / 有未读 / 超上限截断 / 计数非法 / 失败」。
 * 若用一个可空 map 加一个 Int 计数，负数、未知组、空键、超量截断都会藏进默认值兜底；本件把每个出口
 * 钉成 sealed 分支，分组计数表、总计、截断标记与原因码随态携带，消费方按态穷尽，禁 `null` 兜底、
 * 禁静默降级。
 *
 * 〔分工〕本件只定义状态、事件、快照与阈值；台账迁移规则见 [UnreadCounter]。
 */

/**
 * 未读计数集中阈值：魔法数只在此处出现一次，改口径只改本对象，调用方与测试都回源这里。
 */
object UnreadLimits {

    /**
     * 未读数展示上限（角标封顶档）；单桶或总计超过此值时展示口径封顶为 [MAX_UNREAD_DISPLAY]，
     * 文案拼「+」并置截断标记，台账内部仍保留完整未读数，不静默丢计数。
     *
     * 〔W21 锚点〕规格切片 `docs/落文-规格切片/` 全目录检索无 RSS / 订阅未读角标条数上限条目：
     * 切片-10 书架页、切片-25 卡片设计规格只定阅读进度竖线（已读朱砂 / 未读云灰），不定角标计数；
     * 兜底取通用角标惯例 99（超过显示「99+」），待规格件确认后回源改一处。
     */
    const val MAX_UNREAD_DISPLAY: Int = 99

    /**
     * 默认分组键：源未挂任何分组标签时归入的兜底桶；空白分组标签归一到此键，不落空白桶。
     */
    const val DEFAULT_GROUP_KEY: String = "__default__"
}

/**
 * 单个分组的未读聚合快照：分组键、组内源数、未读数（台账完整口径，未做展示截断）。
 *
 * @property key 分组键（标签归一形式；默认桶见 [UnreadLimits.DEFAULT_GROUP_KEY]）
 * @property sourceCount 该组内登记的订阅源数（去重口径）
 * @property unreadCount 该组未读条数（组内源未读数之和）
 * @property capped `true` 表示该桶未读数超 [UnreadLimits.MAX_UNREAD_DISPLAY]，展示需封顶并标截断
 */
data class UnreadGroupBucket(
    val key: String,
    val sourceCount: Int,
    val unreadCount: Int,
    val capped: Boolean,
)

/** 状态原因码：与 sealed 分支一一对应，供上层按码分支提示，不靠匹配字符串猜状态。 */
enum class UnreadReasonCode {
    /** 无未读：初始态或全部已读后，分组表为空。 */
    NO_UNREAD,

    /** 有未读：分组计数表与总计随态携带，未超展示上限。 */
    HAS_UNREAD,

    /** 超上限截断：未读总量超展示上限，封顶并显式标记截断。 */
    CAPPED,

    /** 计数非法：入参或推导结果越界，带细分原因码与说明。 */
    INVALID,

    /** 失败：操作链路异常，带细分失败码与说明；既有分组表原样保留。 */
    FAILED,
}

/** 计数非法细分码：入参 / 推导越界的可归类出口；未归类落 [OTHER]。 */
enum class UnreadInvalidCode {
    /** 计数推导结果为负（守卫触发，不写回负数台账）。 */
    NEGATIVE_COUNT,

    /** 操作落在台账中不存在的分组键。 */
    UNKNOWN_GROUP,

    /** 分组键为空白串（归一前显式拒绝，不落空白桶）。 */
    BLANK_GROUP_KEY,

    /** 操作落在台账中未登记的订阅源，或源标识为空白。 */
    UNKNOWN_SOURCE,

    /** 跨组移动的起止组相同，属非法自转移。 */
    SAME_GROUP_MOVE,

    /** 其余未归类非法入参。 */
    OTHER,
}

/** 失败细分码：操作链路异常的可归类出口；未归类落 [OTHER]。 */
enum class UnreadFailureCode {
    /** 分组重命名目标键与既有分组冲突，未覆盖既有组计数。 */
    GROUP_CONFLICT,

    /** 订阅源标识冲突 / 归属不一致。 */
    SOURCE_CONFLICT,

    /** 其余未归类失败。 */
    OTHER,
}

/**
 * 未读分组台账（内部聚合记录）：源未读数每源一份，源-组归属表随源携带；
 * 同一源挂多组不在本表复制第二份计数。台账不可变，迁移产出新台账，不改入参。
 *
 * @property sourceUnread 源标识 -> 未读条数（去重口径，每源一条）
 * @property sourceGroups 源标识 -> 所属分组键集合
 * @property sourceGroupUnread 源标识 ->（分组键 -> 该组内未读条数）；按组台账，删组 / 跨组移动按份扣减
 */
data class UnreadLedger(
    val sourceUnread: Map<String, Int> = emptyMap(),
    val sourceGroups: Map<String, Set<String>> = emptyMap(),
    val sourceGroupUnread: Map<String, Map<String, Int>> = emptyMap(),
)

/**
 * 未读分组链路状态（sealed 五态；调用方按原因码 / 按分支穷尽，禁 `null` 兜底、禁静默降级）。
 */
sealed interface UnreadGroupState {

    /** 状态原因码；与本分支一一对应。 */
    val reasonCode: UnreadReasonCode

    /** 无未读：初始态或全部已读后；分组表恒为空，未读总计恒为 0。 */
    data object NoUnread : UnreadGroupState {
        override val reasonCode: UnreadReasonCode = UnreadReasonCode.NO_UNREAD
    }

    /**
     * 有未读：携带分组计数表与总计，未超展示上限。
     *
     * @property buckets 分组计数表（键 -> 桶快照）；空表只在无未读态出现
     * @property totalUnread 未读总计（分组求和口径：各桶未读数之和）
     * @property distinctUnreadSources 未读源去重数；同一源挂多组只计一次
     * @property totalSources 台账登记源总数（去重口径）
     */
    data class HasUnread(
        val buckets: Map<String, UnreadGroupBucket>,
        val totalUnread: Int,
        val distinctUnreadSources: Int,
        val totalSources: Int,
    ) : UnreadGroupState {
        override val reasonCode: UnreadReasonCode = UnreadReasonCode.HAS_UNREAD
    }

    /**
     * 超上限截断：未读总量（或某桶）超 [UnreadLimits.MAX_UNREAD_DISPLAY]；展示口径封顶并标截断，
     * 台账完整分组表仍随态保留，不静默丢计数。
     *
     * @property buckets 分组计数表（完整口径；超量桶 [UnreadGroupBucket.capped] 为 true）
     * @property totalUnread 未读总计（分组求和口径，台账完整值，未封顶）
     * @property distinctUnreadSources 未读源去重数；同一源挂多组只计一次
     * @property totalSources 台账登记源总数（去重口径）
     * @property cappedGroups 超展示上限的分组键集合；总计超限时含被封顶的桶键
     */
    data class Capped(
        val buckets: Map<String, UnreadGroupBucket>,
        val totalUnread: Int,
        val distinctUnreadSources: Int,
        val totalSources: Int,
        val cappedGroups: Set<String>,
    ) : UnreadGroupState {
        override val reasonCode: UnreadReasonCode = UnreadReasonCode.CAPPED
    }

    /**
     * 计数非法：入参 / 推导越界；不写回负数或空白台账，保留迁移前分组表快照。
     *
     * @property invalidCode 细分非法码
     * @property reason 可展示的非法原因说明
     * @property retainedBuckets 迁移前分组表快照；迁移前无台账时为空表
     */
    data class Invalid(
        val invalidCode: UnreadInvalidCode,
        val reason: String,
        val retainedBuckets: Map<String, UnreadGroupBucket>,
    ) : UnreadGroupState {
        override val reasonCode: UnreadReasonCode = UnreadReasonCode.INVALID
    }

    /**
     * 失败：操作链路异常；细分失败码与说明随态携带，既有分组表快照原样保留。
     *
     * @property failureCode 细分失败类别
     * @property reason 可展示的失败说明
     * @property retainedBuckets 失败前分组表快照；失败前无台账时为空表
     */
    data class Failed(
        val failureCode: UnreadFailureCode,
        val reason: String,
        val retainedBuckets: Map<String, UnreadGroupBucket>,
    ) : UnreadGroupState {
        override val reasonCode: UnreadReasonCode = UnreadReasonCode.FAILED
    }
}

/**
 * 未读分组链路事件（sealed 七类：新条到达、标记已读、全部已读、分组重命名、分组删除、跨组移动、复位）。
 */
sealed interface UnreadGroupEvent {

    /**
     * 新条到达：某源在某组未读 +1；源未登记时按归属登记，重复到达按幂等累加。
     *
     * @property sourceId 订阅源稳定标识
     * @property groupKey 所属分组键；空白键归一到默认桶
     */
    data class ArticleArrived(
        val sourceId: String,
        val groupKey: String,
    ) : UnreadGroupEvent

    /**
     * 标记已读：某源在某组未读 -1；重复标记幂等，已为 0 不再下扣，不落负数。
     *
     * @property sourceId 订阅源稳定标识
     * @property groupKey 所属分组键；空白键归一到默认桶
     */
    data class ArticleRead(
        val sourceId: String,
        val groupKey: String,
    ) : UnreadGroupEvent

    /** 全部已读：清空所有分组未读计数，源归属表保留。 */
    data object MarkAllRead : UnreadGroupEvent

    /**
     * 分组重命名：旧组计数与源归属整体搬到新组，计数保留；目标键已存在落失败态不覆盖。
     *
     * @property oldKey 原分组键
     * @property newKey 新分组键
     */
    data class RenameGroup(
        val oldKey: String,
        val newKey: String,
    ) : UnreadGroupEvent

    /**
     * 分组删除：连同该组计数与组内源归属一并移除；源在其他组的归属不受影响。
     *
     * @property groupKey 待删除分组键
     */
    data class RemoveGroup(
        val groupKey: String,
    ) : UnreadGroupEvent

    /**
     * 跨组移动：源从旧组原子转移到新组，未读计数随源走；旧组不留副本，新组不重复登记。
     *
     * @property sourceId 订阅源稳定标识
     * @property fromGroup 原分组键
     * @property toGroup 目标分组键
     */
    data class MoveSource(
        val sourceId: String,
        val fromGroup: String,
        val toGroup: String,
    ) : UnreadGroupEvent

    /** 复位：清空台账与分组表，回到无未读初始态。 */
    data object Reset : UnreadGroupEvent
}
