package io.legado.app.core.globe

import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 地球仪几何内核 · 投影 / 经纬度换算 / 大圆寻路 / 背面剔除（纯 JVM，零平台依赖）。
 *
 * 归属理由：球面投影与反投影、经纬度 ↔ 单位向量互转、大圆夹角与 slerp、背面半球判定，
 * 全是只吃 Double 标量与向量的纯数学，不引用 Android / Compose / GL 类型，可被纯 JVM 复用、
 * 可直接单测；渲染、着色、材质、贴图一律不在本文件。
 *
 * 坐标约定（逐字对齐旧实现口径，不另立轴系）：
 *  - 球心在原点；Y 轴过两极（北极 +Y）；方向向量 = 单位球面坐标；
 *  - 纬度 lat ∈ [-90, 90]，经度 lng ∈ (-180, 180]；经度 0 指向 +Z 轴，东经绕 +Y 右手系，
 *    赤道上东经 90° 落在 +X 轴；屏幕 y 轴向下，故世界 y 取反。
 *
 * 旧件锚点（冻结留作对照，本文件为其纯 JVM 内核镜像，不改旧件一行逻辑）：
 *  `app/src/main/java/io/legado/app/ui/map/globe/geo/Geo.kt:20`（Geo 对象）、
 *  `app/src/main/java/io/legado/app/ui/map/globe/host/GlobeProjection.kt:20`（宿主投影）、
 *  `app/src/main/java/io/legado/app/ui/map/globe/render/GlobeCamera.kt:28`（渲染骨干相机）、
 *  `app/src/main/java/io/legado/app/ui/map/globe/render/BackFaceCuller.kt:38`（剔除器）、
 *  `app/src/main/java/io/legado/app/ui/map/globe/replay/route/GreatCircle.kt:18`（大圆寻路）。
 */
object GlobeProjection {

    /** 角度 ↔ 弧度换算（对齐 Geo.DEG2RAD / RAD2DEG）。 */
    const val DEG2RAD: Double = PI / 180.0
    const val RAD2DEG: Double = 180.0 / PI

    /** 地轴倾角 23.5°（对齐 GlobeConfig.AXIAL_TILT_DEG，旧值在 GlobeConfig.kt:24）。 */
    const val AXIAL_TILT_DEG: Double = 23.5

    /** 正面半球深度容差（对齐 BackFaceCuller.DEPTH_EPS，旧值在 BackFaceCuller.kt:41）。 */
    const val DEPTH_EPS: Double = 1e-3

    /** 地球半径 km（对齐 GlobeConfig.EARTH_RADIUS_KM，旧值在 GlobeConfig.kt:178）。 */
    const val EARTH_RADIUS_KM: Double = 6371.0

    // ─────────────────────────── 经纬度 ↔ 单位向量 ───────────────────────────

    /**
     * 经度归一化到 (-180, 180]，避免跨 180° 经线时路线折返。
     * NaN / 无穷按 0 处理（对齐 GlobeSphere.wrapLon 兜底口径，旧件 GlobeSphere.kt:28）。
     */
    fun wrapLng(lng: Double): Double {
        if (lng.isNaN() || lng.isInfinite()) return 0.0
        var l = lng % 360.0
        if (l > 180.0) l -= 360.0
        if (l < -180.0) l += 360.0
        return l
    }

    /** 纬度钳制到 [-90, 90]；NaN / 无穷按赤道 0 处理。 */
    fun clampLat(lat: Double): Double =
        if (lat.isNaN() || lat.isInfinite()) 0.0 else lat.coerceIn(-90.0, 90.0)

    /**
     * 经纬度 → 单位球面方向（地轴倾斜由相机变换链统一施加，这里不掺）。
     * 极点边界：|lat|=90 时 cosLat=0，x / z 恒为 0，经度在极点不产生切线方向，无接缝。
     */
    fun direction(latDeg: Double, lngDeg: Double): GlobeVec3 {
        val lat = clampLat(latDeg) * DEG2RAD
        val lng = wrapLng(lngDeg) * DEG2RAD
        val cosLat = cos(lat)
        return GlobeVec3(cosLat * sin(lng), sin(lat), cosLat * cos(lng))
    }

    /** 单位球面方向 → 经纬度（[direction] 的逆映射）；y 先 clamp 到 [-1,1]，防 acos / asin NaN。 */
    fun latLng(dir: GlobeVec3): Pair<Double, Double> {
        val n = dir.normalize()
        val lat = asin(n.y.coerceIn(-1.0, 1.0)) * RAD2DEG
        val lng = atan2(n.x, n.z) * RAD2DEG
        return lat to wrapLng(lng)
    }

    /** 两方向夹角（弧度）；点积 clamp 到 [-1,1]，防浮点越界导致 acos 返回 NaN。 */
    fun centralAngle(a: GlobeVec3, b: GlobeVec3): Double {
        val d = a.normalize().dot(b.normalize()).coerceIn(-1.0, 1.0)
        return acos(d)
    }

