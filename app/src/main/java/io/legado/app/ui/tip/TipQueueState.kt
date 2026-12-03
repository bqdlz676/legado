package io.legado.app.ui.tip

/**
 * 操作提示排队 · 同屏条数上限裁决状态机（纯 Kotlin，零 android / androidx 依赖）。
 *
 * 为什么独立成件：排队 / 合并 / 超时丢弃 / 连续重复抑制四类规则与 Compose 呈现拆开，
 * 状态类型先钉死，规划器只消费本件；后续接提示宿主层或换队列实现都不动类型面。
 *
 * 〔四条语义口径〕
 * 1. 同屏条数上限：上屏集合未达 [TipArrival.visibleCap] 时新提示当场弹出；满员则入等待队列尾部。
 * 2. 同文案合并计次：上屏或等待队列已有同文案条目时不新增条目，原条目计次 +1。
 * 3. 排队超时丢弃：等待队列中年龄超过 [TipArrival.ttlMs] 的条目在本次裁决前清出，上屏集合不做超时裁剪。
 * 4. 连续同条不重复弹：上一条已弹出提示的文案与本次相同，本次抑制，不重复上屏。
 *
 * 〔纯 JVM 口径〕不可变数据 + sealed 封闭分支；空白文案 / 负上限 / 负超时窗口 / 负参考时刻
 * 各带显式原因码落拒绝态，禁 `null` 兜底、禁默认值静默降级、禁空白态。时刻与上限全部由入参
 * 注入，本件不读时钟、不做 IO、不持有可变状态。
 */

/**
 * 队列内提示条目（不可变纯数据；规划器不改入参条目）。
 *
 * @property id 条目稳定标识；由调用方分配，规划器不生成序号
 * @property text 提示文案；合法条目文案非空白，空白闸在规划器入口收口
 * @property enqueuedAtMs 入队时刻（毫秒时间戳，Long）；由调用方注入，规划器不取时钟
 * @property repeatCount 同文案已合并计次；首入队为 1，每合并一次 +1
 */
data class QueuedTip(
    val id: Long,
    val text: String,
    val enqueuedAtMs: Long,
    val repeatCount: Int,
)

/**
 * 上一条已弹出提示的留痕；无历史记录用 [None]，不以 `null` 表达「没有上一条」。
 *
 * 连续同条抑制只看最近一条：更早的历史文案不参与本次判定。
 */
sealed interface TipLastShown {

    /** 无上一条留痕：首次提示或队列已全清，不触发连续重复抑制。 */
    data object None : TipLastShown

    /**
     * 已有上一条弹出记录。
     *
     * @property text 上一条文案；与本次文案逐字相等才判连续重复
     * @property repeatCount 上一条当时的合并计次，留痕备查，规划器不据此改写
     */
    data class Shown(
        val text: String,
        val repeatCount: Int,
    ) : TipLastShown
}

/**
 * 队列快照（不可变；规划入口只读不改）。
 *
 * @property visible 当前上屏提示集合；顺序即上屏次序，规划器不重排
 * @property waiting 等待队列；队尾为最新入队，超时清理与合并按本列表口径处理
 * @property lastShown 上一条已弹出提示留痕，供连续同条抑制判定
 */
data class TipQueueSnapshot(
    val visible: List<QueuedTip>,
    val waiting: List<QueuedTip>,
    val lastShown: TipLastShown,
)

/**
 * 本次到达的新提示与裁决参数（值对象；时刻 / 上限 / 超时窗口全部入参注入）。
 *
 * @property id 新提示稳定标识；与既有条目 id 重复时由调用方保证唯一，规划器不查重 id
 * @property text 提示文案；空白（含纯空白字符）落 [TipDecision.Rejected]
 * @property nowMs 本次裁决参考时刻（毫秒，Long）；规划器自身不读时钟，负时刻落拒绝态
 * @property visibleCap 同屏条数上限；`<0` 非法落拒绝态，`0` 为确定序：不弹出，新提示入等待队列
 * @property ttlMs 等待队列超时窗口（毫秒，Long）；等待年龄超过该值即丢弃，负窗口落拒绝态
 */
data class TipArrival(
    val id: Long,
    val text: String,
    val nowMs: Long,
    val visibleCap: Int,
    val ttlMs: Long,
)

/** 合并命中位置：同文案条目当前在上屏集合还是等待队列。 */
enum class TipMatchLocation {

    /** 命中上屏集合：合并后条目留在上屏，不占用新槽位。 */
    VISIBLE,

