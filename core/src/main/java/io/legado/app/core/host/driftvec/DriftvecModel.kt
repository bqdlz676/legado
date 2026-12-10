package io.legado.app.core.host.driftvec

/**
 * 陀螺仪视差漂移 · 矢量模型（纯 JVM 纯数据，不持有任何 UI / 平台类型）。
 *
 * 本包独立声明自己的采样结果与状态封闭集合，不引用其他 host 包。
 * 角度以整数度计（-90…90），位移以整数像素计；全链路只走整数，不出现浮点。
 */

/**
 * 二维整数矢量：既可表示输入倾角，也可表示目标位移。
 *
 * @property x 横轴分量。
 * @property y 纵轴分量。
 */
data class VecPoint(
    val x: Int,
    val y: Int,
)

/**
 * 矢量快照（不可变，外部只读）。
 *
 * @property angleX 参与计算的倾角 x；越界输入在此为钳制后的取值。
 * @property angleY 参与计算的倾角 y；越界输入在此为钳制后的取值。
 * @property maxDisplacement 单轴最大位移（像素，非负）。
 * @property dx 目标位移 x，已钳制到 [-maxDisplacement, maxDisplacement]。
 * @property dy 目标位移 y，已钳制到 [-maxDisplacement, maxDisplacement]。
 * @property boundaryTouched 是否触及任一单轴边界（|dx| 或 |dy| 等于最大位移）。
 * @property clamped 原始倾角是否曾越界并被钳制。
 */
data class VecState(
    val angleX: Int,
    val angleY: Int,
    val maxDisplacement: Int,
    val dx: Int,
    val dy: Int,
    val boundaryTouched: Boolean,
    val clamped: Boolean,
)

/**
 * 事件封闭集合：视觉侧推入倾角采样，收口规则全部落在 [DriftvecHost]。
 * 时间一律由调用方以 [nowMs] 入参带入，宿主内部不读系统时钟。
 */
sealed interface VecEvent {

    /** 一次倾角采样：x/y 倾角与单轴最大位移。 */
    data class Tilt(
        val angleX: Int,
        val angleY: Int,
        val maxDisplacement: Int,
        val nowMs: Long,
    ) : VecEvent

    /** 复位：清空位移结果，回到空快照。 */
    data object Reset : VecEvent
}

/** 处置标记：[PLAIN] 原样采纳；[CLAMPED] 倾角越界已钳制；[INVALID] 配置非法；[DEGRADED] 降级处置（预留，尚未接线：越界钳制当前标 CLAMPED）。 */
enum class VecVerdict { PLAIN, CLAMPED, INVALID, DEGRADED }

/**
 * 宿主四态封闭集合：
 * [Ready] 倾角合法且最大位移为正；
 * [Degraded] 倾角越界，已按 ±90 钳制后出位移；
 * [Empty] 最大位移为 0，画面无可漂移；
 * [Failed] 最大位移为负等非法配置。
 */
sealed interface VecStage {
    data object Ready : VecStage
    data object Degraded : VecStage
    data object Empty : VecStage
    data object Failed : VecStage
}
