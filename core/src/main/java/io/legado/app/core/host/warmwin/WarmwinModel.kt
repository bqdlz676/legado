package io.legado.app.core.host.warmwin

/**
 * 章节缓存预热窗口模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的状态、事件与处置标记，不引用其他 host 包）。
 *
 * 口径：以当前章为中心，按前后窗口大小给出待预热章号列表；章号一律夹紧到
 * [0, totalChapters - 1]，越界候选不入列；重复候选只保留首次出现；章节总数
 * 或窗口大小非法进 Failed，不臆造章号。
 */

/**
 * 窗口只读快照。
 *
 * @property current 夹紧后的当前章下标；-1 表示尚未设章。
 * @property total 章节总数；非法输入时保留原值供回查。
 * @property front 向前（下标更小）窗口大小，原始入参。
 * @property back 向后（下标更大）窗口大小，原始入参。
 * @property chapters 待预热章号列表：向后升序在前，向前降序在后。
 * @property duplicates 展开后被去重丢弃的候选条数。
 * @property clamped 当前章原始值越界被夹紧标记。
 * @property reason 拦截或降级原因；常规态为空串。
 */
data class WarmwinState(
    val current: Int,
    val total: Int,
    val front: Int,
    val back: Int,
    val chapters: List<Int>,
    val duplicates: Int,
    val clamped: Boolean,
    val reason: String,
)

/** 处置标记：PLAIN 直出；CLAMPED 当前章越界被夹紧；CLIPPED 臂长超出硬上限；INVALID 输入非法；EMPTY 无候选。 */
enum class WarmwinMark {
    PLAIN,
    CLAMPED,
    CLIPPED,
    INVALID,
    EMPTY,
}

/** 窗口状态机输入事件封闭集合。 */
sealed interface WarmwinEvent {

    /** 按当前章、章节总数与前后臂长解析窗口；nowMs 为注入时间戳，不读系统钟。 */
    data class Resolve(
        val current: Int,
        val total: Int,
        val front: Int,
        val back: Int,
        val nowMs: Long,
    ) : WarmwinEvent

    /** 复位：回到无窗口初始态；累计统计不清零。 */
    data object Reset : WarmwinEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed，禁 null 兜底。 */
enum class WarmwinStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/** 向前默认臂长。 */
const val WARMWIN_DEFAULT_FRONT: Int = 2

/** 向后默认臂长。 */
const val WARMWIN_DEFAULT_BACK: Int = 2

/** 单侧臂长硬上限，防止窗口膨胀。 */
const val WARMWIN_MAX_ARM: Int = 5

/** 章节总数合法下限。 */
const val WARMWIN_MIN_TOTAL: Int = 1
