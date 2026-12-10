package io.legado.app.core.shelf

/**
 * 书架分组计数与摘要状态机的模型层：书目条目 / 分组摘要 / sealed 状态与事件封闭集合。
 *
 * 为什么存在：书架按分组展示时，每组要挂「书目数 / 未读数 / 最近阅读时间」三项摘要；
 * 这条聚合口径是零平台依赖的纯规则，视觉层只读本件输出的快照去绘制，内核不碰 View / Canvas。
 *
 * 〔分工边界〕
 * - 本件只做：按分组聚合书目数、未读数、组内最近阅读时间，产出分组摘要集。
 * - 不做：分组归类规则归 [ShelfGroupPolicy]，折叠记忆归 [ShelfGroupFoldState]，
 *   排序归 [ShelfOrderPolicy]，书目生命周期归 [ShelfState]；本件不反向依赖它们的私有符号。
 * - 别域对照：单本书的状态角标裁决归 `core/badge/BookStateBadge.kt`，订阅流未读台账归
 *   `app/ui/rss/UnreadCounter.kt`（rss 域，不在本件复用其台账口径）。
 *
 * 〔规格回源〕`docs/落文-规格切片/切片-10-书架页.md:11` 只定义进度线配色
 * （朱砂=已读 / 云灰=未读），`切片-25-卡片设计规格.md:19` 只定义进度竖线样式；
 * 切片未给分组计数、未读判定与进度区间条文，下列进度区间 / 已读阈值均为**兜底口径**，
 * 取值理由逐条写在 [ShelfGroupSummaryLimits] 常量 KDoc；规格补出条文后只改常量表。
 *
 * 〔边界口径〕sealed 结果态，禁 `null`、禁抛异常、禁静默降级：
 * - 空书目表 → [ShelfGroupSummaryState.EmptyShelf]；
 * - 负时间戳 / 进度越界 / 组内重复书目 id → [ShelfGroupSummaryState.Rejected]，带原因码与涉案 id；
 * - 空白组键不拒收、不丢弃：回落 [ShelfGroupSummaryLimits.UNGROUPED_KEY] 桶并在摘要中计数回报。
 *
 * 〔纯函数承诺〕聚合器不读系统时钟、不联网、不持有可变状态；同输入两次调用结论逐字段一致，
 * 输出顺序按组键字典序稳定排序，不依赖哈希序。
 */
object ShelfGroupSummaryLimits {

    /** 兜底：进度百分比下限（含）；小于 [PROGRESS_PERCENT_MIN] 落进度越界拒绝。
     *  理由：切片以进度比例区分已读 / 未读，百分比口径下限取 0，与既有 `ShelfBookEntry.progress`
     *  的 0f 起点对齐，只是量纲改百分制。改口径只改本常量。 */
    const val PROGRESS_PERCENT_MIN: Int = 0

    /** 兜底：进度百分比上限（含）；大于 [PROGRESS_PERCENT_MAX] 落进度越界拒绝。
     *  理由：百分比天然上界 100，与 `PROGRESS_PERCENT_MIN` 构成闭区间 [0,100]。 */
    const val PROGRESS_PERCENT_MAX: Int = 100

    /** 兜底：视为已读完的进度阈值；进度百分比等于本值按已读，小于本值按未读。
     *  理由：切片未给「读完」进度条文，按日常口径 100% 即读完；进度 = 0 仍属未读。 */
    const val FINISHED_PROGRESS_PERCENT: Int = 100

    /** 空白组键回落桶键；取值与 [ShelfGroupPolicy.GROUP_UNGROUPED]（"未分组"）对齐，
     *  保证书架各件对未分组桶的展示名逐字一致。 */
    const val UNGROUPED_KEY: String = ShelfGroupPolicy.GROUP_UNGROUPED
}

/**
 * 分组摘要聚合的拒绝原因码封闭集合。
 *
 * 为什么用枚举码而不是自由文案：拒绝分支要被接入层逐字对账 / 埋点 / 单测断言，
 * 文案可改，原因码必须稳定；细节串进 [ShelfGroupSummaryState.Rejected.detail]，码本身不散落魔法字符串。
 */
enum class ShelfSummaryRejectReason {

    /** 组键空白。注意：本件聚合路径不产出本码——空白组键回落未分组桶并计数回报，不拒收、不丢弃；
     *  本码封闭保留，供接入层选择严格策略（空白键直接拒收）时复用，避免后续再扩枚举。 */
    BLANK_GROUP_KEY,

    /** 最近阅读时间戳为负数；时间戳口径为 epoch 毫秒，负值属非法台账，显式拒绝交上层修时间。 */
    NEGATIVE_TIMESTAMP,

