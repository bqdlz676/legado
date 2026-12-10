package io.legado.app.ui.download

/**
 * 下载并发槽位与失败重试退避状态机的任务模型、sealed 状态、事件与集中阈值定义
 * （纯 Kotlin，零 android / 零 androidx / 零 ui 包 import，可在纯 JVM 下单测）。
 *
 * 为什么存在：书籍 / 附件等下载任务排队时，需要一条固定出口链：「名额空闲直接出队 →
 * 名额满进等待队列 → 失败按失败次数指数退避排队 → 退避到点回队 → 重试耗尽收口终态」。
 * 若把在途集合、等待队列、退避台账藏进 ViewModel 的可空字段，槽位上限非法、重试次数为负、
 * 退避基数为零、重复入队这些脏输入会静默降级成默认并发；本件把每个出口钉成 sealed 分支，
 * 消费方按态穷尽，禁 `null` 兜底、禁静默降级。
 *
 * 〔分域边界（W22）〕本件只管「槽位名额判定 + 退避数值规划 + 状态迁移」：不碰网络 IO、
 * 不碰磁盘写、不挂下载管理器实体。既有下载执行归 `app/.../service/DownloadService.kt`
 * （系统 DownloadManager 委托）；本地文件管理归 `app/.../ui/file/`；备份分卷归
 * `core/.../core/backup/`；RSS 抓取与单源重试归 `app/.../ui/rss/`。本件与上述各域
 * 只通过纯数据字段交接，不互相引用。
 */

/**
 * 下载排队链路集中阈值：魔法数只在此处出现一次，改口径只改本对象，规划器与测试都回源这里。
 */
object DownloadQueueLimits {

    /**
     * 并发槽位上限：同时在途下载任务的最大数；名额未满时新任务直接出队启动。
     *
     * 〔W21 锚点〕先例 `app/src/main/java/io/legado/app/ui/rss/RefreshQueueState.kt:32`
     * `DEFAULT_MAX_CONCURRENT = 3`（RSS 网络 I/O 三并发）；全局线程池硬顶
     * `app/src/main/java/io/legado/app/constant/AppConst.kt:29` `MAX_THREAD = 9`。
     * 下载同为网络 I/O，兜底取 3：覆盖常见批量下载，又不挤占书籍检索 / 缓存线程池；
     * 规格切片无下载并发条目，待规格件确认后回源改一处。
     */
    const val DEFAULT_MAX_SLOTS: Int = 3

    /**
     * 等待队列上限：名额已满时允许挂起的任务最大数；超出显式拒绝并回报未入队任务，
     * 不静默截断、不丢既有排队任务。
     *
     * 〔W21 锚点〕先例 `app/src/main/java/io/legado/app/ui/rss/RefreshQueueState.kt:43`
     * `DEFAULT_MAX_QUEUED = 20`；兜底沿用同量级，覆盖常见批量下载列表仍有余量。
     */
    const val DEFAULT_MAX_QUEUED: Int = 20

    /**
     * 最大尝试次数：同一任务在收口前允许的失败次数；达到即进耗尽终态，不再排程。
     *
     * 〔W21 锚点〕先例 `app/src/main/java/io/legado/app/ui/rss/FeedRetryState.kt:56`
     * `DEFAULT_MAX_ATTEMPTS = 3`；兜底沿用三次重试量级。负值由守卫闸拒绝；
     * 取 0 表示一次失败即收口，属确定语义，不视为非法配置。
     */
    const val DEFAULT_MAX_ATTEMPTS: Int = 3

    /**
     * 首次退避基数（毫秒）：第 1 次失败后的基准等待间隔。
     *
     * 〔W21 锚点〕先例 `app/src/main/java/io/legado/app/ui/rss/FeedRetryState.kt:32`
     * `DEFAULT_FIRST_DELAY_MS = 1_000L`；兜底沿用 1 秒。非正值由守卫闸拒绝。
     */
    const val DEFAULT_BASE_DELAY_MS: Long = 1_000L

    /**
     * 退避倍率：基准延迟按倍率逐次指数增长的整数因子。
     *
     * 〔W21 锚点〕先例 `app/src/main/java/io/legado/app/ui/rss/FeedRetryState.kt:40`
     * `DEFAULT_MULTIPLIER = 2`；兜底沿用 2 倍。小于 1 不构成增长节奏，守卫闸拒绝。
     */
    const val DEFAULT_MULTIPLIER: Int = 2

