package io.legado.app.ui.map.sandbox

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.round

/**
 * 沙盘视角状态机（纯 JVM，切片-06 §视角操控）。
 *
 * 手势口径：
 *  - 单指拖动 → 水平旋转 + 上下倾斜，倾角上限 [SandboxConfig.TILT_MAX_DEG]；
 *  - 双指捏合 → 缩放，距地面 [SandboxConfig.CAMERA_MIN_DISTANCE] ~ [CAMERA_MAX_DISTANCE]；
 *  - 双指同时滑动 → 平移视角，此期间锁定旋转，相机只水平移动；
 *  - 双击空地 → 重置视角到默认位置；双击棋子 → 飞到棋子正上方 45° 俯瞰。
 *
 * 模型只存数值与钳制规则，手势坐标到位移的换算由 Compose 壳层完成。
 *
 * ── 手感层（GOTY 口径，2026-12-18 追加）──
 * 三条硬口径，全部纯 JVM 可单测：
 *  1. 拖动必须 1:1 跟手，绝不做平滑：任何"补间"都会让手指觉得画面黏在糖浆里；
 *  2. 松手后按末段实测角速度滑行，速度按指数衰减，约 1.1s 内自然停稳（拨实心球）；
 *  3. 程序化转场（双击重置）走临界阻尼弹簧，不瞬移；且任何一次按下都能立刻打断。
 * 为什么指数而非线性：线性衰减在末段速度突变到零，观感是"撞墙"；指数衰减到 1% 再归零，
 * 观感是"滑进棉花"。为什么用闭式积分而非逐帧累乘：逐帧累乘在 30/60/120/144Hz 下终值不同，
 * 同一发手势在不同机器上手感不一致——闭式积分保证帧率无关。
 */
