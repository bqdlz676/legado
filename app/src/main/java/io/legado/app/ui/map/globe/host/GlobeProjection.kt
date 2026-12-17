package io.legado.app.ui.map.globe.host

// 【U13 去视觉重做冻结留档 2026-11-30】本件纯计算（几何/寻路/LOD/相机/拾取）已镜像到 core/src/main/java/io/legado/app/core/globe/；冻结留作对照参考、非删除；本文件逻辑一行未改，仅加本标记；渲染/着色/材质/贴图仍归视觉侧，不在本单改动。

import io.legado.app.ui.map.globe.GlobeConfig
import io.legado.app.ui.map.globe.geo.Geo
import io.legado.app.ui.map.globe.math.Vec3
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 世界方向 → 屏幕坐标的正交投影（宿主层，纯 JVM，不引用 Android / Compose，可直接单测）。
 *
 * 为什么投影放在宿主而不是门面：门面只产球面几何与姿态（yaw / pitch / 太阳方向），
 * 不关心画布尺寸；本类把模型空间方向依次施加「地轴 23.5° 倾斜 → 偏航 → 俯仰」后
 * 正交投到屏幕平面，背面半球按深度剔除。后续换 GLES 渲染后端时，门面几何不动，
 * 只替换本投影为矩阵投影。
 *
 * 坐标约定：与 [Geo] 一致，球心在原点，Y 轴过两极；屏幕 y 轴向下，故世界 y 取反。
 */
