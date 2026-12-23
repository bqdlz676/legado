package io.legado.app.core.host.prefetchwin

/**
 * 章节预取窗口模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的状态、方向、事件与处置标记，不引用其他 host 包）。
 *
 * 口径：以当前章为中心，按阅读方向给出前后各取几章与具体章号列表；章号一律
 * 钳位到 [0, totalChapters-1]，越界候选不入列；章节总数非法进 Failed，不臆造章号。
 */

/** 阅读方向：向后翻（下标更大）/ 向前翻（下标更小）/ 双向兼顾。 */
enum class WinDirection {
    Forward,
    Backward,
    Both,
}

/**
 * 窗口只读快照。
 *
 * @property center 钳位后的中心章下标；-1 表示尚未设章。
 * @property totalChapters 章节总数；非法输入时保留原值供回查。
 * @property direction 本次解析使用的阅读方向。
 * @property prevCount 向前（下标更小）实际取用章数。
 * @property nextCount 向后（下标更大）实际取用章数。
 * @property chapters 具体章号列表，固定优先级序：center+1、center-1、center+2、center-2……
 * @property clamped 中心章原始值越界被钳位标记。
 * @property reason 拦截或降级原因；正常通过为空串。
 */
data class WinState(
    val center: Int,
    val totalChapters: Int,
    val direction: WinDirection,
    val prevCount: Int,
    val nextCount: Int,
    val chapters: List<Int>,
    val clamped: Boolean,
    val reason: String,
)

/** 处置标记：PLAIN 直出；CLAMPED 中心章越界被钳位；INVALID 章节总数非法。 */
enum class WinMark {
    PLAIN,
    CLAMPED,
    INVALID,
}

/** 窗口状态机输入事件封闭集合。 */
sealed interface WinEvent {

    /** 按中心章、章节总数与方向解析窗口；nowMs 为注入时间戳，不读系统钟。 */
    data class Resolve(
        val center: Int,
        val totalChapters: Int,
        val direction: WinDirection,
        val nowMs: Long,
    ) : WinEvent

    /** 复位：回到无窗口初始态；累计统计不清零。 */
    data object Reset : WinEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class WinStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/** 向前默认取章数。 */
const val WIN_DEFAULT_PREV: Int = 2

/** 向后默认取章数。 */
const val WIN_DEFAULT_NEXT: Int = 2

/** 单向取章数硬上限，防止窗口膨胀。 */
const val WIN_MAX_ARM: Int = 4
