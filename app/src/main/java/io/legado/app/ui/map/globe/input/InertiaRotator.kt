package io.legado.app.ui.map.globe.input

// 【U13 去视觉重做冻结留档 2026-11-30】本件纯计算（几何/寻路/LOD/相机/拾取）已镜像到 core/src/main/java/io/legado/app/core/globe/；冻结留作对照参考、非删除；本文件逻辑一行未改，仅加本标记；渲染/着色/材质/贴图仍归视觉侧，不在本单改动。

import io.legado.app.ui.map.globe.GlobeConfig
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/**
 * 球体惯性旋转（纯 JVM 状态机，输入层只喂位移增量与 dt）。
 *
 * 切片 19 / 20：
 *  - 单指拖动旋转；手指离开后带惯性按指数曲线衰减（时间常数与沙盘 CameraRig 同一档，
 *    首尾两段软着陆，不做线性断崖），0.8s 窗口内必然停稳；
 *  - 自动旋转 0.2°/s；
 *  - 俯仰角钳制，惯性撞界时速度回弹而非静默压死，避免姿态贴边后失去阻尼。
 */
class InertiaRotator(
    var yawDeg: Double = 0.0,
    var pitchDeg: Double = 0.0,
) {
    private var velocityYaw = 0.0
    private var velocityPitch = 0.0
    private var coastTime = 0.0
    private var v0Yaw = 0.0
    private var v0Pitch = 0.0
    private var dragging = false

    // 末段拖动窗口：角速度 = 末段角位移 ÷ 末段时长。旧实现把整段累计角位移当初速度，
    // 量纲是「角度」而非「角度/秒」，快拖会冲过头、慢拖又偏软；这里只取松手前最后一段。
    // 注意：基线是否存在必须用独立标志位，不能拿时间戳 == 0 当哨兵——首帧合法时间戳就是 0，
    // 否则第二段拖动会被误判为仍无基准，末段时长折算成兜底帧长，角速度量纲全错。
    private var hasDragBaseline = false
    private var lastNowNanos = 0L
    private var lastDyaw = 0.0
    private var lastDpitch = 0.0
    private var lastDtSec = 0.0

    var autoRotate: Boolean = false

    /** 拖动灵敏度：屏幕像素 → 角度。 */
    var dragSensitivity: Double = 0.25

    private val pitchLimit = 85.0

    fun onDragStart() {
        dragging = true
        coastTime = 0.0
        v0Yaw = 0.0
        v0Pitch = 0.0
        velocityYaw = 0.0
        velocityPitch = 0.0
        hasDragBaseline = false
        lastNowNanos = 0L
        lastDyaw = 0.0
        lastDpitch = 0.0
        lastDtSec = 0.0
    }

    /**
     * @param dxPx 水平位移（像素，右为正）
     * @param dyPx 垂直位移（像素，下为正）
     * @param nowNanos 当前纳秒时间戳；测试可显式传入以确定性估算角速度，默认取系统时钟。
     */
    fun onDrag(dxPx: Double, dyPx: Double, nowNanos: Long = System.nanoTime()) {
        val dtSec = if (hasDragBaseline) {
            (nowNanos - lastNowNanos) / 1_000_000_000.0
        } else {
            0.0
        }
        val dyaw = dxPx * dragSensitivity
        val dpitch = -dyPx * dragSensitivity
        yawDeg += dyaw
        pitchDeg = (pitchDeg + dpitch).coerceIn(-pitchLimit, pitchLimit)
        // 覆盖式保留最后一段的角位移与耗时，松手时据此折算角速度。
        lastDyaw = dyaw
        lastDpitch = dpitch
        lastDtSec = dtSec.coerceAtLeast(0.0)
        hasDragBaseline = true
        lastNowNanos = nowNanos
    }

    fun onDragEnd() {
        dragging = false
        coastTime = 0.0
        // 末段时长缺失（首帧 / 点按）时按一帧兜底折算，避免速度为零或除零。
        val effDt = if (lastDtSec > 1e-3) lastDtSec else GlobeConfig.INERTIA_FALLBACK_FRAME_SEC
        val maxVel = GlobeConfig.INERTIA_MAX_VEL_DEG_PER_SEC
        v0Yaw = (lastDyaw / effDt).coerceIn(-maxVel, maxVel)
        v0Pitch = (lastDpitch / effDt).coerceIn(-maxVel, maxVel)
        // 当前惯性速度从松手初速度起算；帧内按指数曲线逐帧衰减，撞界回弹也作用在这份速度上。
        velocityYaw = v0Yaw
        velocityPitch = v0Pitch
    }

    /** 松手初速度（°/s），供测试断言角速度量纲。 */
    val coastVelocityYaw: Double get() = v0Yaw

    /** 松手初速度（°/s），供测试断言角速度量纲。 */
    val coastVelocityPitch: Double get() = v0Pitch

    /**
     * 每帧推进。
     * @param dt 帧间隔（秒）
     */
    fun update(dt: Double) {
        if (dragging) return
        if (dt <= 0.0) return

        // 指数衰减：v(t)=v·e^(-t/τ)，时间常数与沙盘 CameraRig 惯性档同口径；
        // 停稳阈值按「每帧位移可忽略」取 1.2°/s（与 ROT_STOP_VEL 同档），低于即清零，不挂尾颤。
        val k = exp(-dt / INERTIA_TAU_SEC)
        velocityYaw *= k
        velocityPitch *= k
        coastTime += dt
        if (abs(velocityYaw) < STOP_VEL) velocityYaw = 0.0
        if (abs(velocityPitch) < STOP_VEL) velocityPitch = 0.0

        yawDeg += velocityYaw * dt
        // 俯仰惯性撞界：回弹而非静默压死——界外速度反向压到 35%，姿态仍钳在 ±85° 内。
        val nextPitch = pitchDeg + velocityPitch * dt
        if (nextPitch > pitchLimit || nextPitch < -pitchLimit) {
            velocityPitch = -velocityPitch * REBOUND_FACTOR
        }
        pitchDeg = nextPitch.coerceIn(-pitchLimit, pitchLimit)

        if (autoRotate) {
            yawDeg += GlobeConfig.AUTO_ROTATE_DEG_PER_SEC * dt
        }
    }

    /** 当前是否还在惯性滑行（供渲染层判断是否需要继续重绘）。 */
    val isCoasting: Boolean
        get() = !dragging && coastTime < GlobeConfig.INERTIA_DECAY_SECONDS &&
            (abs(velocityYaw) > STOP_VEL || abs(velocityPitch) > STOP_VEL)

    /** 测试 / 兜底用：直接设置姿态。 */
    fun setPose(yaw: Double, pitch: Double) {
        yawDeg = yaw
        pitchDeg = pitch.coerceIn(-pitchLimit, pitchLimit)
        velocityYaw = 0.0
        velocityPitch = 0.0
        v0Yaw = 0.0
        v0Pitch = 0.0
        coastTime = 0.0
        hasDragBaseline = false
        lastNowNanos = 0L
        lastDyaw = 0.0
        lastDpitch = 0.0
        lastDtSec = 0.0
    }

    companion object {
        /** 惯性衰减时间常数（秒）：与沙盘 CameraRig.INERTIA_TAU_SEC 同档，跨槽手感一致。 */
        private const val INERTIA_TAU_SEC: Double = 0.22

        /** 停稳阈值（°/s）：低于此速度视为静止，与 CameraRig.ROT_STOP_VEL 同档。 */
        private const val STOP_VEL: Double = 1.2

        /** 撞界回弹系数：俯仰触界后界外速度反向保留 35%，不做硬切。 */
        private const val REBOUND_FACTOR: Double = 0.35

        fun clamp(v: Double, lo: Double, hi: Double) = max(lo, min(hi, v))
    }
}