    /** 进度百分比不在 [ShelfGroupSummaryLimits.PROGRESS_PERCENT_MIN] ..
     *  [ShelfGroupSummaryLimits.PROGRESS_PERCENT_MAX] 闭区间；不落截断默认值。 */
    PROGRESS_OUT_OF_RANGE,

    /** 同一规范化组键内出现重复书目 id；重复条目不合并、不静默去重，拒绝并带涉案 id。 */
    DUPLICATE_BOOK_ID,
}

/**
 * 分组摘要书目条目（不可变快照）：聚合器的唯一输入面。落库 / 网络层在此之上拼装，本件不反向依赖它们。
 *
 * @property bookId 书目稳定标识；组内重复由聚合器按规范化组键判重并拒绝
 * @property groupKey 分组键；空白（纯空格 / 空串）回落未分组桶并在摘要中计数回报
 * @property read 显式已读标记；与进度 = 100 任一成立即按已读处理
 * @property lastReadAt 最近阅读时间戳（epoch 毫秒）；null = 从未阅读；负值落负时间戳拒绝
 * @property progressPercent 进度百分比 [0,100]；null = 进度未知（按未读兜底）；越界落进度拒绝
 */
data class ShelfGroupSummaryEntry(
    val bookId: String,
    val groupKey: String,
    val read: Boolean,
    val lastReadAt: Long?,
    val progressPercent: Int?,
)

/**
 * 单组聚合摘要（不可变快照）：内核输出面，视觉层只据此呈现组头计数与最近阅读时间。
 *
 * @property groupKey 规范化后组键；未分组桶取 [ShelfGroupSummaryLimits.UNGROUPED_KEY]
 * @property bookCount 组内书目数（含回落进未分组桶的条目）
 * @property unreadCount 组内未读数；未读口径见 [ShelfGroupSummarizer]
 * @property lastReadAt 组内最近阅读时间最大值；全组无时间戳为 null，不是 0
 * @property absorbedBlankKeyCount 组内原始组键为空白、被回落进本桶的条目数；
 *  仅未分组桶可能非 0，用于回报「空白键没被静默丢弃」
 */
data class ShelfGroupSummary(
    val groupKey: String,
    val bookCount: Int,
    val unreadCount: Int,
    val lastReadAt: Long?,
    val absorbedBlankKeyCount: Int,
)

/**
 * 分组摘要状态封闭集合（不可变快照；一切聚合只走 [ShelfGroupSummarizer]）。
 *
 * 〔不可变承诺〕状态持有的摘要列表为快照副本；外部改原始列表不影响状态内列表，
 * 也不允许在状态上就地增删；派生新态由聚合器返回新实例。
 */
sealed interface ShelfGroupSummaryState {

    /**
     * 已汇总：书目表合法，分组摘要集随态携带。
     *
     * @property summaries 分组摘要列表，按组键字典序稳定排序；并列时不依赖输入哈希序
     * @property remappedBlankKeyCount 全表被回落进未分组桶的空白组键条目总数；
     *  与各摘要 [ShelfGroupSummary.absorbedBlankKeyCount] 之和一致
     */
    data class Summarized(
        val summaries: List<ShelfGroupSummary>,
        val remappedBlankKeyCount: Int,
    ) : ShelfGroupSummaryState

    /** 空书架：书目表为空，无分组可产出；不是错误态，接入层挂空态引导，禁空白屏。 */
    data object EmptyShelf : ShelfGroupSummaryState

    /**
     * 显式拒绝：非法条目被挡回，不静默忽略、不回退默认态。
     *
     * @property reason 拒绝原因码；文案细节不替代原因码
     * @property detail 人类可读的拒收细节，供提示与单测逐字断言
     * @property offendingBookId 涉案书目 id；负时间戳 / 进度越界 / 重复 id 时带上，无涉案 id 为 null
     * @property offendingGroupKey 涉案规范化组键；无涉案组键为 null
     */
    data class Rejected(
        val reason: ShelfSummaryRejectReason,
        val detail: String,
        val offendingBookId: String?,
        val offendingGroupKey: String?,
    ) : ShelfGroupSummaryState
}

/**
 * 分组摘要事件封闭集合；聚合器 reducer 只认本集合，视觉 / 接入层不得就地改状态。
 *
 * 事件命名对齐既有 [ShelfGroupFoldEvent] 体例：事件携带必要参数，不持有平台类型；
 * 组键为稳定字符串（口径同 [ShelfGroupPolicy]）。
 */
sealed interface ShelfGroupSummaryEvent {

    /** 提交一批书目条目；聚合器逐条校验后按组聚合，非法条目落 [ShelfGroupSummaryState.Rejected]。 */
    data class BooksSubmitted(val entries: List<ShelfGroupSummaryEntry>) : ShelfGroupSummaryEvent

    /** 复位：清空聚合记忆，回到空书架态；不保留旧摘要。 */
    data object Reset : ShelfGroupSummaryEvent
}
