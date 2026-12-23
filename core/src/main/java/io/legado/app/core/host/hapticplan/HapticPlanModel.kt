package io.legado.app.core.host.hapticplan

/**
 * 触感计划状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明自己的
 * 枚举与状态，不引用 sfxqueue / overlaystack 两包（siblingFree）。
 */

/** 触感种类；未知来源以 null 进入事件，由 Host 落 Degraded。 */
enum class HapticKind {
    LONG_PRESS,
    PAGE_TURN,
    SELECT_WORD,
    BOUNDARY,
    TOGGLE,
}

/** 强度档位；序列内只许非递减：LIGHT < MEDIUM < HEAVY。 */
enum class Strength {
    LIGHT,
    MEDIUM,
    HEAVY,
}

/**
 * 一次脉冲。
 *
 * @property atMs 脉冲起点（毫秒），由事件携带的 atMs 派生，不读系统时钟。
 * @property strength 强度档位。
 * @property durationMs 脉冲时长（毫秒）。
 */
data class Pulse(
    val atMs: Long,
    val strength: Strength,
    val durationMs: Int,
)

/** 当前触感计划（不可变，外部只读）。 */
data class HapticPlan(
    val pulses: List<Pulse>,
)

/** 事件封闭集合：上层发动作，迁移规则收口在 [HapticPlanHost]。 */
sealed interface HapticEvent {
    /** 请求一种触感；kind 为 null 表示未登记的未知种类。 */
    data class Request(val kind: HapticKind?, val atMs: Long) : HapticEvent

    /** 复位：清空当前计划。 */
    data object Reset : HapticEvent

    /** 数据源显式报错，携带原因，落 Failed。 */
    data class DataMissing(val reason: String) : HapticEvent
}

/** 最近一次事件的处置标记。 */
enum class HapticMark {
    /** 常规成计划。 */
    PLAIN,

    /** 80ms 内同类重复，已合并。 */
    MERGED,

    /** 时长 / pulse 数超限，尾部被截断。 */
    CLIPPED,

    /** 强度递减被钳到前值。 */
    CLAMPED,

    /** 未知种类被丢弃。 */
    UNKNOWN,

    /** 空态 / 非法不动作。 */
    INVALID,
}

/** 宿主四态：Ready / Empty（计划为空）/ Degraded（未知种类 → 空计划）/ Failed（携带 reason）。 */
enum class HapticStage {
    Ready,
    Empty,
    Degraded,
    Failed,
}
