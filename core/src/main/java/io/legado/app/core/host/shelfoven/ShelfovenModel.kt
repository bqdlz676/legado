package io.legado.app.core.host.shelfoven

/**
 * 书架烘托状态契约（东方美学：进书架时暖光如炉火渐起，按停留时长与在册书数推亮度，
 * 纯 JVM 内核，不持有 UI / 平台类型）。
 *
 * 本包与其他 host 子目录互不 import：规格、状态快照、事件封闭集合、处置标记、
 * 阶段枚举与四态枚举各自在此声明；时间由事件携带，Host 不取系统时钟。
 */

/**
 * 烘托规格（不可变，外部只读）。
 *
 * @property elapsedMs 自进入书架起经过的毫秒数，由 Tick 以 (nowMs - atMs) 计算（判据②）。
 * @property bookCount 在册书数，钳到 [0, 200]（判据④）。
 */
data class OvenSpec(
    val elapsedMs: Long,
    val bookCount: Int,
)

/**
 * 烘托状态快照（不可变，外部只读）。
 *
 * @property spec 归一化之后的规格。
 * @property glow 暖光亮度，钳到 [0, 0.45]（判据③）。
 * @property settled 停留满 600ms 后烘托落定（判据⑤）。
 */
data class OvenState(
    val spec: OvenSpec,
    val glow: Float,
    val settled: Boolean,
)

/** 事件封闭集合：进入书架、心跳计时、离开书架、复位；迁移规则收口在 [ShelfovenHost]。 */
sealed interface ShelfovenEvent {
    /** 进入书架；携带进入时刻与在册书数（判据④）。 */
    data class Enter(val atMs: Long, val bookCount: Int) : ShelfovenEvent

    /** 心跳计时；elapsedMs 由 nowMs - atMs 推得（判据①②）。 */
    data class Tick(val nowMs: Long) : ShelfovenEvent

    /** 离开书架；烘托层熄灭，回到未进入态。 */
    data object Leave : ShelfovenEvent

    /** 复位到未进入态。 */
    data object Reset : ShelfovenEvent
}

/** 处置标记：常规接受 / 未进入空跳 / 越界钳制 / 落定 / 拒入。 */
enum class ShelfovenMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 未进入时收到 Tick，空跳不改动（判据①）。 */
    NOOP,

    /** 书数越界被钳回（判据④）。 */
    CLAMPED,

    /** 停留满 600ms，烘托落定（判据⑤）。 */
    SETTLED,

    /** nowMs 早于进入时刻，或 Failed 态挡回（判据②）。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded(有 clamped) / Empty(未进入) / Failed(携带 reason)。 */
enum class ShelfovenStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