class GlobeProjection(
    val viewportWidth: Float,
    val viewportHeight: Float,
    val radiusPx: Float,
    yawDeg: Double = 0.0,
    pitchDeg: Double = 0.0,
) {

    private val tiltRad: Double = GlobeConfig.AXIAL_TILT_DEG * Geo.DEG2RAD
    private val yawRad: Double = yawDeg * Geo.DEG2RAD
    private val pitchRad: Double = pitchDeg * Geo.DEG2RAD

    // 性能：三个轴角的 cos/sin 在本实例内恒定，构造时算一次即可；
    // 原实现每次 project 都要调 3 次 helper、每次重算 cos/sin，且中间新建 4 个 Vec3。
    private val cTilt = cos(tiltRad)
    private val sTilt = sin(tiltRad)
    private val cYaw = cos(yawRad)
    private val sYaw = sin(yawRad)
    private val cPitch = cos(pitchRad)
    private val sPitch = sin(pitchRad)
    private val centerX = viewportWidth / 2f
    private val centerY = viewportHeight / 2f

    /** 模型空间方向 → 世界空间方向（倾斜 + 偏航 + 俯仰）；标量直算。 */
    fun transform(dir: Vec3): Vec3 {
        val len = sqrt(dir.x * dir.x + dir.y * dir.y + dir.z * dir.z)
        if (len < 1e-12) return Vec3.ZERO
        val nx = dir.x / len
        val ny = dir.y / len
        val nz = dir.z / len
        // tiltAroundX
        val tx = nx
        val ty = ny * cTilt - nz * sTilt
        val tz = ny * sTilt + nz * cTilt
        // rotateY
        val yx = tx * cYaw + tz * sYaw
        val yz = -tx * sYaw + tz * cYaw
        // rotateX
        return Vec3(yx, ty * cPitch - yz * sPitch, ty * sPitch + yz * cPitch)
    }

    /**
     * 投影一个单位方向到屏幕。
     * @param visible 该点是否在朝向相机的半球（depth > 0 为正面）。
     */
    fun project(dir: Vec3): ProjectedPoint {
        // 性能：热点路径内联「归一化 → 倾斜 → 偏航 → 俯仰」，与 transform() 运算顺序逐项一致，
        // 但不再落 4 个中间 Vec3，也不重算 cos/sin；只保留返回值 ProjectedPoint 这个必要对象。
        val len = sqrt(dir.x * dir.x + dir.y * dir.y + dir.z * dir.z)
        val vx: Double
        val vy: Double
        val vz: Double
        if (len < 1e-12) {
            vx = 0.0; vy = 0.0; vz = 0.0
        } else {
            val nx = dir.x / len
            val ny = dir.y / len
            val nz = dir.z / len
            // tiltAroundX
            val tx = nx
            val ty = ny * cTilt - nz * sTilt
            val tz = ny * sTilt + nz * cTilt
            // rotateY
            val yx = tx * cYaw + tz * sYaw
            val yz = -tx * sYaw + tz * cYaw
            // rotateX
            vx = yx
            vy = ty * cPitch - yz * sPitch
            vz = ty * sPitch + yz * cPitch
        }
        val x = centerX + (vx * radiusPx).toFloat()
        val y = centerY - (vy * radiusPx).toFloat()
        // 背面半球保留极浅边缘色时也可画，但光针 / 路线 / 标签只画正面，避免球面穿帮。
        val visible = vz > -0.001
        return ProjectedPoint(x, y, vz.toFloat(), visible)
    }

    /**
     * 与 [project] 逐式一致的零分配投影：结果写入调用方复用的 FloatArray（长度 ≥4）：
     * out[0]=屏幕 x，out[1]=屏幕 y，out[2]=深度 depth，out[3]=可见标记（1f 可见 / 0f 不可见）。
     * 供渲染热循环（覆盖叠层 / 势力边界 / 路线采样）在每帧数百点投影时免去每点 new ProjectedPoint。
     * 注意：任何公式调整必须与 [project] 同步，二者语义保持完全一致。
     */
    fun projectInto(dir: Vec3, out: FloatArray) {
        val len = sqrt(dir.x * dir.x + dir.y * dir.y + dir.z * dir.z)
        val vx: Double
        val vy: Double
        val vz: Double
        if (len < 1e-12) {
            vx = 0.0; vy = 0.0; vz = 0.0
        } else {
            val nx = dir.x / len
            val ny = dir.y / len
            val nz = dir.z / len
            val ty = ny * cTilt - nz * sTilt
            val tz = ny * sTilt + nz * cTilt
            val yx = nx * cYaw + tz * sYaw
            val yz = -nx * sYaw + tz * cYaw
            vx = yx
            vy = ty * cPitch - yz * sPitch
            vz = ty * sPitch + yz * cPitch
        }
        out[0] = centerX + (vx * radiusPx).toFloat()
        out[1] = centerY - (vy * radiusPx).toFloat()
        out[2] = vz.toFloat()
        out[3] = if (vz > -0.001) 1f else 0f
    }

    /**
     * 反投影：屏幕点击位置 → 模型空间方向（双击飞到点击位置用，切片 20 交互表）。
     * 落在圆盘之外（r > 1）返回 null，由宿主回退为不飞行，不凭空造点位。
     */
    fun unproject(xPx: Float, yPx: Float): Vec3? {
        val cx = viewportWidth / 2f
        val cy = viewportHeight / 2f
        val nx = ((xPx - cx) / radiusPx).toDouble()
        val ny = -((yPx - cy) / radiusPx).toDouble()
        val r2 = nx * nx + ny * ny
        if (r2 > 1.0) return null
        val nz = sqrt(1.0 - r2)
        // 逆变换顺序：先逆俯仰，再逆偏航，最后逆地轴倾斜。
        var v = Vec3(nx, ny, nz)
        v = rotateX(v, -pitchRad)
        v = rotateY(v, -yawRad)
        v = Geo.tiltAroundX(v, -tiltRad)
        return v.normalize()
    }

    private fun rotateY(v: Vec3, a: Double): Vec3 {
        val c = cos(a)
        val s = sin(a)
        return Vec3(v.x * c + v.z * s, v.y, -v.x * s + v.z * c)
    }

    private fun rotateX(v: Vec3, a: Double): Vec3 {
        val c = cos(a)
        val s = sin(a)
        return Vec3(v.x, v.y * c - v.z * s, v.y * s + v.z * c)
    }
}

/** 单点投影结果。 */
data class ProjectedPoint(
    val x: Float,
    val y: Float,
    /** 深度：>0 正面，<0 背面。 */
    val depth: Float,
    val visible: Boolean,
)
