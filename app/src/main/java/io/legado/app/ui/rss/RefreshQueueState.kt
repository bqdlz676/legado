package io.legado.app.ui.rss

/**
 * RSS 订阅源刷新并发排队状态机的任务模型、sealed 状态、事件与集中阈值定义
 * （纯 Kotlin，不碰平台 / 视图类型）。
 *
 * 为什么存在：多个订阅源同时请求刷新时，需要「并发名额内直接启动 → 名额满进等待队列 →
 * 完成释放后按优先级补位 → 队列满显式回报未入队源」的固定出口。若把在途集合、等待队列、
 * 并发与队列上限藏进 ViewModel 的可空字段，重复入队、队列溢出、空白源 id 这些脏输入会静默
 * 降级成默认并发；本件把每个出口钉成 sealed 分支，消费方按态穷尽，禁 `null` 兜底、禁静默降级。
 *
 * 〔分工〕本件只定义任务模型、状态、事件与集中阈值；名额判定、入队 / 出队、优先级排序、
 * 去重与补位规则见 [RefreshQueueScheduler]。单源刷新生命周期（首屏 / 下拉 / 成功 / 失败）
 * 归 [FeedRefreshReducer]，单源失败重试与备用地址切换归 [FeedFailoverMachine]，标签可见性
 * 筛选归 [FeedTagFilterMachine]；本件只管「多源同时刷新时的并发名额与等待队列调度」。
 */

/**
 * 并发排队链路集中阈值：魔法数只在此处出现一次，改口径只改本对象，调用方与测试都回源这里。
 */
object RefreshQueueLimits {

    /**
     * 并发上限：同时在途刷新的订阅源最大数；名额未满时新请求直接出队启动。
     *
     * 〔W21 兜底〕规格切片 `docs/落文-规格切片/` 与 `docs/落文-原文-*.md` 全目录检索无 RSS
     * 刷新并发数条目，`docs/落文-设计规格.md` 亦无刷新并发条目；仓内先例
     * `app/src/main/java/io/legado/app/constant/AppConst.kt:29` `MAX_THREAD = 9` 为全局
     * 固定线程池硬顶。兜底取 3：RSS 拉取为网络 I/O，三并发既覆盖常见订阅列表批量刷新，
     * 又不挤占书籍检索 / 缓存下载线程池；待规格件确认后回源改一处。
     */
    const val DEFAULT_MAX_CONCURRENT: Int = 3

    /**
     * 队列上限：名额已满时允许进入等待队列的源最大数；超出显式拒绝并回报未入队源，
     * 不静默截断、不丢既有排队任务。
     *
     * 〔W21 兜底〕规格切片无 RSS 等待队列长度条目；兜底取 20：对齐同包
     * `app/src/main/java/io/legado/app/ui/rss/FeedTagFilterState.kt:32`
     * `MAX_SELECTED_TAG_COUNT = 20` 的单屏可挂起集合量级，覆盖常见订阅分组批量刷新仍有余量；
     * 待规格件确认后回源改一处。
     */
    const val DEFAULT_MAX_QUEUED: Int = 20
}

/**
 * 刷新优先级档表：`rank` 越小越先出队；同档按入队先后 FIFO。档表集中在本枚举，
 * 新增 / 调整档位只改此处，调度器与测试都回源这里。
 */
enum class RefreshPriorityTier(
    /** 出队次序秩：数值小者先出；同秩按入队下标先后。 */
    val rank: Int,
    /** 档位可展示名（中文短句，备查用）。 */
    val label: String,
) {

    /** 高优先：用户手动点开 / 置顶源；名额释放后最先补位。 */
    HIGH(0, "高"),

    /** 普通优先：批量后台刷新的默认档。 */
    NORMAL(1, "普通"),

    /** 低优先：后台定时全量刷新的长尾源；同档内最后补位。 */
    LOW(2, "低"),
}

/**
 * 刷新任务模型：一个待调度的订阅源刷新请求，只携纯数据字段，不挂视图对象、数据库实体或源引用。
 *
 * @property sourceId 源标识（稳定 id；空白由守卫闸拒绝，本件不做解析与归一）
 * @property priority 优先级档（出队次序按 [RefreshPriorityTier.rank]，同档按入队序）
 */
data class RefreshTask(
    val sourceId: String,
    val priority: RefreshPriorityTier = RefreshPriorityTier.NORMAL,
)

