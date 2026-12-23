package io.legado.app.core.host.warmblank

/**
 * 预热空态模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的状态、事件与处置标记，不引用其他 host 包）。
 *
 * 口径：三类空态——总章数为 0、窗口大小非法、队列已空；每类空态绑定稳定文案键
 * 与一条处置建议；检查优先级 NO_CHAPTERS > ILLEGAL_WINDOW > QUEUE_EMPTY。
 */

/** 空态类别：NONE 无空态；其余三类对应预热场景的空态分支。 */
enum class WarmblankKind {
    NONE,
    NO_CHAPTERS,
    ILLEGAL_WINDOW,
    QUEUE_EMPTY,
}

/**
 * 空态只读快照。
 *
 * @property kind 命中的空态类别。
 * @property copyKey 文案键；NONE 态为空串。
 * @property suggestion 面向读者的处置建议；NONE 态为空串。
 * @property total 检查时的章节总数。
 * @property front 检查时的向前臂长。
 * @property back 检查时的向后臂长。
 * @property pendingSize 检查时的待预热队列长度。
 * @property reason 拦截或降级原因；常规态为空串。
 */
data class WarmblankState(
    val kind: WarmblankKind,
    val copyKey: String,
    val suggestion: String,
    val total: Int,
    val front: Int,
    val back: Int,
    val pendingSize: Int,
    val reason: String,
)

/** 处置标记：PLAIN 直出；其余标记与空态类别一一对应；INVALID 输入损坏。 */
enum class WarmblankMark {
    PLAIN,
    NO_CHAPTERS,
    ILLEGAL_WINDOW,
    QUEUE_EMPTY,
    INVALID,
}

/** 空态状态机输入事件封闭集合。 */
sealed interface WarmblankEvent {

    /** 按章节总数、前后臂长与队列长度检查空态；nowMs 为注入时间戳，不读系统钟。 */
    data class Inspect(
        val total: Int,
        val front: Int,
        val back: Int,
        val pendingSize: Int,
        val nowMs: Long,
    ) : WarmblankEvent

    /** 复位：回到无空态初始态；累计统计不清零。 */
    data object Reset : WarmblankEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed，禁 null 兜底。 */
enum class WarmblankStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/** 文案键：总章数为 0。 */
const val WARMBLANK_KEY_NO_CHAPTERS: String = "warm.blank.no_chapters"

/** 文案键：窗口大小非法。 */
const val WARMBLANK_KEY_ILLEGAL_WINDOW: String = "warm.blank.illegal_window"

/** 文案键：队列已空。 */
const val WARMBLANK_KEY_QUEUE_EMPTY: String = "warm.blank.queue_empty"

/** 建议：总章数为 0。 */
const val WARMBLANK_SUGGEST_NO_CHAPTERS: String = "目录尚未加载完成，请稍后重试或重新导入书籍"

/** 建议：窗口大小非法。 */
const val WARMBLANK_SUGGEST_ILLEGAL_WINDOW: String = "窗口大小需为非负整数，请在设置中调整预热范围"

/** 建议：队列已空。 */
const val WARMBLANK_SUGGEST_QUEUE_EMPTY: String = "当前章节附近已预热完毕，可继续翻页后再触发预热"
