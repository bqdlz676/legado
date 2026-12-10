package io.legado.app.core.host.flingstop

/**
 * 惯性停止帧表模型（纯 JVM 纯数据，不持有 View / 平台类型）。
 *
 * 口径：由初速度与逐帧保留系数排出前 8 帧的位移表，给出停止帧号。
 * friction 为每帧保留千分比，取值 0–1000：0 表示下帧速度归零，1000 表示速度不衰减。
 *
 * 数学约定（全整数，中间量走 Long 防溢出）：
 * - 帧间隔固定 [StopSpec.FRAME_INTERVAL_MS] 毫秒；
 * - 帧位移 delta_i = v_i * 16 / 1000，符号随速度；
 * - 下一帧速度 v_{i+1} = v_i * friction / 1000；
 * - 停止帧号取首个 |v_{i+1}| < 容差的帧；8 帧内未停则记 -1 出表。
 */

/**
 * 停止帧表参数契约；钳制由 Host 完成。
 *
 * 预留，尚未接线：当前 Host 直接取事件入参 friction，未构造本实例，[friction] 字段暂未读取。
 */
data class StopSpec(
    val friction: Int,
) {

    companion object {
        /** 保留系数下限：下帧速度归零。 */
        const val FRICTION_MIN: Int = 0

        /** 保留系数上限：速度逐帧不衰减。 */
        const val FRICTION_MAX: Int = 1000

        /** 默认保留：每帧保留八成，数帧内自然收手。 */
        const val DEFAULT_FRICTION: Int = 800

        /** 帧间隔（毫秒）：对齐常规 60fps 节奏。 */
        const val FRAME_INTERVAL_MS: Int = 16

        /** 出表帧数：只排前 8 帧。 */
        const val FRAME_COUNT: Int = 8

        /** 停止帧号占位：8 帧后仍在滑动。 */
        const val STOP_FRAME_NONE: Int = -1

        /** 首帧前已静止：初速度低于容差。 */
        const val STOP_FRAME_ZERO: Int = 0

        /** 速度收口容差（px/s）：绝对值低于此值视为停稳。 */
        const val VELOCITY_EPSILON: Int = 1

        /** 初速度绝对值上限：超出视为非法输入。 */
        const val MAX_VELOCITY: Int = 1_000_000
    }
}

/**
 * 单帧位移记录（不可变）。
 *
 * @property frameIndex 帧号，从 1 起。
 * @property velocityPxS 该帧起始速度（带符号，px/s）。
 * @property deltaPx 该帧位移（带符号，px）。
 */
data class FrameDwell(
    val frameIndex: Int,
    val velocityPxS: Int,
    val deltaPx: Int,
)

/**
 * 一次停止规划的只读快照。
 *
 * @property velocityPxS 入参初速度（带符号，px/s）。
 * @property friction 生效保留系数 0–1000。
 * @property frames 前 8 帧位移表；停稳之后的帧补零。
 * @property stopFrame 停止帧号；0 首帧前静止，-1 八帧后仍在滑。
 * @property stopped 是否已在表内收口。
 * @property nowMs 规划时刻（外部入参，本层不读系统钟）。
 */
data class StopSnapshot(
    val velocityPxS: Int,
    val friction: Int,
    val frames: List<FrameDwell>,
    val stopFrame: Int,
    val stopped: Boolean,
    val nowMs: Long,
) {

    companion object {
        /** 空基线：未规划，帧表补零。 */
        val Empty: StopSnapshot = StopSnapshot(
            velocityPxS = 0,
            friction = StopSpec.DEFAULT_FRICTION,
            frames = emptyList(),
            stopFrame = StopSpec.STOP_FRAME_ZERO,
            stopped = true,
            nowMs = 0L,
        )
    }
}

/** 最近一次事件的处置标记。 */
enum class StopMark {
    /** 常规完成规划且表内收口。 */
    PLAIN,

    /** 保留系数越界被钳制。 */
    CLAMPED,

    /** 八帧后仍在滑动，停止帧号出表。 */
    OUT_OF_TABLE,

    /** 事件被拒（速度溢出）。 */
    REJECTED,
}

/** 宿主显式四态封闭集合。 */
sealed interface StopHostState {

    /** 输入合法且表内收口。 */
    data class Ready(val snapshot: StopSnapshot) : StopHostState

    /** 系数被钳制，或停止帧号出表。 */
    data class Degraded(val snapshot: StopSnapshot, val reason: String) : StopHostState

    /** 尚未完成一次规划。 */
    data class Empty(val snapshot: StopSnapshot) : StopHostState

    /** 收到非法输入，终端语义。 */
    data class Failed(val snapshot: StopSnapshot, val reason: String) : StopHostState
}

/** 停止规划事件封闭集合；迁移规则收口在 [FlingstopHost]。 */
sealed interface StopEvent {

    /** 按初速度与保留系数排出前 8 帧位移表。 */
    data class Plan(
        val velocityPxS: Int,
        val friction: Int,
        val nowMs: Long,
    ) : StopEvent

    /** 全量复位：回到未规划基线；累计统计不清零。 */
    data object Reset : StopEvent
}