/** 拒绝细分码：与 [RefreshQueueState.Rejected] 一一对应，供上层按码分支提示，不靠匹配字符串猜状态。 */
enum class RefreshRejectReason {

    /** 并发上限非正：并发名额 ≤ 0 时谁都出不了队；整批拒绝，不静默夹取为默认值。 */
    NON_POSITIVE_CONCURRENCY_LIMIT,

    /** 队列上限非正：等待队列容量 ≤ 0 时名额满即无处可排；整批拒绝，不静默夹取为默认值。 */
    NON_POSITIVE_QUEUE_LIMIT,

    /** 源 id 空白：归一后无标识可去重 / 回报；整批拒绝，不造占位源。 */
    BLANK_SOURCE_ID,

    /** 源 id 重复入队：该源已在途或已在等待队列；拒绝重复请求，不二次入队。 */
    DUPLICATE_SOURCE_ID,
}

/**
 * 并发排队链路状态（sealed 四态；调用方按分支穷尽，禁 `null` 兜底、禁静默降级）。
 */
sealed interface RefreshQueueState {

    /**
     * 已出队：名额空闲（或完成释放后补位），任务直接启动；携带本次出队的源 id 与当前台账。
     *
     * @property startedSourceId 本次出队启动的源 id
     * @property inFlightCount 当前在途源数（含本次启动）
     * @property queuedCount 当前等待队列长度
     * @property inFlight 在途源 id 台账（次序按启动先后，不依赖 hash 序）
     * @property waiting 等待队列台账（已按优先级档 + 入队序排定）
     */
    data class Dispatched(
        val startedSourceId: String,
        val inFlightCount: Int,
        val queuedCount: Int,
        val inFlight: List<String>,
        val waiting: List<RefreshTask>,
    ) : RefreshQueueState

    /**
     * 已入队：名额已满，任务进入等待队列；携带排队数与在途数。
     *
     * @property queuedCount 等待队列长度（含本次入队）
     * @property inFlightCount 当前在途源数
     * @property inFlight 在途源 id 台账（次序按启动先后）
     * @property waiting 等待队列台账（已按优先级档 + 入队序排定）
     */
    data class Queued(
        val queuedCount: Int,
        val inFlightCount: Int,
        val inFlight: List<String>,
        val waiting: List<RefreshTask>,
    ) : RefreshQueueState

    /**
     * 队列满：等待队列已达上限，本次源未入队；显式回报未入队源，不静默丢弃、不截断既有队列。
     *
     * @property queueLimit 排队上限（本次守卫使用的阈值）
     * @property rejectedSource 未入队的源任务（原值携带备查）
     * @property queuedCount 当前等待队列长度（未变）
     * @property inFlightCount 当前在途源数
     * @property inFlight 在途源 id 台账（原样保留）
     * @property waiting 等待队列台账（原样保留）
     */
    data class QueueFull(
        val queueLimit: Int,
        val rejectedSource: RefreshTask,
        val queuedCount: Int,
        val inFlightCount: Int,
        val inFlight: List<String>,
        val waiting: List<RefreshTask>,
    ) : RefreshQueueState

    /**
     * 拒绝：守卫闸挡回；台账原样保留，不产出调度结论。
     *
     * @property reason 拒绝细分码
     * @property reasonText 可展示的拒绝原因说明（中文短句，可直接展示给上层核对）
     * @property inFlight 在途源 id 台账（原样保留）
     * @property waiting 等待队列台账（原样保留）
     */
    data class Rejected(
        val reason: RefreshRejectReason,
        val reasonText: String,
        val inFlight: List<String>,
        val waiting: List<RefreshTask>,
    ) : RefreshQueueState
}

/**
 * 并发排队链路事件（sealed 两类：入队请求、完成释放）。
 */
sealed interface RefreshQueueEvent {

    /**
     * 请求刷新一个源：名额空闲直接出队启动，名额满则入队；重复 / 空白 / 队列满按对应分支拒绝。
     *
     * @property task 待调度任务（源 id + 优先级档）
     */
    data class Enqueue(
        val task: RefreshTask,
    ) : RefreshQueueEvent

    /**
     * 在途源完成刷新：释放名额后按优先级档与入队序自动补位出队下一个源；队列空则留在空闲台账。
     *
     * @property sourceId 完成的源 id（不在途则事件原样吸收，不改动台账）
     */
    data class Complete(
        val sourceId: String,
    ) : RefreshQueueEvent
}
