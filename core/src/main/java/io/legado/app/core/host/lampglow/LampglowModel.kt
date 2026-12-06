package io.legado.app.core.host.lampglow

/**
 * 烛光晕状态契约（东方美学；夜间阅读模式的烛光色温与呼吸亮度，按环境亮度调制，
 * 纯 JVM 内核，不持有 UI / 平台类型）。
 *
 * 为什么这样做：烛光只在夜间成立——入夜后环境越暗烛火越暖、呼吸越慢；白天回落
 * 中性色温，故把映射、量化与回落收口在不可变快照里。本包与其他 host 子目录互不
 * import，Host 不取系统时钟。
 */

/**
 * 烛光规格（不可变，外部只读）。
 *
 * @property warmth 暖度 [0,1]，由环境亮度反向推得：越暗越暖。
 * @property breath 呼吸强度 [0.85, 1.0]；夜间随暖度反向，白天恒 1.0（判据③④）。
 * @property tempK 色温（K）；夜间量化到 100 的倍数，白天回落 6500（判据②④）。
 */
data class LampSpec(
    val warmth: Float,
    val breath: Float,
    val tempK: Int,
)

/**
 * 烛光状态快照（不可变，外部只读）。
 *
 * @property spec 归一化之后的烛光规格。
 * @property nightMode 当前是否夜间模式。
 */
data class LampState(
    val spec: LampSpec,
    val nightMode: Boolean,
)

/** 事件封闭集合：设环境亮度 / 设夜间开关 / 复位；迁移规则收口在 [LampglowHost]。 */
sealed interface LampglowEvent {
    /** 设环境亮度 level；钳到 [0,1]，连续相同值幂等（判据①⑤）。 */
    data class SetAmbient(val level: Float) : LampglowEvent

    /** 设夜间模式；非夜间回落中性色温与满呼吸（判据④）。 */
    data class SetNight(val flag: Boolean) : LampglowEvent

    /** 复位到未设环境态。 */
    data object Reset : LampglowEvent
}

/** 处置标记：常规接受 / 亮度钳制 / 色温量化 / 白天回落 / 幂等重复 / 拒入。 */
enum class LampglowMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 环境亮度越界被钳回 [0, 1]。 */
    CLAMPED,

    /** 色温向下取整到 100 的倍数。 */
    QUANTIZED,

    /** 非夜间模式回落 6500 与满呼吸。 */
    RESET,

    /** 与上一次相同的环境亮度，幂等无改动。 */
    IDEMPOTENT,

    /** Failed 下被挡回的动作。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded(有 clamped/quantized) / Empty(未设环境) / Failed(携带 reason)。 */
enum class LampglowStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
