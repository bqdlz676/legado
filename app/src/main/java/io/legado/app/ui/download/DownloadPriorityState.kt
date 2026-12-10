package io.legado.app.ui.download

/**
 * 离线下载任务队列：优先级排序与并发占用判定的纯数据模型、sealed 裁决分支与集中阈值定义。
 *
 * 为什么存在：批量下载入队时，调度层需要一条纯规则裁决「新任务能否直接放行、是否排队、
 * 是否并入同键旧任务、被哪条守卫挡回」。若把名额余量、队列容量、优先级档位散落在
 * ViewModel 的可空字段里，并发上限为零 / 为负、优先级越界、重复入队这些脏输入会静默
 * 降级成默认并发；本件把每个出口钉成 sealed 分支，消费方按分支穷尽，禁 `null` 兜底、
 * 禁静默降级。
 *
 * 〔纯度承诺〕本件只定义不可变数据与类型：不读系统时钟、不引随机源、不起协程、不挂
 * 视图对象 / 数据库实体 / 下载管理器引用；时基与抖动一律由调用方注入。
 *
 * 〔分域边界（W22）〕本件只管「优先级出队序 + 并发名额占用 + 重复键合并」判定：不碰网络
 * IO、不碰磁盘写、不挂下载执行实体。既有下载执行归 `app/.../service/DownloadService.kt`；
 * 失败重试与指数退避归同包 `DownloadRetryPlanner.kt`；槽位排队台账归同包
 * `DownloadQueuePlanner.kt`。各域只通过纯数据字段交接，本件不互相引用其台账类型。
 */

/**
 * 离线下载队列集中阈值：魔法数只在此处出现一次，改口径只改本对象，规划器与测试都回源这里。
 */
object DownloadPriorityLimits {

    /**
     * 优先级下限：取值闭区间下端；低于此值的任务入队请求按越界拒绝。
     *
     * 〔W21 兜底〕规格切片无下载优先级档位条目；core 通用调度 `core/.../schedule/
     * PriorityTaskQueue.kt` 的 `weight` 为无界 Int。兜底取 0，与常见「普通到紧急」整数档
     * 量级对齐；待规格件给出档位后回源改一处。
     */
    const val MIN_PRIORITY: Int = 0

    /**
     * 优先级上限：取值闭区间上端；高于此值的任务入队请求按越界拒绝。
     *
     * 〔W21 兜底〕同上，与 `MIN_PRIORITY` 配套取 100，留出 101 档整数粒度，避免排序侧
     * 为挤档位再写第二套阈值。
     */
    const val MAX_PRIORITY: Int = 100

    /**
     * 并发槽位上限：同时在途下载任务的最大数；名额未满时新任务直接放行。
     *
     * 〔W21 锚点〕先例 `app/src/main/java/io/legado/app/ui/rss/RefreshQueueState.kt:32`
     * `DEFAULT_MAX_CONCURRENT = 3`（RSS 网络 I/O 三并发）；全局线程池硬顶
     * `app/src/main/java/io/legado/app/constant/AppConst.kt:29` `MAX_THREAD = 9`。
     * 下载同为网络 I/O，兜底取 3。
     */
    const val DEFAULT_MAX_SLOTS: Int = 3

    /**
     * 等待队列上限：名额已满时允许挂起的任务最大数；超出显式拒绝并回报未入队任务，
     * 不静默截断、不丢既有排队任务。
     *
     * 〔W21 锚点〕先例 `app/src/main/java/io/legado/app/ui/rss/RefreshQueueState.kt:43`
     * `DEFAULT_MAX_QUEUED = 20`；兜底沿用同量级。
     */
    const val DEFAULT_MAX_QUEUED: Int = 20
}

/**
 * 一条待排 / 在途下载任务（不可变纯数据）。
 *
 * @property taskId 稳定标识；空白由守卫闸拒绝，本件不做标识解析与归一
 * @property priority 优先级；数值越大越先出队，越界由守卫闸拒绝
 * @property ordinal 入队次序序号；同优先级时序号小者在前（FIFO 稳定兜底），由调用方按
 *   入队先后注入，本件不读时钟、不自增全局序号
 */