    /** 球面弧长（km）= 地球半径 × 弧度角（对齐 GreatCircle.arcKm，旧件 GreatCircle.kt:24）。 */
    fun arcKm(a: GlobeVec3, b: GlobeVec3): Double = EARTH_RADIUS_KM * centralAngle(a, b)

    /**
     * 大圆等距内插（slerp），t ∈ [0,1]；对跖 / 极近退化时退化为线性归一化（对齐 Geo.greatCircleSlerp）。
     */
    fun greatCircleSlerp(a: GlobeVec3, b: GlobeVec3, t: Double): GlobeVec3 {
        val an = a.normalize()
        val bn = b.normalize()
        val omega = centralAngle(an, bn)
        if (omega < 1e-6) return an.lerp(bn, t).normalize()
        val so = sin(omega)
        val wa = sin((1 - t) * omega) / so
        val wb = sin(t * omega) / so
        return (an * wa + bn * wb).normalize()
    }

    /** 绕 X 轴旋转（地轴 23.5° 倾斜施加在整个地球模型上；对齐 Geo.tiltAroundX）。 */
    fun tiltAroundX(v: GlobeVec3, tiltRad: Double): GlobeVec3 {
        val c = cos(tiltRad)
        val s = sin(tiltRad)
        return GlobeVec3(v.x, v.y * c - v.z * s, v.y * s + v.z * c)
    }

    // ─────────────────────────── 背面 / 球面裁剪判定 ───────────────────────────

    /** 顶点是否在正面半球（z > -eps；相机在 +Z 看向原点）。 */
    fun hemisphereVisible(worldPoint: GlobeVec3, eps: Double = DEPTH_EPS): Boolean =
        worldPoint.z > -eps

    /** 面法线是否朝向相机（视线方向默认 +Z）。 */
    fun faceFacing(normal: GlobeVec3, viewDir: GlobeVec3 = GlobeVec3.UNIT_Z): Boolean =
        normal.normalize().dot(viewDir.normalize()) > 0.0

    /**
     * 判定一片三角形是否剔除（对齐 BackFaceCuller.shouldCull，旧件 BackFaceCuller.kt:55）。
     * 两道由粗到细：三顶点全在背面半球 → BACK_HEMISPHERE；否则面法线背向相机 → BACK_FACE。
     */
    fun shouldCull(
        a: GlobeVec3,
        b: GlobeVec3,
        c: GlobeVec3,
        viewDir: GlobeVec3 = GlobeVec3.UNIT_Z,
    ): GlobeCullDecision {
        val frontCount = countFront(a, b, c)
        if (frontCount == 0) return GlobeCullDecision.cull(GlobeCullReason.BACK_HEMISPHERE)

        val ab = b - a
        val ac = c - a
        val normal = ab.cross(ac)
        if (normal.lengthSquared() > 1e-18 && !faceFacing(normal, viewDir)) {
            return GlobeCullDecision.cull(GlobeCullReason.BACK_FACE)
        }
        return GlobeCullDecision.KEEP
    }

    private fun countFront(a: GlobeVec3, b: GlobeVec3, c: GlobeVec3): Int {
        var n = 0
        if (hemisphereVisible(a)) n++
        if (hemisphereVisible(b)) n++
        if (hemisphereVisible(c)) n++
        return n
    }
}

/** 背面剔除原因（纯 JVM 枚举，对齐 CullReason）。 */
enum class GlobeCullReason {
    /** 正面，保留。 */
    NONE,

    /** 三顶点都在背面半球。 */
    BACK_HEMISPHERE,

    /** 三角形面法线背向相机。 */
    BACK_FACE,
}

/** 单片剔除结论（纯数据，对齐 CullDecision）。 */
data class GlobeCullDecision(val culled: Boolean, val reason: GlobeCullReason) {
    companion object {
        val KEEP: GlobeCullDecision = GlobeCullDecision(false, GlobeCullReason.NONE)
        fun cull(reason: GlobeCullReason): GlobeCullDecision = GlobeCullDecision(true, reason)
    }
}

/**
 * 三维向量（Double，纯 JVM）。core 内自包含一份，不反向依赖旧件 ui/math/Vec3：
 * 精度口径沿用旧件注释——大圆夹角 / slerp 在两极附近对浮点精度敏感，先在 Double 下算准。
 */
