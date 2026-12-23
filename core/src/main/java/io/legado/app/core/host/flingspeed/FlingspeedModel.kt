package io.legado.app.core.host.flingspeed

/**
 * 滚动惯性初速度与剩余距离模型（纯 JVM 纯数据，不持有 View / 平台类型）。
 *
 * 口径：由一段位移与耗时估算初速度（整数 px/s，带方向），再按摩擦衰减系数
 * 估算速度衰减到 0 前还会滑出的距离。衰减系数 friction 为每秒损耗千分比，
 * 取值 0–1000：0 表示无摩擦、永不收敛；1000 表示当场骤停。
 *
 * 数学约定（全整数，中间量走 Long 防溢出）：
 * - v0 = displacement * 1000 / durationMs，符号随位移；
 * - 有摩擦时剩余距离 = |v0| * 1000 / friction；friction=1000 剩余为 0；
 * - friction=0 不收敛，剩余距离按上限封顶并记 Degraded。
 */

/** 摩擦衰减参数契约；钳制由 Host 完成，参数自身不携带「被改过」的痕迹。 */
data class SpeedSpec(
    val friction: Int,
) {

    companion object {
        /** 衰减系数下限：无摩擦，速度不衰减。 */
        const val FRICTION_MIN: Int = 0

        /** 衰减系数上限：当场骤停，下一时刻速度归零。 */
        const val FRICTION_MAX: Int = 1000

        /** 默认摩擦：每秒损耗两成，接近纸质书页的收手手感。 */
        const val DEFAULT_FRICTION: Int = 200

        /** 位移绝对值上限：超出视为非法输入，进 Failed 而非溢出。 */
        const val MAX_DISPLACEMENT: Long = 10_000_000L

        /** 不收敛时剩余距离的封顶值，防止除数为 0 时给出天文数字。 */
        const val MAX_REMAINING: Long = 10_000_000L

        /** 初速度绝对值上限：估算结果超出则截断并标记降级。 */
        const val MAX_VELOCITY: Int = 1_000_000
    }
}

/**
 * 一次速度估算的只读快照（不可变，外部只读）。
 *
 * @property displacementPx 采集到的位移（带符号，px）。
 * @property durationMs 采集耗时（毫秒）。
 * @property friction 生效的衰减系数 0–1000。
 * @property velocityPxS 估算初速度（带符号，px/s）。
 * @property remainingPx 衰减到 0 的剩余距离估算（px，非负）。
 * @property direction 运动方向：1 正向 / -1 反向 / 0 静止。
 * @property nowMs 采集时刻（外部入参，本层不读系统钟）。
 */
data class SpeedSnapshot(
    val displacementPx: Long,
    val durationMs: Long,
    val friction: Int,
    val velocityPxS: Int,
    val remainingPx: Long,
    val direction: Int,
    val nowMs: Long,
) {

    companion object {
        /** 空基线：未采集，全部归零。 */
        val Empty: SpeedSnapshot = SpeedSnapshot(
            displacementPx = 0L,
            durationMs = 0L,
            friction = SpeedSpec.DEFAULT_FRICTION,
            velocityPxS = 0,
            remainingPx = 0L,
            direction = 0,
            nowMs = 0L,
        )
    }
}

/** 最近一次事件的处置标记，供观测打点与单测断言。 */
enum class SpeedMark {
    /** 常规接受并完成估算。 */
    PLAIN,

    /** 衰减系数越界被双向钳制。 */
    CLAMPED,

    /** 无摩擦不收敛，剩余距离按上限封顶。 */
    UNBOUNDED,

    /** 事件被拒（耗时非法 / 位移溢出）。 */
    REJECTED,
}

/** 宿主显式四态封闭集合：Ready 正常估算 / Degraded 有钳制或封顶 / Empty 未采集 / Failed 非法输入。 */
sealed interface SpeedHostState {

    /** 输入合法且无降级痕迹。 */
    data class Ready(val snapshot: SpeedSnapshot) : SpeedHostState

    /** 出现过系数钳制，或无摩擦剩余距离被封顶。 */
    data class Degraded(val snapshot: SpeedSnapshot, val reason: String) : SpeedHostState

    /** 尚未完成一次有效采集。 */
    data class Empty(val snapshot: SpeedSnapshot) : SpeedHostState

    /** 收到非法非有限输入，终端语义。 */
    data class Failed(val snapshot: SpeedSnapshot, val reason: String) : SpeedHostState
}

/** 速度估算事件封闭集合；迁移规则收口在 [FlingspeedHost]。 */
sealed interface SpeedEvent {

    /** 采集一段位移并估算初速度与剩余距离；nowMs 由外部携带。 */
    data class Measure(
        val displacementPx: Long,
        val durationMs: Long,
        val friction: Int,
        val nowMs: Long,
    ) : SpeedEvent

    /** 全量复位：回到未采集基线；累计统计不清零。 */
    data object Reset : SpeedEvent
}
