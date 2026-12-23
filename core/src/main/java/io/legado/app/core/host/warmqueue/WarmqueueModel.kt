package io.legado.app.core.host.warmqueue

/**
 * 预热调度队列模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的状态、事件与处置标记，不引用其他 host 包）。
 *
 * 口径：待预热列表先剔除已完成条目，再按出现顺序去重；按并发上限切出下一批
 * 可发起章节号；队列剩余 = 去重后待预热数 - 本批发起数；待预热为空即空转。
 */

/**
 * 队列只读快照。
 *
 * @property pending 剔除已完成并去重后的待预热章号列表。
 * @property completed 本次解析传入的已完成章号列表。
 * @property concurrency 生效并发上限；超出硬上限时为截短后的值。
 * @property batch 下一批可发起的章号列表。
 * @property remaining 本批发起后队列剩余条数。
 * @property idle 待预热是否已空转。
 * @property reason 拦截或降级原因；常规态为空串。
 */
data class WarmqueueState(
    val pending: List<Int>,
    val completed: List<Int>,
    val concurrency: Int,
    val batch: List<Int>,
    val remaining: Int,
    val idle: Boolean,
    val reason: String,
)

/** 处置标记：PLAIN 直出；CLIPPED 并发上限超硬上限；DEDUP 待预热含重复；EMPTY 队列已空；INVALID 输入非法。 */
enum class WarmqueueMark {
    PLAIN,
    CLIPPED,
    DEDUP,
    EMPTY,
    INVALID,
}

/** 队列状态机输入事件封闭集合。 */
sealed interface WarmqueueEvent {

    /** 按待预热列表、已完成列表与并发上限切批；nowMs 为注入时间戳，不读系统钟。 */
    data class Dispatch(
        val pending: List<Int>,
        val completed: List<Int>,
        val concurrency: Int,
        val nowMs: Long,
    ) : WarmqueueEvent

    /** 复位：回到空队列初始态；累计统计不清零。 */
    data object Reset : WarmqueueEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed，禁 null 兜底。 */
enum class WarmqueueStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/** 默认并发上限。 */
const val WARMQUEUE_DEFAULT_CONCURRENCY: Int = 2

/** 并发上限硬上限，防止同时发起过多预热。 */
const val WARMQUEUE_MAX_CONCURRENCY: Int = 4

/** 并发下限，低于该值视为非法。 */
const val WARMQUEUE_MIN_CONCURRENCY: Int = 1