    /**
     * 退避上限（毫秒）：基准延迟封顶线；超过即夹取到本值，不再放大。
     *
     * 〔W21 锚点〕先例 `app/src/main/java/io/legado/app/ui/rss/FeedRetryState.kt:48`
     * `DEFAULT_MAX_DELAY_MS = 8_000L`；兜底沿用 8 秒。小于基数由守卫闸拒绝。
     */
    const val DEFAULT_MAX_DELAY_MS: Long = 8_000L

    /**
     * 抖动占比：最终延迟在 `[ceiling*(1-ratio), ceiling]` 区间内按注入抖动因子展开；
     * 0 = 纯指数退避，1 = 全抖动。
     *
     * 〔W21 锚点〕先例 `core/src/main/java/io/legado/app/core/schedule/RetryBackoff.kt:84`
     * `jitterRatio = 0.2`；兜底沿用 0.2。区间外取值由守卫闸拒绝。
     */
    const val DEFAULT_JITTER_RATIO: Double = 0.2
}

/**
 * 退避配置参数（不可变纯数据）。规划器先过守卫闸，任一非法值落拒绝态，不静默夹取默认值。
 *
 * @property baseDelayMs 首次退避基数（毫秒，必须 > 0）
 * @property maxDelayMs 退避封顶线（毫秒，必须 ≥ [baseDelayMs]）
 * @property multiplier 指数倍率（必须 ≥ 1；纯整数迭代乘法增长）
 * @property maxAttempts 最大失败次数（必须 ≥ 0；0 表示一次失败即收口）
 * @property jitterRatio 抖动占比（必须落在 [0.0, 1.0]）
 */
data class DownloadBackoffConfig(
    val baseDelayMs: Long,
    val maxDelayMs: Long,
    val multiplier: Int,
    val maxAttempts: Int,
    val jitterRatio: Double,
) {
    companion object {
        /** 回源 [DownloadQueueLimits] 的默认配置；生产 / 测试接缝统一从这里取口径。 */
        fun defaults(): DownloadBackoffConfig = DownloadBackoffConfig(
            baseDelayMs = DownloadQueueLimits.DEFAULT_BASE_DELAY_MS,
            maxDelayMs = DownloadQueueLimits.DEFAULT_MAX_DELAY_MS,
            multiplier = DownloadQueueLimits.DEFAULT_MULTIPLIER,
            maxAttempts = DownloadQueueLimits.DEFAULT_MAX_ATTEMPTS,
            jitterRatio = DownloadQueueLimits.DEFAULT_JITTER_RATIO,
        )
    }
}

/**
 * 下载任务模型：一个待调度的下载请求，只携纯数据标识字段，不挂视图对象、数据库实体或源引用。
 *
 * @property taskId 稳定标识（空白由守卫闸拒绝，本件不做解析与归一）
 * @property attemptsUsed 已失败次数（退避台账回收再入队时原样携带，首入队为 0）
 */
data class DownloadTask(
    val taskId: String,
    val attemptsUsed: Int = 0,
)

/**
 * 在途运行记录：携带已失败次数，供退避计数与耗尽终态判定。
 *
 * @property taskId 任务标识（与 [DownloadTask.taskId] 同口径）
 * @property attemptsUsed 已失败次数（首次出队为 0）
 */
data class DownloadRuntimeTask(
    val taskId: String,
    val attemptsUsed: Int,
)

/**
 * 退避排队记录：失败后进入等待间隔，到点由扫描事件回队。
 *
 * @property taskId 任务标识
 * @property attemptsUsed 本次失败后累计的失败次数
 * @property nextAttemptAtMs 下次可重试时刻（epoch 毫秒，由调用方注入的时基算出，本件不读时钟）
 * @property delayMs 本次实际退避延迟（毫秒，已封顶与抖动夹取）
 * @property failureReason 失败说明原值（可空仅表示无文字说明，不代表缺字段兜底）
 */
data class DownloadRetryEntry(
    val taskId: String,
    val attemptsUsed: Int,
    val nextAttemptAtMs: Long,
    val delayMs: Long,
    val failureReason: String?,
)

/** 拒绝细分码：与 [DownloadQueueState.Rejected] 一一对应，供上层按码分支提示，不靠匹配字符串猜状态。 */
enum class DownloadRejectReason {

    /** 槽位上限非正：并发名额 ≤ 0 时谁都出不了队；整批拒绝，不静默夹取为默认值。 */
    NON_POSITIVE_SLOT_LIMIT,

    /** 队列上限非正：等待队列容量 ≤ 0 时名额满即无处可排；整批拒绝。 */
    NON_POSITIVE_QUEUE_LIMIT,