data class GlobeVec3(
    val x: Double,
    val y: Double,
    val z: Double,
) {
    companion object {
        val ZERO: GlobeVec3 = GlobeVec3(0.0, 0.0, 0.0)
        val UNIT_X: GlobeVec3 = GlobeVec3(1.0, 0.0, 0.0)
        val UNIT_Y: GlobeVec3 = GlobeVec3(0.0, 1.0, 0.0)
        val UNIT_Z: GlobeVec3 = GlobeVec3(0.0, 0.0, 1.0)
    }

    val length: Double get() = sqrt(x * x + y * y + z * z)

    fun lengthSquared(): Double = x * x + y * y + z * z

    operator fun plus(o: GlobeVec3): GlobeVec3 = GlobeVec3(x + o.x, y + o.y, z + o.z)

    operator fun minus(o: GlobeVec3): GlobeVec3 = GlobeVec3(x - o.x, y - o.y, z - o.z)

    operator fun times(s: Number): GlobeVec3 =
        GlobeVec3(x * s.toDouble(), y * s.toDouble(), z * s.toDouble())

    fun dot(o: GlobeVec3): Double = x * o.x + y * o.y + z * o.z

    fun cross(o: GlobeVec3): GlobeVec3 =
        GlobeVec3(
            y * o.z - z * o.y,
            z * o.x - x * o.z,
            x * o.y - y * o.x,
        )

    /** 单位化；零向量返回零向量而不是 NaN，保证离线兜底场景不崩（对齐旧 Vec3.normalize）。 */
    fun normalize(): GlobeVec3 {
        val l = length
        return if (l < 1e-12) ZERO else GlobeVec3(x / l, y / l, z / l)
    }

    fun lerp(o: GlobeVec3, t: Double): GlobeVec3 =
        GlobeVec3(x + (o.x - x) * t, y + (o.y - y) * t, z + (o.z - z) * t)
}

/**
 * 姿态化正交投影器：模型空间方向 → 世界空间（地轴倾斜 → 偏航 → 俯仰）→ 屏幕像素。
 *
 * 纯数据 + 纯函数：不持有画布生命周期、不读平台上下文；渲染侧把本类产出的屏幕坐标
 * 与深度拿去绘制，core 不产出任何着色 / 材质 / 贴图。
 *
 * 旧件锚点：宿主投影 GlobeProjection.kt:20-86；渲染骨干 GlobeCamera.kt:28-108。
 */
class GlobeProjectionTransform(
    val viewportWidth: Float,
    val viewportHeight: Float,
    val radiusPx: Float,
    val yawDeg: Double = 0.0,
    val pitchDeg: Double = 0.0,
    val tiltDeg: Double = GlobeProjection.AXIAL_TILT_DEG,
) {
    private val tiltRad: Double = tiltDeg * GlobeProjection.DEG2RAD
    private val yawRad: Double = yawDeg * GlobeProjection.DEG2RAD
    private val pitchRad: Double = pitchDeg * GlobeProjection.DEG2RAD

    /** 模型空间方向 → 世界空间方向（倾斜 + 偏航 + 俯仰）。 */
    fun transform(dir: GlobeVec3): GlobeVec3 {
        var v = GlobeProjection.tiltAroundX(dir.normalize(), tiltRad)
        v = rotateY(v, yawRad)
        v = rotateX(v, pitchRad)
        return v
    }

    /** 投影一个单位方向到屏幕；返回像素坐标、深度与正面可见标记。 */
    fun project(dir: GlobeVec3): GlobeProjectedPoint {
        val v = transform(dir)
        val cx = viewportWidth / 2f
        val cy = viewportHeight / 2f
        val x = cx + (v.x * radiusPx).toFloat()
        val y = cy - (v.y * radiusPx).toFloat()
        val visible = v.z > -GlobeProjection.DEPTH_EPS
        return GlobeProjectedPoint(x, y, v.z.toFloat(), visible)
    }

    /**
     * 反投影：屏幕点击位置 → 模型空间方向。
     * 落在圆盘之外（r > 1）或输入非有限值返回 null，由上层回退为不飞行，不凭空造点位
     * （对齐旧 GlobeProjection.unproject:59 / GlobeCamera.unproject:81）。
     */
    fun unproject(xPx: Float, yPx: Float): GlobeVec3? {
        if (!xPx.isFinite() || !yPx.isFinite() || radiusPx <= 0f) return null
        val cx = viewportWidth / 2f
        val cy = viewportHeight / 2f
        val nx = ((xPx - cx) / radiusPx).toDouble()
        val ny = -((yPx - cy) / radiusPx).toDouble()
        val r2 = nx * nx + ny * ny
        if (r2 > 1.0) return null
        val nz = sqrt((1.0 - r2).coerceAtLeast(0.0))
        // 逆变换顺序：先逆俯仰，再逆偏航，最后逆地轴倾斜。
        var v = GlobeVec3(nx, ny, nz)
        v = rotateX(v, -pitchRad)
        v = rotateY(v, -yawRad)
        v = GlobeProjection.tiltAroundX(v, -tiltRad)
        return v.normalize()
    }

    private fun rotateY(v: GlobeVec3, a: Double): GlobeVec3 {
        val c = cos(a)
        val s = sin(a)
        return GlobeVec3(v.x * c + v.z * s, v.y, -v.x * s + v.z * c)
    }

    private fun rotateX(v: GlobeVec3, a: Double): GlobeVec3 {
        val c = cos(a)
        val s = sin(a)
        return GlobeVec3(v.x, v.y * c - v.z * s, v.y * s + v.z * c)
    }
}

/** 单点投影结果（纯数据，对齐 ProjectedPoint / ScreenPoint）。 */
data class GlobeProjectedPoint(
    val x: Float,
    val y: Float,
    /** 深度：>0 正面，<0 背面；相机在 +Z，越大越近。 */
    val depth: Float,
    val visible: Boolean,
)
