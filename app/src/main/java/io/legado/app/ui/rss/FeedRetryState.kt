package io.legado.app.ui.rss

/**
 * RSS 订阅刷新单源重试退避状态机的配置模型、sealed 状态、事件与集中阈值定义
 * （纯 Kotlin，纯整数与时间算术，不碰平台 / 视图类型）。
 *
 * 为什么存在：订阅源在网络抖动等可重试失败下，需要「按指数退避排程下一次刷新 → 达次数上限
 * 终止 → 成功 / 不可重试错误即终止」的固定出口。若把已试次数、下次延迟、退避倍率藏进 ViewModel
 * 的可空字段，首次延迟非正、倍率小于 1、次数上限非正这些脏配置会静默降级成默认退避；本件把每个
 * 出口钉成 sealed 分支，消费方按态穷尽，禁 `null` 兜底、禁静默降级、禁空白态。
 *
 * 〔分工〕本件只定义配置、状态、事件与集中阈值；退避递增、封顶、确定性抖动与终态规则见
 * [FeedRetryBackoffer]。多源故障转移（本地址重试耗尽后切备用地址）归 [FeedFailoverMachine]，
 * 并发名额与等待队列调度归 [RefreshQueueScheduler]，单源刷新生命周期（首屏 / 下拉 / 回包归类）
 * 归 [FeedRefreshReducer]；本件只管「同一订阅源自身的重试节奏与次数上限」，不发请求、不回包、
 * 不翻已读、不跨源切换。
 */

/**
 * 重试退避链路集中阈值：魔法数只在此处出现一次，改口径只改本对象，调用方与测试都回源这里。
 */
object FeedRetryBackoffLimits {

    /**
     * 首次退避延迟（毫秒）：初始排程与第一次重试前的等待间隔基准。
     *
     * 〔W21 兜底〕`docs/落文-规格切片/切片-15-全局动效铁律.md:7` 为全局动效时长表
     * （120/250/350/400/200/600ms，均为界面动效口径，与网络退避不同义）；`docs/落文-设计规格.md`
     * 全目录检索无 RSS 刷新重试延迟条目，仓内亦无 RSS 退避延迟先例。兜底取 1_000ms：对齐同包
     * [FeedFailoverLimits] 首档退避 1s 的保守量级，瞬时抖动一次快速恢复；待规格件确认后回源改一处。
     */
    const val DEFAULT_FIRST_DELAY_MS: Long = 1_000L

    /**
     * 退避倍率：后一次延迟在前一次基准上乘以该倍率（纯整数乘法，不用浮点幂）；小于 1 守卫拒绝。
     *
     * 〔W21 兜底〕规格切片与设计规格均无退避倍率条目；兜底取 2：经典指数翻倍节奏，配合 8s 封顶
     * 拉长避开持续故障，又不使等待在少数几次内失去现实意义。
     */
    const val DEFAULT_MULTIPLIER: Int = 2

    /**
     * 退避延迟封顶（毫秒）：基准延迟增长到此值后不再继续放大，但次数仍继续耗尽直到上限。
     *
     * 〔W21 兜底〕规格切片无退避封顶条目；兜底取 8_000ms：对齐 [FeedFailoverLimits] 末档 8s，
     * 封顶后重复 8s 节奏，不无限拉长单次等待。
     */
    const val DEFAULT_MAX_DELAY_MS: Long = 8_000L

    /**
     * 最大尝试次数：含首次在内允许排程的刷新尝试总次数；达到即进达上限终态，防止无限重试。
     *
     * 〔W21 兜底〕规格切片无重试次数条目；兜底取 3：首试 + 2 次退避重试，与同包
     * [FeedFailoverLimits.DEFAULT_MAX_RETRIES_PER_ADDRESS] 的保守重试量级一致；待规格件确认后回源改一处。
     */
    const val DEFAULT_MAX_ATTEMPTS: Int = 3

    /**
     * 抖动上限（毫秒）：每次排程延迟在基准上下浮动的最大幅度（±）；为负守卫拒绝，0 表示不抖动。
     *
     * 〔W21 兜底〕规格切片无重试抖动条目；兜底取 250ms：约为首次延迟 1_000ms 的四分之一，
     * 用确定性偏移错开同刻成群重试；不引入随机源，同输入同输出。
     */
    const val DEFAULT_JITTER_CAP_MS: Long = 250L
}

/**
 * 退避配置：一次重试节奏所需的全部阈值，只携纯整数 / 长整数字段，不挂时钟、视图或源引用。
 *
 * @property firstDelayMs 首次退避延迟（毫秒，必须 > 0）
 * @property multiplier 退避倍率（必须 ≥ 1；纯整数乘法增长）
 * @property maxDelayMs 延迟封顶（毫秒，必须 ≥ firstDelayMs）
 * @property maxAttempts 最大尝试次数（必须 > 0）
 * @property jitterCapMs 抖动上限（毫秒，必须 ≥ 0；0 表示不抖动）
 */