    /** 重试次数为负：最大失败次数 < 0 切不出重试节奏；整批拒绝。 */
    NEGATIVE_MAX_ATTEMPTS,

    /** 退避基数非正：baseDelayMs ≤ 0 排不出正等待间隔；整批拒绝。 */
    NON_POSITIVE_BASE_DELAY,

    /** 退避上限低于基数：maxDelayMs < baseDelayMs，封顶线低于基准；整批拒绝。 */
    CEILING_BELOW_BASE_DELAY,

    /** 倍率小于 1：multiplier < 1 退避不构成增长节奏；整批拒绝。 */
    MULTIPLIER_BELOW_ONE,

    /** 抖动占比越界：jitterRatio 不在 [0.0, 1.0]；整批拒绝。 */
    INVALID_JITTER_RATIO,

    /** 任务 id 空白：归一后无标识可去重 / 回报；整批拒绝，不造占位任务。 */
    BLANK_TASK_ID,

    /** 任务重复入队：该任务已在途 / 在队 / 在退避台账；拒绝重复请求，不二次入队。 */
    DUPLICATE_TASK_ID,
}

/**
 * 下载排队链路状态（sealed 分支；调用方按分支穷尽，禁 `null` 兜底、禁静默降级）。
 */
sealed interface DownloadQueueState {

    /**
     * 空闲台账：零在途、零等待、零退避；建机初始态，或全部任务收口后的排空态。
     *
     * @property inFlight 在途运行记录（次序按启动先后，不依赖 hash 序）
     * @property waiting 等待队列任务（次序按入队先后 FIFO）
     * @property parked 退避排队记录（次序按下次时刻、任务 id 排定）
     */
    data class Idle(
        val inFlight: List<DownloadRuntimeTask>,
        val waiting: List<DownloadTask>,
        val parked: List<DownloadRetryEntry>,
    ) : DownloadQueueState

    /**
     * 已入队 / 已排队：本批无新出队；任务挂在等待队列或退避台账中。
     *
     * @property queuedCount 等待队列长度
     * @property inFlightCount 在途记录数
     * @property inFlight 在途运行记录
     * @property waiting 等待队列任务
     * @property parked 退避排队记录
     */
    data class Queued(
        val queuedCount: Int,
        val inFlightCount: Int,
        val inFlight: List<DownloadRuntimeTask>,
        val waiting: List<DownloadTask>,
        val parked: List<DownloadRetryEntry>,
    ) : DownloadQueueState

    /**
     * 已出队：名额空闲（或完成 / 失败释放后补位），任务直接启动；携带本次出队标识与台账。
     *
     * @property startedTaskId 本次出队启动的任务 id
     * @property queuedCount 等待队列长度（不含本次出队）
     * @property inFlightCount 在途记录数（含本次启动）
     * @property inFlight 在途运行记录
     * @property waiting 等待队列任务
     * @property parked 退避排队记录
     */
    data class Dispatched(
        val startedTaskId: String,
        val queuedCount: Int,
        val inFlightCount: Int,
        val inFlight: List<DownloadRuntimeTask>,
        val waiting: List<DownloadTask>,
        val parked: List<DownloadRetryEntry>,
    ) : DownloadQueueState

    /**
     * 退避排队：本次失败任务进入等待间隔；其余台账原样保留，名额已释放并完成补位判定。
     *
     * @property parkedTaskId 本次退避排队的任务 id
     * @property attemptsUsed 本次失败后累计失败次数
     * @property nextAttemptAtMs 下次可重试时刻（注入时基 + 退避延迟）
     * @property delayMs 本次实际退避延迟（毫秒）
     * @property inFlightCount 在途记录数
     * @property inFlight 在途运行记录
     * @property waiting 等待队列任务
     * @property parked 退避排队记录（含本次入列）
     */
    data class ParkedForRetry(
        val parkedTaskId: String,
        val attemptsUsed: Int,
        val nextAttemptAtMs: Long,
        val delayMs: Long,
        val inFlightCount: Int,
        val inFlight: List<DownloadRuntimeTask>,
        val waiting: List<DownloadTask>,
        val parked: List<DownloadRetryEntry>,
    ) : DownloadQueueState

    /**
     * 耗尽终态：该任务失败次数达上限，退避循环收口，不再排程；台账随态带出供其余任务继续推进。
     *
     * @property exhaustedTaskId 耗尽收口的任务 id
     * @property attemptsUsed 收口时累计失败次数
     * @property failureReason 末次失败说明原值（可空仅表示无文字说明）
     * @property inFlightCount 在途记录数
     * @property inFlight 在途运行记录
     * @property waiting 等待队列任务
     * @property parked 退避排队记录
     */
    data class Exhausted(
        val exhaustedTaskId: String,
        val attemptsUsed: Int,
        val failureReason: String?,
        val inFlightCount: Int,
        val inFlight: List<DownloadRuntimeTask>,
        val waiting: List<DownloadTask>,
        val parked: List<DownloadRetryEntry>,
    ) : DownloadQueueState

