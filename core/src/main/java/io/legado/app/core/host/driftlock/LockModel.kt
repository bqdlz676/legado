package io.legado.app.core.host.driftlock

/**
 * 陀螺仪视差漂移 · 锁定模型（纯 JVM 纯数据，不持有任何 UI / 平台类型）。
 *
 * 本包独立声明自己的锁定判定结果与状态封闭集合，不引用其他 host 包。
 * 位移以整数像素计；全链路只走整数，不出现浮点。
 */

/**
 * 锁定判定快照（不可变，外部只读）。
 *
 * @property dx 当前位移 x。
 * @property dy 当前位移 y。
 * @property locked 锁定位开关：true 表示漂移已被锁定。
 * @property driftAllowed 是否仍允许漂移；锁定态恒为 false。
 * @property stepX 锁定后每帧归零步长 x（朝零方向，符号随位移）；未锁定或已归零时为 0。
 * @property stepY 锁定后每帧归零步长 y；未锁定或已归零时为 0。
 * @property recoverFrames 按固定步长把当前位移归零所需帧数；未锁定或已归零时为 0。
 * @property lockedAbs 当前位移的曼哈顿长度（|dx| + |dy|）。
 */
data class LockState(
    val dx: Int,
    val dy: Int,
    val locked: Boolean,
    val driftAllowed: Boolean,
    val stepX: Int,
    val stepY: Int,
    val recoverFrames: Int,
    val lockedAbs: Int,
)

/**
 * 事件封闭集合：视觉侧推入锁定开关与当前位移，收口规则全部落在 [LockHost]。
 * 时间一律由调用方以 [nowMs] 入参带入，宿主内部不读系统时钟。
 */
sealed interface LockEvent {

    /** 一次锁定开关采样：当前位移与锁定位状态。 */
    data class Toggle(
        val dx: Int,
        val dy: Int,
        val locked: Boolean,
        val nowMs: Long,
    ) : LockEvent

    /** 非法输入兜底通道：配置无法解析时进入 Failed。 */
    data class Invalid(
        val reason: String,
        val nowMs: Long,
    ) : LockEvent

    /** 复位：清空锁定结果。 */
    data object Reset : LockEvent
}

/** 处置标记：[PLAIN] 原样采纳；[CLAMPED] 位移越界已钳制；[INVALID] 输入非法；[DEGRADED] 降级处置。 */
enum class LockVerdict { PLAIN, CLAMPED, INVALID, DEGRADED }

/**
 * 宿主四态封闭集合：
 * [Ready] 开关与位移合法，已出判定；
 * [Degraded] 位移越界，已按量程钳制后出判定；
 * [Empty] 锁定且位移已归零，无漂移可拦；
 * [Failed] 输入非法或无法解析。
 */
sealed interface LockStage {
    data object Ready : LockStage
    data object Degraded : LockStage
    data object Empty : LockStage
    data object Failed : LockStage
}
