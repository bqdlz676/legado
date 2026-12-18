package io.legado.app.ui.map.sandbox

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp

/**
 * 相机姿态快照（纯值对象，渲染层每帧只读）。
 *
 * 为什么不给可变引用：防止外部持有内部状态绕过弹簧直接改写，把「目标值 / 渲染值」分离破坏掉。
 */
data class CameraPose(
    val yawDeg: Double,
    val tiltDeg: Double,
    val distance: Double,
    val focus: LatLng,
    val settled: Boolean,
)

/**
 * 沙盘相机「目标值 / 渲染值」分离的阻尼逼近 + 惯性滑行（纯 JVM，零 Android 依赖）。
 *
 * 职责边界：
 *  - [aim] / [flyTo] 只写目标值；渲染值只能由 [advance] 推进。被手势打断时新目标从当前渲染值
 *    起算，不回头、不抖动（规格 §2.1「任何手势打断上一个动画时，新目标从当前渲染值起算」）。
 *  - 位置走一阶指数松弛：常规 [aim] 速率 ω=30/s（1% 收敛带约 153ms，落在规格 §7 的 120~180ms）；
 *    [flyTo] 飞越转场换慢档 ω=9.8/s（1% 收敛带约 470ms，落在规格 §2.1 的「双击棋子飞越 420~520ms」），
 *    收稳或被打断即回快档。单调逼近、无过冲；
 *    惯性由 [fling] 注入，按独立 τ=150ms 指数衰减。
 *  - 三个标量（yaw / tilt / distance）与 focus 经纬度各自独立在「度」上积分；focus 不经公里
 *    换算，避免跨纬度投影误差。
 *  - 只依赖 kotlin.math 与本包 LatLng / SandboxConfig / CameraRig 常量，可在纯 JVM 单测里驱动。
 */
