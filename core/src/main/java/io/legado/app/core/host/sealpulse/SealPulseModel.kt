package io.legado.app.core.host.sealpulse

/**
 * 印章脉冲状态契约（东方美学；盖印如暖金辉光下按落一方朱印，压力映射墨色浓淡，
 * 纯 JVM 内核，不持有 UI / 平台类型）。
 *
 * 本包与其他 host 子目录互不 import：规格、状态快照、事件封闭集合、处置标记、
 * 阶段枚举与四态枚举各自在此声明；时间由事件携带，Host 不取系统时钟。
 */

/**
 * 印章规格（不可变，外部只读）。
 *
 * @property sizeDp 印面尺寸 dp，钳到 [24, 96]（判据②）。
 * @property pressure 按压力度，归一到 [0,1]。
 * @property inkDensity 墨色浓度，线性映射区间 [0.2, 1.0]（判据①）。
 */
data class SealSpec(
    val sizeDp: Float,
    val pressure: Float,
    val inkDensity: Float,
)

/**
 * 印章状态快照（不可变，外部只读）。
 *
 * @property spec 归一化之后的规格。
 * @property phase 当前阶段名（IDLE / PRESSED / STAMPED），与 [SealPhase.name] 逐字一致。
 * @property pulseCount 累计盖印次数。
 */
data class SealState(
    val spec: SealSpec,
    val phase: String,
    val pulseCount: Int,
)

/** 事件封闭集合：按下、抬起、规格下发、复位；迁移规则收口在 [SealPulseHost]。 */
sealed interface SealPulseEvent {
    /** 按下盖印；压力线性映射墨色浓度（判据①④）。 */
    data class Press(val pressure: Float) : SealPulseEvent

    /** 抬起盖印；脉冲计数 +1 后直接回 IDLE，不依赖时间（判据⑤）。 */
    data object Release : SealPulseEvent

    /** 下发规格；尺寸越界钳制（判据②）。 */
    data class SetSpec(val spec: SealSpec) : SealPulseEvent

    /** 复位到未盖印态。 */
    data object Reset : SealPulseEvent
}

/** 处置标记：常规接受 / 浓度封顶 / 越界钳制 / 非法阶段 / 拒入 / 完成一次盖印。 */
enum class SealMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 压力超 1，浓度封顶 1.0（判据①）。 */
    SATURATED,

    /** 尺寸 / 浓度越界被钳回。 */
    CLAMPED,

    /** 阶段名解析失败，回落 IDLE（判据③）。 */
    INVALID,

    /** 非 IDLE 态重复按下，或无按压直接抬起（判据④）。 */
    REJECTED,

    /** 抬起后完成一次盖印，脉冲计数 +1（判据⑤）。 */
    STAMPED,
}

/** 宿主四态：Ready / Degraded(有 saturated/clamped/invalid) / Empty(未盖印) / Failed(携带 reason)。 */
enum class SealStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/** 盖印阶段白名单：IDLE 静置 / PRESSED 按落中 / STAMPED 已落印（判据③）。 */
enum class SealPhase {
    /** 静置，可接受按下。 */
    IDLE,

    /** 按落中，等待抬起。 */
    PRESSED,

    /** 已落印，短暂中间态后由 Host 直接回 IDLE（判据⑤，不依赖 Tick）。 */
    STAMPED;

    companion object {
        /** 未知名 / 空名回落 IDLE；白名单之外不计入合法阶段。 */
        fun fromName(raw: String?): SealPhase =
            entries.firstOrNull { it.name == raw } ?: IDLE
    }
}