    /**
     * 队列满：等待队列已达上限，本次任务未入队；显式回报未入队任务，不静默丢弃、不截断既有队列。
     *
     * @property queueLimit 排队上限（本次守卫使用的阈值）
     * @property rejectedTask 未入队的任务（原值携带备查）
     * @property queuedCount 当前等待队列长度（未变）
     * @property inFlightCount 在途记录数
     * @property inFlight 在途运行记录
     * @property waiting 等待队列任务
     * @property parked 退避排队记录
     */
    data class QueueFull(
        val queueLimit: Int,
        val rejectedTask: DownloadTask,
        val queuedCount: Int,
        val inFlightCount: Int,
        val inFlight: List<DownloadRuntimeTask>,
        val waiting: List<DownloadTask>,
        val parked: List<DownloadRetryEntry>,
    ) : DownloadQueueState

    /**
     * 无可取任务：取队事件到来时等待队列为空；确定序空结果，不返回 `null`、不抛异常。
     *
     * @property inFlightCount 在途记录数
     * @property inFlight 在途运行记录
     * @property waiting 等待队列任务（空）
     * @property parked 退避排队记录
     */
    data class NoReadyTask(
        val inFlightCount: Int,
        val inFlight: List<DownloadRuntimeTask>,
        val waiting: List<DownloadTask>,
        val parked: List<DownloadRetryEntry>,
    ) : DownloadQueueState

    /**
     * 拒绝：守卫闸挡回；台账原样保留，不产出调度结论。拒绝态为终态，后续事件原样吸收。
     *
     * @property reason 拒绝细分码
     * @property reasonText 可展示的拒绝原因说明（中文短句，可直接供上层核对）
     * @property inFlight 在途运行记录（原样保留）
     * @property waiting 等待队列任务（原样保留）
     * @property parked 退避排队记录（原样保留）
     */
    data class Rejected(
        val reason: DownloadRejectReason,
        val reasonText: String,
        val inFlight: List<DownloadRuntimeTask>,
        val waiting: List<DownloadTask>,
        val parked: List<DownloadRetryEntry>,
    ) : DownloadQueueState
}

/**
 * 下载排队链路事件（sealed 五类：入队 / 成功 / 失败 / 到点扫描 / 取队）。
 */
sealed interface DownloadQueueEvent {

    /**
     * 请求入队一个下载任务：名额空闲直接出队启动，名额满则入队；重复 / 空白 / 队列满按对应分支拒绝。
     *
     * @property task 待调度任务（任务标识）
     */
    data class Enqueue(
        val task: DownloadTask,
    ) : DownloadQueueEvent

    /**
     * 在途任务成功完成：释放在途名额，等待队列非空时按 FIFO 补位出队。
     *
     * @property taskId 完成的任务 id（不在途则事件原样吸收，台账不变）
     */
    data class Succeed(
        val taskId: String,
    ) : DownloadQueueEvent

    /**
     * 在途任务失败：失败次数 +1；达上限进耗尽终态，否则按指数退避封顶排队。
     * 退避时基取调用方注入的 [nowMs]，抖动因子取注入的 [jitterUnit]；本件不读系统时钟、不引随机源。
     *
     * @property taskId 失败的任务 id（不在途则事件原样吸收）
     * @property reason 失败说明原值（可空）
     * @property nowMs 本次失败时刻（epoch 毫秒，调用方注入）
     * @property jitterUnit 抖动随机单位（约定 [0.0, 1.0)，测试缝固定 0.0 / 1.0 钉住上下界）
     */
    data class Fail(
        val taskId: String,
        val reason: String?,
        val nowMs: Long,
        val jitterUnit: Double,
    ) : DownloadQueueEvent

    /**
     * 到点扫描：把下次时刻 ≤ [nowMs] 的退避记录按确定序回收到等待队列。
     *
     * @property nowMs 当前时刻（epoch 毫秒，调用方注入）
     */
    data class SweepDue(
        val nowMs: Long,
    ) : DownloadQueueEvent

    /**
     * 取队：等待队列非空则补位出队队首；空队列落 [DownloadQueueState.NoReadyTask] 确定序空结果。
     */
    data object TakeNext : DownloadQueueEvent
}