class SandboxCameraSpring(
    startFocus: LatLng = LatLng(35.6, 112.0),
    startYawDeg: Double = CameraRig.DEFAULT_YAW_DEG,
    startTiltDeg: Double = CameraRig.DEFAULT_TILT_DEG,
    startDistance: Double = CameraRig.DEFAULT_DISTANCE,
) {

    // ── 目标值：aim / flyTo 只写这一组，渲染值不跟着动 ─────────────────────────────────
    private var targetYaw = startYawDeg
    private var targetTilt = startTiltDeg.coerceIn(TILT_MIN, TILT_MAX)
    private var targetDistance = startDistance.coerceIn(DIST_MIN, DIST_MAX)
    private var targetLat = startFocus.lat
    private var targetLng = startFocus.lng

    // ── 渲染值：只有 [step] 能推进，外部不可见 ─────────────────────────────────────────
    private var renderYaw = startYawDeg
    private var renderTilt = targetTilt
    private var renderDistance = targetDistance
    private var renderLat = targetLat
    private var renderLng = targetLng

    // ── 残余速度（仅用于 fling 形态与 settled 判定，不向渲染值额外注入能量）─────────
    private var vYaw = 0.0
    private var vTilt = 0.0
    private var vDistance = 0.0
    private var vLat = 0.0
    private var vLng = 0.0

    // ── 当前生效的松弛速率：aim 快档 ω=30/s，flyTo 慢档 ω=9.8/s（飞越要 420~520ms，不能一掌拍过去）──
    private var activeOmega = OMEGA

    // ── fling 惯性：独立 τ=150ms 指数衰减，总滑行量硬上限 ──────────────────────────────
    private var flingYaw = 0.0
    private var flingTilt = 0.0
    private var flingYawUsed = 0.0
    private var flingTiltUsed = 0.0

    /** 当前姿态快照：每次读取新构造一个 [CameraPose]，内部不复用可变集合。 */
    val pose: CameraPose
        get() = CameraPose(
            yawDeg = normalizeYaw(renderYaw),
            tiltDeg = renderTilt,
            distance = renderDistance,
            focus = LatLng(renderLat, renderLng),
            settled = isSettled(),
        )

    /** 只改目标值，不动渲染值：被打断时天然从当前渲染值起算，不回头不抖动。 */
    fun aim(
        yawDeg: Double? = null,
        tiltDeg: Double? = null,
        distance: Double? = null,
        focus: LatLng? = null,
    ) {
        if (yawDeg != null) targetYaw = yawDeg
        if (tiltDeg != null) targetTilt = tiltDeg.coerceIn(TILT_MIN, TILT_MAX)
        if (distance != null) targetDistance = distance.coerceIn(DIST_MIN, DIST_MAX)
        if (focus != null) {
            targetLat = focus.lat
            targetLng = focus.lng
        }
        activeOmega = OMEGA
    }

    /**
     * 飞越到指定点：位置 / 倾角 / 距离同时收敛，朝向（yaw）保持不变。
     * 默认距离取最近与最远量程之间 15% 处（与 CameraRig.flyOver 同一口径）。
     * 跨视点飞越走慢档（ω=9.8/s，1% 收敛带约 470ms，对应规格 §2.1 的 420~520ms）：
     * 与 aim 的 153ms 快档不是一个尺度，硬套同一 ω 会让飞越像瞬移。
     */
    fun flyTo(
        focus: LatLng,
        tiltDeg: Double = SandboxConfig.PIECE_FLYOVER_TILT_DEG,
        distance: Double = DIST_MIN + (DIST_MAX - DIST_MIN) * 0.15,
    ) {
        targetLat = focus.lat
        targetLng = focus.lng
        targetTilt = tiltDeg.coerceIn(TILT_MIN, TILT_MAX)
        targetDistance = distance.coerceIn(DIST_MIN, DIST_MAX)
        activeOmega = FLY_OMEGA
    }

    /**
     * 捏合缩放：渲染值与目标值同步乘上倍数（1:1 跟手，锚点补偿才按「这一帧的真实比例尺」算得准），
     * 并清掉在飞的缩放转场。
     *
     * @param factor 新距离 / 旧距离（>1 拉远，<1 拉近），与 [CameraRig.pinchZoom] 同口径。
     */
    fun zoomBy(factor: Double) {
        if (!factor.isFinite() || factor <= 0.0) return
        // 打断：在飞转场（如飞越）其余各轴先冻在眼前渲染值，不许镜头在用户捏合时还往旧目标飘。
        holdRenderedTargets()
        activeOmega = OMEGA
        vDistance = 0.0
        val d = (renderDistance * factor).coerceIn(DIST_MIN, DIST_MAX)
        renderDistance = d
        targetDistance = d
    }

    /**
     * 直接拖拽：渲染值与目标值同步位移（1:1 跟手，不过弹簧），并清掉在飞的转场与惯性。
     *
     * 为什么不复用 [aim]：aim 只写目标，渲染值要等弹簧追；如果拖拽以「当前渲染值 + 本次位移」做目标，
     * 连续拖动时目标永远追在手指后面（黏手）。aim 的程序化转场语义原样保留，新语义另开入口。
     */
    fun dragBy(deltaYawDeg: Double, deltaTiltDeg: Double) {
        // 打断：在飞转场/惯性先全部对齐到眼前这一帧的渲染值，再从它起算（不回头、不跳变）。
        flingYaw = 0.0
        flingTilt = 0.0
        flingYawUsed = 0.0
        flingTiltUsed = 0.0
        vYaw = 0.0
        vTilt = 0.0
        holdRenderedTargets()
        activeOmega = OMEGA
        val y = normalizeYaw(renderYaw + deltaYawDeg)
        renderYaw = y
        targetYaw = y
        val t = (renderTilt + deltaTiltDeg).coerceIn(TILT_MIN, TILT_MAX)
        renderTilt = t
        targetTilt = t
    }

    /** 打断在飞转场：把全部轴的目标值对齐到当前渲染值（各轴目标=渲染，误差清零）。 */
    private fun holdRenderedTargets() {
        targetYaw = renderYaw
        targetTilt = renderTilt
        targetDistance = renderDistance
        targetLat = renderLat
        targetLng = renderLng
        vYaw = 0.0
        vTilt = 0.0
        vDistance = 0.0
        vLat = 0.0
        vLng = 0.0
    }

    /** 注入惯性角速度（度/秒）：yaw / tilt 各自独立，速度按 τ=150ms 指数衰减，滑行量有硬上限。 */
    fun fling(yawDegPerSec: Double, tiltDegPerSec: Double = 0.0) {
        flingYaw = yawDegPerSec
        flingTilt = tiltDegPerSec
        flingYawUsed = 0.0
        flingTiltUsed = 0.0
        activeOmega = OMEGA
    }

    /**
     * 推进一帧。dtMs ≤ 0 直接返回当前快照不推进；dtMs 很大（卡顿、切后台回来）时按 ≤4ms 固定
     * 子步积分，避免大步长显式积分数值爆炸。
     */
    fun advance(dtMs: Long): CameraPose {
        if (dtMs <= 0L) return pose
        val substeps = ceil(dtMs.toDouble() / MAX_SUBSTEP_MS).toInt()
        val h = dtMs / 1000.0 / substeps
        repeat(substeps) { step(h) }
        return pose
    }

    /** 渲染值直接置为目标并清空一切速度与惯性，供首帧 / 重置使用。 */
    fun snap() {
        renderYaw = targetYaw
        renderTilt = targetTilt
        renderDistance = targetDistance
        renderLat = targetLat
        renderLng = targetLng
        vYaw = 0.0
        vTilt = 0.0
        vDistance = 0.0
        vLat = 0.0
        vLng = 0.0
        flingYaw = 0.0
        flingTilt = 0.0
        flingYawUsed = 0.0
        flingTiltUsed = 0.0
        activeOmega = OMEGA
    }

    // ───────────────────────────── 内部实现 ─────────────────────────────

    /** 单个固定子步：先衰减并施加 fling 惯性，再让弹簧向目标收敛。 */
    private fun step(h: Double) {
        // fling 惯性：τ=150ms 指数衰减；|v| 低于 1°/s 归零；滑行量到硬上限即停。
        val flingDecay = exp(-h * 1000.0 / FLING_TAU_MS)
        flingYaw *= flingDecay
        flingTilt *= flingDecay
        if (abs(flingYaw) < FLING_STOP_SPEED) flingYaw = 0.0
        if (abs(flingTilt) < FLING_STOP_SPEED) flingTilt = 0.0

        if (flingYaw != 0.0) {
            var dy = flingYaw * h
            val remain = FLING_YAW_CAP_DEG - flingYawUsed
            if (remain <= 0.0 || abs(dy) > remain) {
                dy = if (flingYaw >= 0.0) remain.coerceAtLeast(0.0) else -remain.coerceAtLeast(0.0)
                flingYaw = 0.0
            }
            renderYaw += dy
            // 目标跟着滑：只推渲染值时弹簧下一子步就把滑行回拉，成了「松手回弹」，不是惯性滑行到停。
            targetYaw += dy
            flingYawUsed += abs(dy)
        }
        if (flingTilt != 0.0) {
            var dTilt = flingTilt * h
            val remain = FLING_TILT_CAP_DEG - flingTiltUsed
            if (remain <= 0.0 || abs(dTilt) > remain) {
                dTilt = if (flingTilt >= 0.0) remain.coerceAtLeast(0.0) else -remain.coerceAtLeast(0.0)
                flingTilt = 0.0
            }
            val before = renderTilt
            renderTilt = (renderTilt + dTilt).coerceIn(TILT_MIN, TILT_MAX)
            // 同 yaw：目标随实际落下的位移同步，夹在倾角边界时不把目标推到界外。
            targetTilt = (targetTilt + (renderTilt - before)).coerceIn(TILT_MIN, TILT_MAX)
            flingTiltUsed += abs(dTilt)
        }

        // 一阶梯：子步内松弛系数 k = 1 - e^{-ωh}，逐子步解析解，无过冲、无振荡。
        // 为什么不用二阶临界阻尼：二阶要显式积分速度，卡顿后容易数值发散；一阶梯在此量程上手感一致且绝对稳定。
        val k = 1.0 - exp(-activeOmega * h)

        // yaw 走最短路径：误差归一到 ±180° 半开区间，避免 350°→10° 反向绕一整圈。
        val yawErr = shortestAngle(targetYaw, renderYaw)
        vYaw = yawErr * k / h
        renderYaw += yawErr * k

        var err = targetTilt - renderTilt
        vTilt = err * k / h
        renderTilt += err * k
        if (renderTilt < TILT_MIN) { renderTilt = TILT_MIN; vTilt = 0.0 }
        if (renderTilt > TILT_MAX) { renderTilt = TILT_MAX; vTilt = 0.0 }

        err = targetDistance - renderDistance
        vDistance = err * k / h
        renderDistance += err * k
        if (renderDistance < DIST_MIN) { renderDistance = DIST_MIN; vDistance = 0.0 }
        if (renderDistance > DIST_MAX) { renderDistance = DIST_MAX; vDistance = 0.0 }

        err = targetLat - renderLat
        vLat = err * k / h
        renderLat += err * k
        err = targetLng - renderLng
        vLng = err * k / h
        renderLng += err * k

        // 慢档飞越收完就回快档：否则下一次 aim 也会被拖成 470ms。
        if (activeOmega != OMEGA && isSettled()) activeOmega = OMEGA
    }

    /** 收敛判定：三个标量与目标差 <0.01（yaw 用归一后差值）、focus 差 <0.0001 度、且无残余 fling。 */
    private fun isSettled(): Boolean {
        if (abs(flingYaw) >= FLING_STOP_SPEED || abs(flingTilt) >= FLING_STOP_SPEED) return false
        if (abs(shortestAngle(targetYaw, renderYaw)) >= SETTLE_SCALAR) return false
        if (abs(targetTilt - renderTilt) >= SETTLE_SCALAR) return false
        if (abs(targetDistance - renderDistance) >= SETTLE_SCALAR) return false
        if (abs(targetLat - renderLat) >= SETTLE_FOCUS_DEG) return false
        if (abs(targetLng - renderLng) >= SETTLE_FOCUS_DEG) return false
        return true
    }

    /** 两角度最短有向差，归一到 ±180° 半开区间。 */
    private fun shortestAngle(target: Double, current: Double): Double {
        var d = (target - current) % 360.0
        if (d > 180.0) d -= 360.0
        if (d <= -180.0) d += 360.0
        return d
    }

    /** 输出归一到 0~360。 */
    private fun normalizeYaw(yaw: Double): Double {
        var v = yaw % 360.0
        if (v < 0.0) v += 360.0
        return v
    }

    private companion object {
        // 弹簧角频率 30 rad/s：1% 收敛带约 160ms，落在规格 §7 的 120~180ms 区间。
        // 松弛速率：30/s。按一阶梯 1% 收敛带公式 ln(100)/ω ≈ 153ms，落在规格要求 120~180ms 内。
        private const val OMEGA: Double = 30.0

        // 飞越慢档 ω=9.8/s：1% 收敛带 ln(100)/9.8 ≈ 470ms，落在规格 §2.1「飞越 420~520ms」中段。
        private const val FLY_OMEGA: Double = 9.8

        // 固定子步长 ≤4ms：dt 很大（卡顿、切后台）时大步长积分不会数值爆炸。
        private const val MAX_SUBSTEP_MS: Long = 4L

        // fling 惯性衰减时间常数 150ms（规格 §2.1 手感 120~180ms 中段）。
        private const val FLING_TAU_MS: Double = 150.0

        // fling 速度低于此值（度/秒）归零，避免尾速永不消失。
        private const val FLING_STOP_SPEED: Double = 1.0

        // yaw 滑行硬上限 120°，tilt 滑行硬上限 20°。
        private const val FLING_YAW_CAP_DEG: Double = 120.0
        private const val FLING_TILT_CAP_DEG: Double = 20.0

        // 收敛判定阈值：标量 0.01，focus 0.0001 度。
        private const val SETTLE_SCALAR: Double = 0.01
        private const val SETTLE_FOCUS_DEG: Double = 0.0001

        private val TILT_MIN: Double = 0.0
        private val TILT_MAX: Double = SandboxConfig.TILT_MAX_DEG
        private val DIST_MIN: Double = SandboxConfig.CAMERA_MIN_DISTANCE
        private val DIST_MAX: Double = SandboxConfig.CAMERA_MAX_DISTANCE
    }
}
