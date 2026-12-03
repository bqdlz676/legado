package io.legado.app.ui.download

/**
 * 下载任务重试退避与放弃判定的配置模型、sealed 状态、事件与集中阈值定义
 * （纯 Kotlin，零 android / 零 androidx import，可在纯 JVM 下单测）。
 *
 * 为什么存在：批量下载中同一任务可能反复失败，需要一条固定出口链：
 * 「在途登记 → 可重试失败按指数退避排队 → 到点重新进入在途 → 成功清零计数 /
 * 次数耗尽放弃 / 不可重试错误立即放弃」。若把在途集合、退避台账、已试次数藏进
 * ViewModel 的可空字段，负数次数、基数为零、倍率小于 1、成功事件找不到在途条目
 * 这些脏输入会静默降级成默认并发；本件把每个出口钉成 sealed 分支，消费方按态穷尽，
 * 禁 `null` 兜底、禁静默降级、禁空白态。
 *
 * 〔分域边界（W22）〕本件只管「单任务重试节奏 + 多任务退避台账的纯规则」：不碰网络 IO、
 * 不碰磁盘写、不起协程、不读系统时钟。并发名额判定与等待队列补位归
 * [DownloadQueueState] / [DownloadQueuePlanner]；RSS 单源刷新重试归
 * `ui/rss/FeedRetryState`；通用退避算术端口归 `core/schedule/RetryBackoff`。
 * 本件与上述各域只通过纯数据字段交接，不互相引用其类型。
 */

/**
 * 下载重试链路集中阈值：魔法数只在此处出现一次，改口径只改本对象，规划器与测试都回源这里。
 */
object DownloadRetryLimits {

    /**
     * 首次退避基数（毫秒）：第 1 次失败后的基准等待间隔。
     *
     * 〔W21 锚点〕先例同包 `DownloadQueueState.kt:60` `DEFAULT_BASE_DELAY_MS = 1_000L`；
     * 本件沿用同一下载域口径，非正值由守卫闸拒绝。
     */
    const val DEFAULT_BASE_DELAY_MS: Long = 1_000L

    /**
     * 退避倍率：基准延迟按倍率逐次整数迭代乘法增长；小于 1 守卫闸拒绝。
     *
     * 〔W21 锚点〕先例同包 `DownloadQueueState.kt:68` `DEFAULT_MULTIPLIER = 2`；沿用 2 倍。
     */
    const val DEFAULT_MULTIPLIER: Int = 2

    /**
     * 退避上限（毫秒）：基准延迟封顶线，超过即夹取到本值不再放大；小于基数由守卫闸拒绝。
     *
     * 〔W21 锚点〕先例同包 `DownloadQueueState.kt:76` `DEFAULT_MAX_DELAY_MS = 8_000L`；沿用 8 秒。
     */
    const val DEFAULT_MAX_DELAY_MS: Long = 8_000L

    /**
     * 最大尝试次数：同一任务在放弃前允许的失败次数；达到即进耗尽终态。
     *
     * 〔W21 锚点〕先例同包 `DownloadQueueState.kt:52` `DEFAULT_MAX_ATTEMPTS = 3`；沿用三次。
     * 负值由守卫闸拒绝；取 0 属确定语义：首次可重试失败即耗尽收口，不视为非法配置。
     */
    const val DEFAULT_MAX_ATTEMPTS: Int = 3
}

/**
 * 退避配置参数（不可变纯数据）。规划器先过守卫闸，任一非法值落拒绝态，不静默夹取默认值。
 *
 * @property baseDelayMs 首次退避基数（毫秒，必须 > 0）
 * @property maxDelayMs 退避封顶线（毫秒，必须 ≥ [baseDelayMs]）
 * @property multiplier 指数倍率（必须 ≥ 1；纯整数迭代乘法增长）
 * @property maxAttempts 最大失败次数（必须 ≥ 0；0 表示首次失败即耗尽）
 */
data class DownloadRetryConfig(
    val baseDelayMs: Long,
    val maxDelayMs: Long,
    val multiplier: Int,
    val maxAttempts: Int,
) {
    companion object {

        /** 回源 [DownloadRetryLimits] 的默认配置；生产 / 测试接缝统一从这里取口径。 */
        fun defaults(): DownloadRetryConfig = DownloadRetryConfig(
            baseDelayMs = DownloadRetryLimits.DEFAULT_BASE_DELAY_MS,
            maxDelayMs = DownloadRetryLimits.DEFAULT_MAX_DELAY_MS,
            multiplier = DownloadRetryLimits.DEFAULT_MULTIPLIER,
            maxAttempts = DownloadRetryLimits.DEFAULT_MAX_ATTEMPTS,
        )
    }
}

