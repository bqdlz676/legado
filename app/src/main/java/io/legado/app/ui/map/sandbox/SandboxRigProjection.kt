package io.legado.app.ui.map.sandbox

import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** 单个地表点的投影结果：屏幕落点（px）+ 视图深度（沿视线分量，画家算法排序用）。 */
internal data class RigProjectedPoint(val x: Float, val y: Float, val depth: Double)

/**
 * 可复用投影结果载体：高频渲染循环预分配一份、逐点覆写，避免每顶点/每框 new 一次 data class。
 * 仅绘制线程内顺序使用，不跨线程共享。
 */
internal class ProjectedPointBuf {
    var x: Float = 0f
    var y: Float = 0f
    var depth: Double = 0.0
}

/**
 * 相机姿态（yaw / tilt / distance / pan）→ 局部 km 坐标上屏投影（正交，无透视除法）。
 *
 * 只有这一份：地形网格、行军尾迹、河流、势力面、城池标签都调它。
 * 为什么收成一份：地形 pass 与叠加 pass 此前各写一份同形公式，数字虽同但改一眼就分叉；
 * 且两份都把 lift 的符号写反（隆起往下沉、都城光柱从地面向下长）——收一份后按
 * 「高处向上浮、高处离俯视相机更近」修正：n2 = n·cosT + lift·sinT，depth = n·sinT − lift·cosT。
 */
internal class SandboxRigProjection(
    viewportWidth: Float,
    viewportHeight: Float,
    rig: CameraRig,
) {
    private val cx = viewportWidth / 2f
    private val cy = viewportHeight / 2f
    private val yawDeg = rig.yawDeg

    /** 距离 → 比例尺：与壳层手势换算共用 [scaleOf] 一份公式。 */
    private val scale: Double = scaleOf(viewportHeight, rig.distance)

    private val sinY = sin(Math.toRadians(yawDeg))
    private val cosY = cos(Math.toRadians(yawDeg))
    private val sinT = sin(Math.toRadians(rig.tiltDeg))
    private val cosT = cos(Math.toRadians(rig.tiltDeg))

    /** 平移偏移（km → px）：双指同滑直接扣到屏幕原点。 */
    private val panX = (-rig.panEastKm * scale).toFloat()
    private val panY = (-rig.panNorthKm * scale).toFloat()

    /**
     * 局部世界坐标 → 屏幕落点 + 视图深度（越大越远，画家算法升序先画）。
     * yaw 绕上轴旋转，tilt 绕东轴俯仰；隆起抬升先乘垂直夸张系数（仅展示层拉伸）。
     */
    fun project(east: Double, north: Double, up: Double): RigProjectedPoint {
        val out = ProjectedPointBuf()
        projectInto(east, north, up, out)
        return RigProjectedPoint(out.x, out.y, out.depth)
    }

    /** 写入预分配载体：零新对象，绘制热循环首选；语义与 [project] 完全同式。 */
    fun projectInto(east: Double, north: Double, up: Double, out: ProjectedPointBuf) {
        val lift = up * SandboxConfig.TERRAIN_LIFT_EXAGGERATION
        val e1 = east * cosY - north * sinY
        val n1 = east * sinY + north * cosY
        val n2 = n1 * cosT + lift * sinT
        out.x = (cx + e1 * scale + panX).toFloat()
        out.y = (cy - n2 * scale + panY).toFloat()
        out.depth = n1 * sinT - lift * cosT
    }

    /**
     * 地表方位角（正北 0、顺时针）→ 屏幕系方向单位向量（x 右、y 下）。
     * 方位角先按 yaw 旋进屏幕系（β−yaw），南北分量再按 tilt 压 cos(tilt)；
     * 方向必须跟相机转，不然地图一转到别处箭头就指偏。
     */
    fun screenDirectionOf(bearingDeg: Double): Pair<Float, Float> {
        val out = FloatArray(2)
        screenDirectionInto(bearingDeg, out)
        return out[0] to out[1]
    }

    /** 写入 out[0]=x、out[1]=y，避免每箭头一次 Pair 装箱。 */
    fun screenDirectionInto(bearingDeg: Double, out: FloatArray) {
        val beta = Math.toRadians(bearingDeg - yawDeg)
        val dx = sin(beta)
        val dy = -cos(beta) * cosT
        val len = hypot(dx, dy)
        if (len < 1e-9) {
            out[0] = 0f
            out[1] = -1f
            return
        }
        out[0] = (dx / len).toFloat()
        out[1] = (dy / len).toFloat()
    }

    companion object {
        /** 画面纵向占比：贴片按视口高度的比例落位，避免远近缩放时贴片飘出屏。 */
        const val RIG_HEIGHT_RATIO: Float = 0.42f

        // 夹取界由 CameraRig 距离量程推导，不写死数值：
        // 最远距离 MAX → ratio = DEFAULT/MAX（画面最小，下界）；最近距离 MIN → ratio = DEFAULT/MIN（画面最大，上界）。
        // 量程内每一段距离都真改比例尺，不出现旧 0.6..1.8 那样两端夹死的死区；const 只能接字面量，故改普通 val。
        private val SCALE_MIN: Double = CameraRig.DEFAULT_DISTANCE / SandboxConfig.CAMERA_MAX_DISTANCE
        private val SCALE_MAX: Double = CameraRig.DEFAULT_DISTANCE / SandboxConfig.CAMERA_MIN_DISTANCE

        /**
         * 距离 → 比例尺（px/公里）。地形投影与壳层手势换算（双指平移、捏合锚点补偿）共用这一份，
         * 各算各的会让补偿量与真实投影差数量级。
         * 夹取界 [DEFAULT/MAX, DEFAULT/MIN] 由量程推导：量程内无死区，量程外仍夹取；
         * 坏距离（0 / NaN / 负 / 非有限）回落 1:1，不产 NaN 或除零。
         */
        fun scaleOf(viewportHeight: Float, distance: Double): Double =
            viewportHeight * RIG_HEIGHT_RATIO * run {
                val ratio = CameraRig.DEFAULT_DISTANCE / distance
                if (ratio.isFinite() && ratio > 0.0) ratio.coerceIn(SCALE_MIN, SCALE_MAX) else 1.0
            }
    }
}