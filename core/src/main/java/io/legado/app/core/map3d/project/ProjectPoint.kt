package io.legado.app.core.map3d.project

/**
 * 三维向量（Double，纯 JVM 值对象）；map3d 包内自包含一份，不反向依赖 globe 包类型。
 */
data class Map3dVec3(val x: Double, val y: Double, val z: Double)

/** 投影剔除原因（纯 JVM 枚举）。 */
enum class CullReason {
    /** 顶点落在近平面上或之后（z ≤ nearPlane），不参与屏幕投影。 */
    NEAR_PLANE,

    /** 坐标含 NaN / 无穷，投影无定义。 */
    INVALID,
}

/** 单点投影结果（恒非 null 回执，保留 / 剔除两态进类型）。 */
sealed interface Projection {

    /**
     * 投影成功。
     * @param xPx 屏幕像素 x（画布左→右）
     * @param yPx 屏幕像素 y（画布上→下；世界 y 已取反，对齐 GlobeProjection 口径）
     * @param depth 视线深度 z，越大越近
     * @param visible 是否在相机前方
     */
    data class Projected(
        val xPx: Double,
        val yPx: Double,
        val depth: Double,
        val visible: Boolean,
    ) : Projection

    /** 被剔除；[reason] 为剔除原因。 */
    data class Culled(val reason: CullReason) : Projection
}

/**
 * 简易针孔投影器（纯函数，无状态）：三维世界点 → 屏幕平面。
 *
 * 模型口径：相机在原点、视线沿 +Z；屏幕中心为视口中点；焦距 [focalPx] 以像素计；
 * 近平面 [nearPlane] 上的顶点一并剔除（含等号边界）。不做视口外裁剪、不做透视除法
 * 之外的畸变，裁剪 / 出界判定归上层渲染。
 */
class ProjectPoint(
    val viewportWidth: Double,
    val viewportHeight: Double,
    val focalPx: Double,
    val nearPlane: Double,
) {

    /** 投影一个世界点；近平面之后 / 非法坐标落 [Projection.Culled]。 */
    fun project(point: Map3dVec3): Projection {
        if (!point.x.isFinite() || !point.y.isFinite() || !point.z.isFinite()) {
            return Projection.Culled(CullReason.INVALID)
        }
        // 近平面剔除：z ≤ nearPlane 含等号，贴平面顶点不投。
        if (point.z <= nearPlane) {
            return Projection.Culled(CullReason.NEAR_PLANE)
        }

        val cx = viewportWidth / 2.0
        val cy = viewportHeight / 2.0
        val xPx = cx + focalPx * point.x / point.z
        val yPx = cy - focalPx * point.y / point.z
        return Projection.Projected(xPx = xPx, yPx = yPx, depth = point.z, visible = true)
    }
}