/**
 * 在途运行记录：携带已失败次数，供退避计数与耗尽判定。
 *
 * @property taskId 任务标识（空白由守卫闸拒绝）
 * @property attemptsUsed 已失败次数（登记入在途时为 0）
 */
data class DownloadRetryRuntime(
    val taskId: String,
    val attemptsUsed: Int,
)

/**
 * 退避排队记录：可重试失败后进入等待间隔，重新进入在途前定格在台账中。
 *
 * @property taskId 任务标识
 * @property attemptsUsed 本次失败后累计的失败次数
 * @property nextDelayMs 本次实际退避延迟（毫秒，已封顶夹取）
 * @property lastReason 末次失败说明原值（空白字符串表示无文字说明，不引入可空字段）
 */
data class DownloadRetryRecord(
    val taskId: String,
    val attemptsUsed: Int,
    val nextDelayMs: Long,
    val lastReason: String,
)

/** 终止细分码：与 [DownloadRetryState] 收口分支一一对应，供上层按码分支提示，不靠匹配字符串猜状态。 */
enum class DownloadRetryTerminateReason {

    /** 成功终止：任务完成，重试计数清零，退避循环收口，不再排程。 */
    SUCCESS,

    /** 达上限终止：已失败次数达 [DownloadRetryConfig.maxAttempts]，退避耗尽，不再排程。 */
    CAP_REACHED,

    /** 不可重试错误终止：错误归类为退避不适用（鉴权失败、解析硬错等），立即收口，不退避。 */
    NON_RETRYABLE_ERROR,
}

/** 拒绝细分码：与 [DownloadRetryState.Rejected] 一一对应；每条守卫闸一个码，原因可直接展示核对。 */
enum class DownloadRetryRejectReason {

    /** 重试次数为负：maxAttempts < 0 切不出重试节奏；整批拒绝，不静默夹取为默认值。 */
    NEGATIVE_MAX_ATTEMPTS,

    /** 退避基数非正：baseDelayMs ≤ 0 排不出正等待间隔；整批拒绝。 */
    NON_POSITIVE_BASE_DELAY,

    /** 退避上限低于基数：maxDelayMs < baseDelayMs，封顶线低于基准；整批拒绝。 */
    CEILING_BELOW_BASE_DELAY,

    /** 倍率小于 1：multiplier < 1 退避不构成增长节奏；整批拒绝。 */
    MULTIPLIER_BELOW_ONE,

    /** 任务 id 空白：归一后无标识可去重 / 回报；整批拒绝，不造占位任务。 */
    BLANK_TASK_ID,

    /** 任务重复登记：该任务已在途或已在退避台账；拒绝重复请求，不二次入列。 */
    DUPLICATE_TASK_ID,
}

/**
 * 下载重试链路状态（sealed 分支；调用方按分支穷尽，禁 `null` 兜底、禁静默降级）。
 *
 * 各分支均原样带出在途运行记录与退避台账两份列表；规划器不就地改动入参状态对象。
 */
sealed interface DownloadRetryState {

    /**
     * 空闲台账：零在途、零退避；建机初始态，或全部任务收口后的排空态。
     *
     * @property inFlight 在途运行记录（次序按登记先后）
     * @property parked 退避排队记录（次序按下次延迟、任务 id 排定）
     */
    data class Idle(
        val inFlight: List<DownloadRetryRuntime>,
        val parked: List<DownloadRetryRecord>,
    ) : DownloadRetryState

    /**
     * 活跃台账：本批无新收口动作；任务挂在在途或退避台账中。
     *
     * @property inFlight 在途运行记录
     * @property parked 退避排队记录
     */
    data class Active(
        val inFlight: List<DownloadRetryRuntime>,
        val parked: List<DownloadRetryRecord>,
    ) : DownloadRetryState

    /**
     * 退避排队：本次可重试失败任务进入等待间隔；其余台账原样保留，在途名额已释放。
     *
     * @property parkedTaskId 本次退避排队的任务 id
     * @property attemptsUsed 本次失败后累计失败次数
     * @property nextDelayMs 本次实际退避延迟（毫秒，已封顶夹取）
     * @property inFlight 在途运行记录（不含本次排队任务）
     * @property parked 退避排队记录（含本次入列）
     */
    data class RetryScheduled(
        val parkedTaskId: String,
        val attemptsUsed: Int,
        val nextDelayMs: Long,
        val inFlight: List<DownloadRetryRuntime>,
        val parked: List<DownloadRetryRecord>,
    ) : DownloadRetryState