data class DownloadPriorityTask(
    val taskId: String,
    val priority: Int,
    val ordinal: Long,
)

/**
 * 队列快照：裁决输入的不可变台账视图，规划器不就地改动入参。
 *
 * @property inFlight 在途运行任务（次序不依赖排序，仅作存在性与计数核对）
 * @property waiting 等待队列任务（次序为入队先后；出队序由规划器另算）
 */
data class DownloadPrioritySnapshot(
    val inFlight: List<DownloadPriorityTask>,
    val waiting: List<DownloadPriorityTask>,
)

/** 拒绝细分码：与 [DownloadPriorityDecision.Reject] 一一对应，供上层按码分支提示，不靠匹配字符串猜状态。 */
enum class DownloadPriorityRejectReason {

    /** 并发上限为 0：零并发没有可执行语义，整批拒绝，不静默夹取为默认值。 */
    SLOT_LIMIT_ZERO,

    /** 并发上限为负：负数名额切不出占用口径，整批拒绝。 */
    SLOT_LIMIT_NEGATIVE,

    /** 队列上限非正：等待队列容量 ≤ 0 时名额满即无处可排，整批拒绝。 */
    NON_POSITIVE_QUEUE_LIMIT,

    /** 优先级越界：priority 不在 [MIN_PRIORITY, MAX_PRIORITY] 闭区间；整批拒绝。 */
    PRIORITY_OUT_OF_RANGE,

    /** 任务数超上限：等待队列已达上限，本次任务未入队；显式回报，不静默丢弃。 */
    QUEUE_OVER_CAPACITY,

    /** 任务标识空白：归一后无标识可去重 / 回报；整批拒绝，不造占位任务。 */
    BLANK_TASK_ID,

    /** 在飞占用数为负：占用计数不能为负，口径异常整批拒绝，不夹取为 0。 */
    NEGATIVE_IN_FLIGHT_COUNT,
}

/**
 * 入队裁决分支（sealed 四类：放行 / 排队 / 合并 / 拒绝）。
 *
 * 规划器是纯函数：同一快照、同一在飞数、同一候选与上限，两次裁决逐项一致；不产出执行
 * 动作，真正的协程调度与网络 IO 归接线层。
 */
sealed interface DownloadPriorityDecision {

    /**
     * 放行：仍有名额空闲，候选任务直接启动。
     *
     * @property startedTaskId 本次放行的任务 id
     * @property queuedCount 放行后等待队列长度（不含本次候选）
     * @property inFlightCount 放行后在途记录数（含本次候选）
     */
    data class Admit(
        val startedTaskId: String,
        val queuedCount: Int,
        val inFlightCount: Int,
    ) : DownloadPriorityDecision

    /**
     * 排队：名额已满，候选任务挂入等待队列，待在途释放后按优先级序补位。
     *
     * @property queuedTaskId 本次排队的任务 id
     * @property queuedCount 排队后等待队列长度（含本次候选）
     * @property inFlightCount 当前在途记录数
     */
    data class Queue(
        val queuedTaskId: String,
        val queuedCount: Int,
        val inFlightCount: Int,
    ) : DownloadPriorityDecision

    /**
     * 合并：候选任务与台账中既有同键任务重合；不二次入队，以候选的优先级 / 次序并入旧记录，
     * 裁决带出旧优先级供上层核对覆盖口径。
     *
     * @property mergedTaskId 被合并的任务 id
     * @property previousPriority 合并前旧记录上的优先级
     * @property newPriority 合并后采用的候选优先级
     * @property queuedCount 当前等待队列长度（不变）
     * @property inFlightCount 当前在途记录数（不变）
     */
    data class Merge(
        val mergedTaskId: String,
        val previousPriority: Int,
        val newPriority: Int,
        val queuedCount: Int,
        val inFlightCount: Int,
    ) : DownloadPriorityDecision

    /**
     * 拒绝：守卫闸挡回；台账不变，不产出调度结论。
     *
     * @property reason 拒绝细分码
     * @property reasonText 可展示的拒绝原因说明（中文短句，可直接供上层核对）
     */
    data class Reject(
        val reason: DownloadPriorityRejectReason,
        val reasonText: String,
    ) : DownloadPriorityDecision
}