data class FeedRetryBackoffConfig(
    val firstDelayMs: Long,
    val multiplier: Int,
    val maxDelayMs: Long,
    val maxAttempts: Int,
    val jitterCapMs: Long,
) {
    companion object {

        /** 回源 [FeedRetryBackoffLimits] 五项默认阈值构造一份配置；默认值只在此入口集中取用。 */
        fun defaults(): FeedRetryBackoffConfig = FeedRetryBackoffConfig(
            firstDelayMs = FeedRetryBackoffLimits.DEFAULT_FIRST_DELAY_MS,
            multiplier = FeedRetryBackoffLimits.DEFAULT_MULTIPLIER,
            maxDelayMs = FeedRetryBackoffLimits.DEFAULT_MAX_DELAY_MS,
            maxAttempts = FeedRetryBackoffLimits.DEFAULT_MAX_ATTEMPTS,
            jitterCapMs = FeedRetryBackoffLimits.DEFAULT_JITTER_CAP_MS,
        )
    }
}

/** 终止细分码：与 [FeedRetryState.Terminated] 一一对应，供上层按码分支提示，不靠匹配字符串猜状态。 */
enum class FeedRetryTerminateReason {

    /** 成功终止：本轮刷新成功，退避循环收口，不再排程重试。 */
    SUCCESS,

    /** 达上限终止：已试次数达 [FeedRetryBackoffConfig.maxAttempts]，退避耗尽，不再排程。 */
    CAP_REACHED,

    /** 不可重试错误终止：错误归类为不可重试（如鉴权失败、内容解析硬错），退避不适用，立即收口。 */
    NON_RETRYABLE_ERROR,
}

/** 拒绝细分码：与 [FeedRetryState.Rejected] 一一对应；每条守卫闸一个码，原因可直接展示核对。 */
enum class FeedRetryRejectReason {

    /** 首次延迟非正：firstDelayMs ≤ 0，排不出正等待间隔；整批拒绝，不静默夹取为默认值。 */
    FIRST_DELAY_NON_POSITIVE,

    /** 倍率小于 1：multiplier < 1，退避不构成增长节奏；整批拒绝。 */
    MULTIPLIER_BELOW_ONE,

    /** 最大延迟小于首次延迟：maxDelayMs < firstDelayMs，封顶线低于基准；整批拒绝。 */
    MAX_DELAY_BELOW_FIRST,

    /** 最大次数非正：maxAttempts ≤ 0，切不出重试节奏；整批拒绝，不静默夹取默认值。 */
    MAX_ATTEMPTS_NON_POSITIVE,

    /** 抖动上限为负：jitterCapMs < 0，上下界取不到闭区间；整批拒绝。 */
    JITTER_CAP_NEGATIVE,

    /** 已终止仍请求排程：终态之后再来失败 / 排程事件；显式拒绝，不复活退避循环。 */
    SCHEDULE_AFTER_TERMINATED,
}

/**
 * 重试退避链路状态（sealed 三态；调用方按分支穷尽，禁 `null` 兜底、禁静默降级）。
 */
sealed interface FeedRetryState {

    /**
     * 已排程：本轮尚未耗尽尝试额度，等待按下次延迟后重试。
     *
     * @property nextDelayMs 下一次排程延迟（毫秒；基准指数增长并封顶，再叠加确定性抖动，闭区间内）
     * @property attemptsUsed 已完成尝试次数（含已失败次数；初始为 0，每次失败后 +1）
     */
    data class Scheduled(
        val nextDelayMs: Long,
        val attemptsUsed: Int,
    ) : FeedRetryState

    /**
     * 已终止：成功 / 达上限 / 不可重试错误之一收口；后续排程事件被显式拒绝，不再迁移出新态。
     *
     * @property reason 终止细分码
     * @property reasonText 可展示的终止说明（中文短句，可直接展示给上层核对）
     * @property attemptsUsed 终止时定格的已尝试次数
     * @property failureReason 触发终止的末次失败说明（原值保留；无说明为 `null`，不静默吞掉）
     */
    data class Terminated(
        val reason: FeedRetryTerminateReason,
        val reasonText: String,
        val attemptsUsed: Int,
        val failureReason: String? = null,
    ) : FeedRetryState

    /**
     * 拒绝：配置被守卫挡回，或终态后违规请求排程；不产出下一次延迟，也不复活既有循环。
     *
     * @property reason 拒绝细分码
     * @property reasonText 可展示的拒绝原因说明（中文短句，可直接展示给上层核对）
     */
    data class Rejected(
        val reason: FeedRetryRejectReason,
        val reasonText: String,
    ) : FeedRetryState
}

/**
 * 重试退避链路事件（sealed 三类：成功、可重试失败、不可重试失败）。
 */
sealed interface FeedRetryEvent {

    /** 刷新成功：退避循环立即收口进成功终态，已试台账定格在终态携带。 */
    data object Success : FeedRetryEvent

    /**
     * 可重试失败：累计一次尝试，按退避节奏排程下一次；达次数上限进达上限终态。
     *
     * @property reason 本次失败的归类说明（可空；非空时原值带入终态备查，不静默吞掉）
     */
    data class Failure(
        val reason: String? = null,
    ) : FeedRetryEvent

    /**
     * 不可重试失败：错误归类为退避不适用（鉴权失败、解析硬错等）；立即进不可重试终态，不排程。
     *
     * @property reason 本次失败的归类说明（可空；非空时原值带入终态备查，不静默吞掉）
     */
    data class NonRetryableFailure(
        val reason: String? = null,
    ) : FeedRetryEvent
}