    /**
     * 耗尽终态：该任务失败次数达上限，退避循环收口，不再排程；台账随态带出供其余任务继续推进。
     *
     * @property exhaustedTaskId 耗尽收口的任务 id
     * @property attemptsUsed 收口时定格的失败次数
     * @property lastReason 末次失败说明原值（空白字符串表示无文字说明）
     * @property inFlight 在途运行记录（不含本次收口任务）
     * @property parked 退避排队记录
     */
    data class Exhausted(
        val exhaustedTaskId: String,
        val attemptsUsed: Int,
        val lastReason: String,
        val inFlight: List<DownloadRetryRuntime>,
        val parked: List<DownloadRetryRecord>,
    ) : DownloadRetryState

    /**
     * 不可重试放弃：错误归类为退避不适用；立即移出在途，不退避、不入退避台账。
     *
     * @property taskId 放弃的任务 id
     * @property lastReason 失败说明原值（空白字符串表示无文字说明）
     * @property inFlight 在途运行记录（不含本次放弃任务）
     * @property parked 退避排队记录
     */
    data class DroppedNonRetryable(
        val taskId: String,
        val lastReason: String,
        val inFlight: List<DownloadRetryRuntime>,
        val parked: List<DownloadRetryRecord>,
    ) : DownloadRetryState

    /**
     * 成功清零：任务完成，其重试计数随记录一并移除；退避台账中同标识记录同步清除。
     *
     * @property taskId 完成的任务 id
     * @property attemptsUsed 成功时定格的失败次数（清零前原值）
     * @property inFlight 在途运行记录（不含本次完成任务）
     * @property parked 退避排队记录（已移除同标识条目）
     */
    data class ClearedSuccess(
        val taskId: String,
        val attemptsUsed: Int,
        val inFlight: List<DownloadRetryRuntime>,
        val parked: List<DownloadRetryRecord>,
    ) : DownloadRetryState

    /**
     * 事件未命中：成功 / 失败 / 重新进入事件指向的任务既不在途也不在退避台账；
     * 确定序空结果，台账原样保留，不返回 `null`、不抛异常、不静默造条目。
     *
     * @property taskId 未命中的任务 id
     * @property inFlight 在途运行记录（原样保留）
     * @property parked 退避排队记录（原样保留）
     */
    data class AbsentNoOp(
        val taskId: String,
        val inFlight: List<DownloadRetryRuntime>,
        val parked: List<DownloadRetryRecord>,
    ) : DownloadRetryState

    /**
     * 拒绝：守卫闸挡回；台账原样保留，不产出调度结论。拒绝态为终态，后续事件原样吸收。
     *
     * @property reason 拒绝细分码
     * @property reasonText 可展示的拒绝原因说明（中文短句，可直接供上层核对）
     * @property inFlight 在途运行记录（原样保留）
     * @property parked 退避排队记录（原样保留）
     */
    data class Rejected(
        val reason: DownloadRetryRejectReason,
        val reasonText: String,
        val inFlight: List<DownloadRetryRuntime>,
        val parked: List<DownloadRetryRecord>,
    ) : DownloadRetryState
}

/**
 * 下载重试链路事件（sealed 五类：登记 / 重新进入 / 成功 / 可重试失败 / 不可重试失败）。
 */
sealed interface DownloadRetryEvent {

    /**
     * 登记一个新任务进入在途；空白 / 重复按对应分支拒绝。
     *
     * @property taskId 任务标识
     */
    data class Register(
        val taskId: String,
    ) : DownloadRetryEvent

    /**
     * 退避到点后把台账中的任务重新取回在途，已试次数原样保留；台账中无此条目则未命中吸收。
     *
     * @property taskId 任务标识
     */
    data class Reenter(
        val taskId: String,
    ) : DownloadRetryEvent

    /**
     * 在途任务成功完成：移除在途记录并清零其重试计数；不在途则事件原样吸收。
     *
     * @property taskId 完成的任务 id
     */
    data class Success(
        val taskId: String,
    ) : DownloadRetryEvent

    /**
     * 在途任务可重试失败：失败次数 +1；达上限进耗尽终态，否则按指数退避封顶排队。
     * 本件不读系统时钟、不引随机源、不起协程；延迟次序只由尝试次数与配置决定。
     *
     * @property taskId 失败的任务 id（不在途则事件原样吸收）
     * @property reason 失败说明原值（空白字符串表示无文字说明）
     */
    data class RetryableFailure(
        val taskId: String,
        val reason: String,
    ) : DownloadRetryEvent

    /**
     * 不可重试失败：错误归类为退避不适用（鉴权失败、解析硬错等）；立即放弃，不退避、不入台账。
     *
     * @property taskId 失败的任务 id（不在途则事件原样吸收）
     * @property reason 失败说明原值（空白字符串表示无文字说明）
     */
    data class NonRetryableFailure(
        val taskId: String,
        val reason: String,
    ) : DownloadRetryEvent
}
