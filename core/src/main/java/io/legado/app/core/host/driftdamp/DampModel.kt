package io.legado.app.core.host.driftdamp

/**
 * 陀螺仪视差漂移 · 阻尼模型（纯 JVM 纯数据，不持有任何 UI / 平台类型）。
 *
 * 本包独立声明自己的帧推进结果与状态封闭集合，不引用其他 host 包。
 * 位移以整数像素计，阻尼以千分比（0…1000）计；全链路只走整数，不出现浮点。
 */

/**
 * 二维整数位移点：当前帧位置或目标位置。
 *
 * @property x 横轴分量。
 * @property y 纵轴分量。
 */
data class DampPoint(
    val x: Int,
    val y: Int,
)

/**
 * 阻尼快照（不可变，外部只读）。
 *
 * @property currentX 本帧起始位移 x。
 * @property currentY 本帧起始位移 y。
 * @property targetX 目标位移 x。
 * @property targetY 目标位移 y。
 * @property nextX 推进一帧后的位移 x。
 * @property nextY 推进一帧后的位移 y。
 * @property residual 残余距离（曼哈顿距离：|targetX-nextX| + |targetY-nextY|）。
 * @property still 是否已静止：残余距离 ≤ 1 视为静止。
 * @property dampingPerMille 生效阻尼千分比；非法值在 Failed 态原样保留作诊断。
 */
data class DampState(
    val currentX: Int,
    val currentY: Int,
    val targetX: Int,
    val targetY: Int,
    val nextX: Int,
    val nextY: Int,
    val residual: Int,
    val still: Boolean,
    val dampingPerMille: Int,
)

/**
 * 事件封闭集合：视觉侧推入帧推进请求，收口规则全部落在 [DampHost]。
 * 时间一律由调用方以 [nowMs] 入参带入，宿主内部不读系统时钟。
 */
sealed interface DampEvent {

    /** 一帧阻尼推进：当前位移、目标位移、阻尼千分比。 */
    data class Damp(
        val currentX: Int,
        val currentY: Int,
        val targetX: Int,
        val targetY: Int,
        val dampingPerMille: Int,
        val nowMs: Long,
    ) : DampEvent

    /** 复位：清空帧推进结果。 */
    data object Reset : DampEvent
}

/** 处置标记：[PLAIN] 原样采纳；[CLAMPED] 阻尼越界已钳制；[INVALID] 阻尼非法；[DEGRADED] 降级处置。 */
enum class DampVerdict { PLAIN, CLAMPED, INVALID, DEGRADED }

/**
 * 宿主四态封闭集合：
 * [Ready] 阻尼合法且存在待收敛位移；
 * [Degraded] 阻尼超过 1000，已钳到满阻尼；
 * [Empty] 当前与目标均为 (0,0)，无可收敛；
 * [Failed] 阻尼为负等非法取值。
 */
sealed interface DampStage {
    data object Ready : DampStage
    data object Degraded : DampStage
    data object Empty : DampStage
    data object Failed : DampStage
}
