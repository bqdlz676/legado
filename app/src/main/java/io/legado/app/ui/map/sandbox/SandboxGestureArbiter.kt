package io.legado.app.ui.map.sandbox

import kotlin.math.hypot

/**
 * 手势仲裁（纯 JVM）。
 *
 * 规格 §六 的口径：键位矩形列入手势不探测区；短点 <0.3s 走气泡、长按 ≥0.4s 走放大镜，
 * 「分区零冲突」。0.3~0.4s 之间是 100ms 死区——规格没写这一带怎么办。
 *
 * 这里把死区判成 Tap，理由：按了 0.35s 又没动的人，意图就是「点」，只是手慢了半拍。
 * 判成 Ignore 会让界面在这 100ms 里毫无反应，用户会以为没点到又补一下，反而多一次误触。
 *
 * 为什么做成「输入完整手势事实、输出唯一结论」的纯函数，而不是带计时器的状态机：
 * 状态机需要跑真实时钟才验得动，本线禁本地编译、也没有真机；而纯函数可以把
 * 「每一种时长 × 位移 × 是否在键位区」的组合穷举完，冲突与否当场可判。
 */
sealed interface SandboxGesture {
    /** 落在键位不探测区，全部手势都不认。 */
    data object Blocked : SandboxGesture

    /** 短点：出气泡。 */
    data object Tap : SandboxGesture

    /** 长按：出放大镜。 */
    data object LongPress : SandboxGesture

    /** 拖动：平移画布。 */
    data object Drag : SandboxGesture
}

object SandboxGestureArbiter {

    /** 短点上限（ms），严格小于此值算短点。 */
    const val TAP_MS = 300L

    /** 长按下限（ms），大于等于此值算长按。 */
    const val LONG_PRESS_MS = 400L

    /** 移动容差（dp）：超过即判拖动，避免手指轻微抖动把点击吃成拖动。 */
    const val SLOP = 8f

    /**
     * 一次手势的完整事实。全部字段都是手势结束后可确定的量，不含时钟。
     *
     * @param durationMs 从按下到抬起的毫秒数
     * @param dx 水平位移（dp）
     * @param dy 垂直位移（dp）
     * @param startInKeyRect 按下点是否落在键位矩形内
     */
    data class Fact(
        val durationMs: Long,
        val dx: Float = 0f,
        val dy: Float = 0f,
        val startInKeyRect: Boolean = false,
    )

    /**
     * 唯一结论。判定顺序是有意排的：
     * 1. 键位区优先——落在不探测区就不可能变成任何手势；
     * 2. 位移次之——拖过容差就是拖动，不管按了多久（长按后拖动也应平移，不应出放大镜）；
     * 3. 最后才看时长。
     */
    fun resolve(fact: Fact): SandboxGesture =
        resolve(fact.durationMs, fact.dx, fact.dy, fact.startInKeyRect)

    /**
     * 标量重载：点按热路径直接传四个字段，不 new [Fact]；判定顺序与 [resolve] 完全同源。
     */
    fun resolve(
        durationMs: Long,
        dx: Float,
        dy: Float,
        startInKeyRect: Boolean,
    ): SandboxGesture {
        if (startInKeyRect) return SandboxGesture.Blocked
        if (moved(dx, dy)) return SandboxGesture.Drag
        if (durationMs >= LONG_PRESS_MS) return SandboxGesture.LongPress
        return SandboxGesture.Tap
    }

    /** 位移是否超过容差。非法输入（NaN）按未移动处理，避免判成拖动把点击吃掉。 */
    fun moved(fact: Fact): Boolean = moved(fact.dx, fact.dy)

    /** 标量位移判定重载。 */
    fun moved(dx: Float, dy: Float): Boolean {
        if (!dx.isFinite() || !dy.isFinite()) return false
        return hypot(dx.toDouble(), dy.toDouble()) > SLOP
    }

    /**
     * 该时长是否落在死区（TAP_MS .. LONG_PRESS_MS 左闭右开）。
     * 死区判成 Tap，但单独暴露这个判断，便于验收方核对「死区确实存在且被显式处理」。
     */
    fun inDeadZone(durationMs: Long): Boolean =
        durationMs >= TAP_MS && durationMs < LONG_PRESS_MS
}