    /** 命中等待队列：合并后条目留在等待队列，不追加新条目。 */
    WAITING,
}

/** 拒绝原因码；六类边界各占一档，不共用一条笼统失败。 */
enum class TipRejectReason {

    /** 文案为空串或纯空白：无法上屏也无法做同文案合并键，拒绝入队。 */
    BLANK_TEXT,

    /** 同屏上限为负：零上限是合法确定序，负上限没有可解释语义，拒绝。 */
    INVALID_CAP,

    /** 排队超时窗口为负：负窗口会把所有条目立即判超时，拒绝入参。 */
    NEGATIVE_TTL_MS,

    /** 参考时刻为负：毫秒时间戳不允许为负，拒绝入参。 */
    NEGATIVE_CLOCK_MS,
}

/**
 * 排队裁决封闭结论：弹出 / 排队 / 合并 / 连续抑制 / 拒绝五分支互斥；
 * 调用方 `when(decision)` 须穷尽五分支，不允许把任一结论读成默认空列表或 `null` 兜底。
 */
sealed interface TipDecision {

    /**
     * 当场弹出：上屏集合有空位，新提示加入上屏尾部。
     *
     * @property tip 本次弹出的条目（计次 1）
     * @property visible 裁决后的上屏集合（既有条目次序不变，新条目居尾）
     * @property waiting 裁决后的等待队列（已清超时条目）
     * @property staleDropped 本次裁决前被超时丢弃的等待条目；无丢弃为空列表
     */
    data class Popped(
        val tip: QueuedTip,
        val visible: List<QueuedTip>,
        val waiting: List<QueuedTip>,
        val staleDropped: List<QueuedTip>,
    ) : TipDecision

    /**
     * 入等待队列：上屏已满（含上限为 0 的确定序），新提示排在等待队列尾部。
     *
     * @property tip 本次入队的条目（计次 1）
     * @property visible 裁决后的上屏集合；上限为 0 时保持调用方给定内容，规划器不裁上屏
     * @property waiting 裁决后的等待队列（已清超时条目，新条目居尾）
     * @property staleDropped 本次裁决前被超时丢弃的等待条目；无丢弃为空列表
     * @property capZero 是否因上限为 0 而无法上屏；`false` 表示满员排队
     */
    data class Queued(
        val tip: QueuedTip,
        val visible: List<QueuedTip>,
        val waiting: List<QueuedTip>,
        val staleDropped: List<QueuedTip>,
        val capZero: Boolean,
    ) : TipDecision

    /**
     * 同文案合并：上屏或等待队列已有同文案条目，不新增条目，原条目计次 +1。
     *
     * @property matchedId 被合并条目的稳定标识，供接线层回查
     * @property text 合并文案（与被合并条目逐字相等）
     * @property location 命中位置：上屏集合或等待队列
     * @property repeatCount 合并后的新计次（原计次 +1）
     * @property visible 裁决后的上屏集合；命中等待队列时原样保留
     * @property waiting 裁决后的等待队列；命中上屏集合时为清超时后的队列
     * @property staleDropped 本次裁决前被超时丢弃的等待条目；无丢弃为空列表
     */
    data class Merged(
        val matchedId: Long,
        val text: String,
        val location: TipMatchLocation,
        val repeatCount: Int,
        val visible: List<QueuedTip>,
        val waiting: List<QueuedTip>,
        val staleDropped: List<QueuedTip>,
    ) : TipDecision

    /**
     * 连续同条抑制：上一条已弹出提示与本次文案相同，本次不重复上屏，也不入队 / 不计次。
     *
     * @property text 被抑制的文案
     * @property reason 抑制依据留痕（非空短句，可回源是连续重复口径）
     * @property visible 裁决后的上屏集合（未因本次抑制改动）
     * @property waiting 裁决后的等待队列（已清超时条目）
     * @property staleDropped 本次裁决前被超时丢弃的等待条目；无丢弃为空列表
     */
    data class SuppressedConsecutive(
        val text: String,
        val reason: String,
        val visible: List<QueuedTip>,
        val waiting: List<QueuedTip>,
        val staleDropped: List<QueuedTip>,
    ) : TipDecision

    /**
     * 拒绝态：非法入参，不补默认结论、不造占位条目，原因留痕交上层修来源数据。
     *
     * @property reason 拒绝原因码
     * @property detail 非空定位说明，带实际入参值，供上层留痕
     */
    data class Rejected(
        val reason: TipRejectReason,
        val detail: String,
    ) : TipDecision
}