class CameraRig(
    var focus: LatLng,
    var yawDeg: Double = DEFAULT_YAW_DEG,
    var tiltDeg: Double = DEFAULT_TILT_DEG,
    var distance: Double = DEFAULT_DISTANCE,
    var panEastKm: Double = 0.0,
    var panNorthKm: Double = 0.0,
) {

    /** 平移期间锁定旋转：true 时 rotateBy 不改变朝向。 */
    var rotationLocked: Boolean = false
        private set

    /** 默认俯瞰倾角。 */
    val defaultTilt: Double get() = DEFAULT_TILT_DEG

    // ── 惯性（松手滑行）──
    private var vYaw = 0.0
    private var vTilt = 0.0

    /** 缩放在对数空间滑行：距离 90→180 与 300→600 的手感必须一致。 */
    private var vLogDist = 0.0

    // ── 转场（临界阻尼弹簧）──
    private var animating = false
    private var animYaw = 0.0
    private var animTilt = 0.0
    private var animLogDist = 0.0
    private var animVYaw = 0.0
    private var animVTilt = 0.0
    private var animVLogDist = 0.0

    /** 水平旋转（deltaYawDeg）与上下倾斜（deltaTiltDeg）。手指一动即打断惯性/转场。 */
    fun rotateBy(deltaYawDeg: Double, deltaTiltDeg: Double) {
        if (rotationLocked) return
        cancelMotion()
        yawDeg = normalizeYaw(yawDeg + deltaYawDeg)
        tiltDeg = (tiltDeg + deltaTiltDeg).coerceIn(0.0, SandboxConfig.TILT_MAX_DEG)
    }

    /** 双指捏合缩放：factor>1 拉远，<1 拉近；距离钳制在 90~560 单位。 */
    fun pinchZoom(factor: Double) {
        if (factor <= 0.0) return
        cancelMotion()
        distance = (distance * factor).coerceIn(
            SandboxConfig.CAMERA_MIN_DISTANCE,
            SandboxConfig.CAMERA_MAX_DISTANCE,
        )
    }

    /**
     * 双指捏合手势入口（Compose 的 zoom 语义）：zoom > 1 是捏开＝放大。
     * 屏幕缩放与镜头距离反向，这里取倒数交给 [pinchZoom]；跟手是底线，不能让用户反过来学。
     */
    fun onPinchGesture(gestureZoom: Float) {
        if (gestureZoom <= 0f) return
        pinchZoom(1.0 / gestureZoom.toDouble())
    }

    /** 双指同滑平移：进入平移态锁旋转，结束后由 [endPan] 解锁。 */
    fun panBy(deltaEastKm: Double, deltaNorthKm: Double) {
        rotationLocked = true
        panEastKm += deltaEastKm
        panNorthKm += deltaNorthKm
    }

    /** 平移手势结束，恢复旋转可用。 */
    fun endPan() {
        rotationLocked = false
    }

    /**
     * 松手惯性：把壳层实测的末段角速度交给相机继续滑行。
     *
     * @param yawVelDegPerSec 水平角速度（°/s）
     * @param tiltVelDegPerSec 倾角速度（°/s）
     */
    fun flingRotate(yawVelDegPerSec: Double, tiltVelDegPerSec: Double) {
        animating = false
        vYaw = yawVelDegPerSec.coerceIn(-MAX_FLING_DEG_PER_SEC, MAX_FLING_DEG_PER_SEC)
        vTilt = tiltVelDegPerSec.coerceIn(-MAX_FLING_DEG_PER_SEC, MAX_FLING_DEG_PER_SEC)
    }

    /** 松手惯性：缩放在对数空间的滑行速度（ln 单位/秒），正为拉远。 */
    fun flingZoom(logScalePerSec: Double) {
        animating = false
        vLogDist = logScalePerSec.coerceIn(-MAX_FLING_LOG_PER_SEC, MAX_FLING_LOG_PER_SEC)
    }

    /** 立刻掐掉惯性与转场：手指落下的第一件事。 */
    fun cancelMotion() {
        animating = false
        vYaw = 0.0
        vTilt = 0.0
        vLogDist = 0.0
        animVYaw = 0.0
        animVTilt = 0.0
        animVLogDist = 0.0
    }

    /** 相机是否仍在动（惯性或转场）。壳层据此决定要不要继续逐帧推进、以及什么时候停机省电。 */
    val isSettling: Boolean
        get() = animating ||
            abs(vYaw) > ROT_STOP_VEL ||
            abs(vTilt) > ROT_STOP_VEL ||
            abs(vLogDist) > ZOOM_STOP_VEL

    /**
     * 每帧推进。dt 由壳层帧时钟给出，本方法对帧率不敏感：
     * 相同手势在 30Hz / 60Hz / 144Hz 下终值一致（闭式积分 + 固定子步长弹簧）。
     */
    fun update(dtSec: Double) {
        if (dtSec <= 0.0) return
        val dt = dtSec.coerceAtMost(MAX_STEP_SEC)
        if (animating) stepSpring(dt) else stepCoast(dt)
    }

    /** 双击空地：重置视角到默认位置，平移量清零。保持瞬时的旧语义（单测依赖）。 */
    fun reset() {
        cancelMotion()
        yawDeg = DEFAULT_YAW_DEG
        tiltDeg = DEFAULT_TILT_DEG
        distance = DEFAULT_DISTANCE
        panEastKm = 0.0
        panNorthKm = 0.0
        rotationLocked = false
    }

    /** 双击空地（产品口径）：重置视角但走弹簧过渡，不瞬移。 */
    fun resetAnimated() {
        panEastKm = 0.0
        panNorthKm = 0.0
        rotationLocked = false
        startSpring(DEFAULT_YAW_DEG, DEFAULT_TILT_DEG, DEFAULT_DISTANCE)
    }

    /** 双击棋子：镜头飞到棋子正上方 [SandboxConfig.PIECE_FLYOVER_TILT_DEG] 俯瞰位（瞬时，等价电影硬切）。 */
    fun flyOver(target: LatLng) {
        cancelMotion()
        focus = target
        tiltDeg = SandboxConfig.PIECE_FLYOVER_TILT_DEG
        distance = SandboxConfig.CAMERA_MIN_DISTANCE +
            (SandboxConfig.CAMERA_MAX_DISTANCE - SandboxConfig.CAMERA_MIN_DISTANCE) * 0.15
        panEastKm = 0.0
        panNorthKm = 0.0
        rotationLocked = false
    }

    // ── 内部推进 ──

    private fun stepCoast(dt: Double) {
        val k = exp(-dt / INERTIA_TAU_SEC)
        yawDeg = normalizeYaw(yawDeg + vYaw * INERTIA_TAU_SEC * (1.0 - k))
        tiltDeg = (tiltDeg + vTilt * INERTIA_TAU_SEC * (1.0 - k))
            .coerceIn(0.0, SandboxConfig.TILT_MAX_DEG)
        vYaw *= k
        vTilt *= k
        // 停稳阈值按「每帧位移可忽略」取：1.2°/s 在 60fps 下是 0.02°/帧，肉眼不可见。
        if (abs(vYaw) < ROT_STOP_VEL) vYaw = 0.0
        if (abs(vTilt) < ROT_STOP_VEL) vTilt = 0.0

        if (vLogDist != 0.0) {
            val kz = exp(-dt / ZOOM_TAU_SEC)
            distance = (distance * exp(vLogDist * ZOOM_TAU_SEC * (1.0 - kz)))
                .coerceIn(SandboxConfig.CAMERA_MIN_DISTANCE, SandboxConfig.CAMERA_MAX_DISTANCE)
            vLogDist *= kz
            if (abs(vLogDist) < ZOOM_STOP_VEL) vLogDist = 0.0
        }
    }

    private fun stepSpring(dt: Double) {
        var remaining = dt
        while (remaining > 1e-6) {
            val h = if (remaining > SPRING_SUBSTEP_SEC) SPRING_SUBSTEP_SEC else remaining
            remaining -= h

            // 误差取「当前 − 目标」：弹簧力 = −ω²·误差 才朝目标收；写成「目标 − 当前」会把镜头推离目标。
            val eYaw = shortestAngleDeg(yawDeg - animYaw)
            animVYaw += (-2.0 * SPRING_OMEGA * animVYaw - SPRING_OMEGA * SPRING_OMEGA * eYaw) * h
            yawDeg = normalizeYaw(yawDeg + animVYaw * h)

            val eTilt = tiltDeg - animTilt
            animVTilt += (-2.0 * SPRING_OMEGA * animVTilt - SPRING_OMEGA * SPRING_OMEGA * eTilt) * h
            tiltDeg = (tiltDeg + animVTilt * h).coerceIn(0.0, SandboxConfig.TILT_MAX_DEG)

            val eLog = ln(distance) - animLogDist
            animVLogDist += (-2.0 * SPRING_OMEGA * animVLogDist - SPRING_OMEGA * SPRING_OMEGA * eLog) * h
            distance = (distance * exp(animVLogDist * h))
                .coerceIn(SandboxConfig.CAMERA_MIN_DISTANCE, SandboxConfig.CAMERA_MAX_DISTANCE)
        }
        val settled = abs(shortestAngleDeg(animYaw - yawDeg)) < POS_EPS &&
            abs(animTilt - tiltDeg) < POS_EPS &&
            abs(animLogDist - ln(distance)) < POS_LOG_EPS &&
            abs(animVYaw) < SPRING_STOP_VEL &&
            abs(animVTilt) < SPRING_STOP_VEL &&
            abs(animVLogDist) < SPRING_STOP_VEL
        if (settled) {
            yawDeg = normalizeYaw(animYaw)
            tiltDeg = animTilt.coerceIn(0.0, SandboxConfig.TILT_MAX_DEG)
            distance = exp(animLogDist)
                .coerceIn(SandboxConfig.CAMERA_MIN_DISTANCE, SandboxConfig.CAMERA_MAX_DISTANCE)
            animating = false
            animVYaw = 0.0
            animVTilt = 0.0
            animVLogDist = 0.0
        }
    }

    private fun startSpring(yaw: Double, tilt: Double, dist: Double) {
        vYaw = 0.0
        vTilt = 0.0
        vLogDist = 0.0
        animating = true
        animYaw = normalizeYaw(yaw)
        animTilt = tilt.coerceIn(0.0, SandboxConfig.TILT_MAX_DEG)
        animLogDist = ln(dist.coerceIn(SandboxConfig.CAMERA_MIN_DISTANCE, SandboxConfig.CAMERA_MAX_DISTANCE))
        animVYaw = 0.0
        animVTilt = 0.0
        animVLogDist = 0.0
    }

    companion object {
        const val DEFAULT_YAW_DEG: Double = 0.0
        const val DEFAULT_TILT_DEG: Double = 35.0
        const val DEFAULT_DISTANCE: Double = 300.0

        // 惯性时间常数：τ=0.22s 时 1.1s 后速度衰减到约 0.7%，与"拨实心球"的体感对齐。
        private const val INERTIA_TAU_SEC = 0.22

        // 缩放惯性略快：捏合本来就是连续输入，松手后拖太久会显得"刹不住"。
        private const val ZOOM_TAU_SEC = 0.18

        // 上限防止极端快速滑动把画面甩飞：540°/s 约等于每秒一圈半。
        private const val MAX_FLING_DEG_PER_SEC = 540.0
        private const val MAX_FLING_LOG_PER_SEC = 3.0
        // 三档停稳阈值分开：旋转按 °/s，缩放在 ln 空间，弹簧按收敛速度。
        private const val ROT_STOP_VEL = 1.2
        private const val ZOOM_STOP_VEL = 0.05
        private const val SPRING_STOP_VEL = 0.05

        // 单帧最多推进 50ms：掉帧/后台回来的大 dt 不能把相机一步推穿。
        private const val MAX_STEP_SEC = 0.05

        // 临界阻尼弹簧参数：ω=15rad/s 时约 0.42s 视觉落定，既果断又不生硬；最坏 160° 大转也在 1s 内判稳。
        private const val SPRING_OMEGA = 15.0
        private const val SPRING_SUBSTEP_SEC = 1.0 / 240.0
        private const val POS_EPS = 0.05
        private const val POS_LOG_EPS = 1e-3

        /** 角度归一到 [0,360)。 */
        fun normalizeYaw(v: Double): Double = ((v % 360.0) + 360.0) % 360.0

        /** 取最短转向差，避免 359°→1° 时反向绕一整圈。 */
        fun shortestAngleDeg(delta: Double): Double = delta - 360.0 * round(delta / 360.0)
    }
}