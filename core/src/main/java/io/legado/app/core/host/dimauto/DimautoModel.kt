package io.legado.app.core.host.dimauto

/**
 * 时段自动定档纯数据模型（纯 JVM，不碰系统时钟）。
 *
 * 本包解决的问题：壳层下发 nowMs 与当日日出 / 日落时刻，本包收口当前昼夜分支，
 * 再叠加屏幕亮度算出目标护眼档位；跨夜（子夜前后）走同一夜间分支，档位不跳变。
 * 时间一律以 Long 毫秒入参，Host 不读取系统钟；独立声明事件、标记与状态枚举，
 * 不引用其他 host 包。
 */

/** 自动档位：DARK 深暗 / DIM 轻暗 / NORMAL 常规 / BRIGHT 明亮。 */
enum class AutoGrade {
    DARK,
    DIM,
    NORMAL,
    BRIGHT,
}

/**
 * 自动定档快照（不可变，外部只读）。
 *
 * @property grade 目标护眼档位。
 * @property isNight 当前是否落在夜间分支（日出前 / 日落后）。
 * @property brightness 屏幕亮度，合法域 [0, 1]。
 * @property nowMs 壳层下发的当前时刻（毫秒，Host 不解读时区）。
 */
data class AutoState(
    val grade: AutoGrade,
    val isNight: Boolean,
    val brightness: Float,
    val nowMs: Long,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [DimautoHost]。 */
sealed interface DimautoEvent {
    /** 下发当前时刻与当日日出 / 日落时刻（均为当日毫秒）。 */
    data class SetClock(val nowMs: Long, val sunriseMs: Long, val sunsetMs: Long) : DimautoEvent

    /** 下发屏幕亮度，合法域 [0, 1]。 */
    data class SetBrightness(val raw: Float) : DimautoEvent

    /** 复位到未初始化态。 */
    data object Reset : DimautoEvent
}

/** 本包内收口标记：常规 / 被拒 / 非法 / 越界钳制 / 夜间 / 白天 / 跨夜连续。 */
enum class DimautoMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非法输入（时刻顺序错 / 非有限浮点等），状态不变并进 Failed。 */
    INVALID,

    /** 亮度越界被钳在 [0, 1]。 */
    CLAMPED,

    /** 落在夜间分支。 */
    NIGHT,

    /** 落在白天分支。 */
    DAY,

    /** 与上一条读数同属夜间分支，跨夜连续未跳变。 */
    CONTINUITY,
}

/** 宿主四态：Ready / Degraded（亮度被钳制）/ Empty（未下发时刻或亮度）/ Failed（携带 reason）。 */
enum class DimautoStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
