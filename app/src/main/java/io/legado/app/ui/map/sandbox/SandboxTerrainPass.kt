package io.legado.app.ui.map.sandbox

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/**
 * 沙盘地形上屏 pass（Compose Canvas 绘制层，ui/map/sandbox 独占）。
 *
 * 管线：纯 JVM 网格 [SandboxTerrainMesh] → 相机姿态（yaw / tilt / distance / pan）正交投影 →
 * 画家算法按深度排序 → 逐三角 Lambert 法线光照 + 环境光填色。
 *
 * 性能口径：网格顶点 / 索引在装配层一次缓存，本 pass 不重建网格；每帧只做投影与排序。
 * 投影为正交（无透视除法）：近大远小的纵深由「分层视差 + 坡面明暗」模拟，取舍理由见
 * `docs/研究/接线/接线-3D.md` 透视取舍节；本 pass 不改 core/globe 共用投影契约。
 */

/** 相机姿态 → 局部 km 坐标上屏投影；网格顶点与路线站点共用同一换算，不造第二份口径。 */
private class SandboxRigProjection(
    viewportWidth: Float,
    viewportHeight: Float,
    rig: CameraRig,
) {
    private val cx = viewportWidth / 2f
    private val cy = viewportHeight / 2f

    /** 距离 → 缩放：距离越近比例尺越大；基准距离取 [CameraRig.DEFAULT_DISTANCE]。 */
    private val scale = viewportHeight * RIG_HEIGHT_RATIO *
        (CameraRig.DEFAULT_DISTANCE / rig.distance).coerceIn(0.6, 1.8)

    private val yawRad = Math.toRadians(rig.yawDeg)
    private val tiltRad = Math.toRadians(rig.tiltDeg)
    private val sinY = sin(yawRad)
    private val cosY = cos(yawRad)
    private val sinT = sin(tiltRad)
    private val cosT = cos(tiltRad)

    /** 平移偏移（世界 km → 屏幕 px）：双指同滑平移量直接扣到屏幕原点。 */
    private val panX = (-rig.panEastKm * scale).toFloat()
    private val panY = (-rig.panNorthKm * scale).toFloat()

    /**
     * 局部世界坐标 → 屏幕偏移。返回值附带视图深度 [depth]（沿视线方向分量，画家算法排序用）。
     * yaw 绕上轴旋转，tilt 绕东轴俯仰；正交投影不做 Z 透视除法。
     * 隆起抬升先乘垂直夸张系数（仅展示层拉伸，水平位置与高程取数不变）。
     */
    fun project(east: Double, north: Double, up: Double): ProjectedPoint {
        val lift = up * SandboxConfig.TERRAIN_LIFT_EXAGGERATION
        val e1 = east * cosY - north * sinY
        val n1 = east * sinY + north * cosY
        val n2 = n1 * cosT - lift * sinT
        val depth = n1 * sinT + lift * cosT
        val x = cx + e1 * scale + panX
        val y = cy - n2 * scale + panY
        return ProjectedPoint(Offset(x.toFloat(), y.toFloat()), depth)
    }
}

/** 单点投影结果：屏幕坐标 + 视图深度。 */
private data class ProjectedPoint(val offset: Offset, val depth: Double)

/** 太阳光方向（东 / 北 / 上单位分量），由配置方位角 / 高度角在首次装配时算定一份。 */
private val SUN_DIR: SandboxVec3 = SandboxVec3(
    x = sin(Math.toRadians(SandboxConfig.TERRAIN_SUN_AZIMUTH_DEG)) *
        cos(Math.toRadians(SandboxConfig.TERRAIN_SUN_ALTITUDE_DEG)),
    y = cos(Math.toRadians(SandboxConfig.TERRAIN_SUN_AZIMUTH_DEG)) *
        cos(Math.toRadians(SandboxConfig.TERRAIN_SUN_ALTITUDE_DEG)),
    z = sin(Math.toRadians(SandboxConfig.TERRAIN_SUN_ALTITUDE_DEG)),
)

/** 单三角排序条目：三顶点索引 + 平均深度。 */
private class TriEntry(val a: Int, val b: Int, val c: Int, val depth: Double)

/**
 * 地形网格上屏：投影 → 画家算法远先近后 → 逐三角填色。
 * 整片无有效高程（[SandboxTerrainMesh.flat]）时跳过隆起面，保留绢帛底，不画平贴色块。
 */
fun DrawScope.drawSandboxTerrain(mesh: SandboxTerrainMesh, rig: CameraRig) {
    if (mesh.flat) return
    val proj = SandboxRigProjection(size.width, size.height, rig)

    // 顶点投影：每帧一次顺序遍历，结果按顶点序缓存供三角索引复用。
    val projected = mesh.vertices.map { v ->
        proj.project(v.east, v.north, v.up)
    }

    // 画家算法：三角按平均深度升序（远 → 近）；正交无背面剔除，坡面双面可见。
    val entries = ArrayList<TriEntry>(mesh.triangles)
    for (i in mesh.indices.indices step 3) {
        val a = mesh.indices[i]
        val b = mesh.indices[i + 1]
        val c = mesh.indices[i + 2]
        val depth = (projected[a].depth + projected[b].depth + projected[c].depth) / 3.0
        entries.add(TriEntry(a, b, c, depth))
    }
    entries.sortBy { it.depth }

    entries.forEach { entry ->
        val pa = projected[entry.a].offset
        val pb = projected[entry.b].offset
        val pc = projected[entry.c].offset
        val lit = faceLighting(mesh, entry.a, entry.b, entry.c)
        val path = Path().apply {
            moveTo(pa.x, pa.y)
            lineTo(pb.x, pb.y)
            lineTo(pc.x, pc.y)
            close()
        }
        drawPath(path, reliefColor(lit))
    }
}

/** 三角面受光：三顶点法线 Lambert 平均 + 环境光；背光面压到环境光底，不翻成受光。 */
private fun faceLighting(mesh: SandboxTerrainMesh, a: Int, b: Int, c: Int): Double {
    fun vertexLight(id: Int): Double {
        val n = mesh.vertices[id].normal
        val lambert = n.dot(SUN_DIR).coerceAtLeast(0.0)
        return SandboxConfig.TERRAIN_AMBIENT_LIGHT +
            (1.0 - SandboxConfig.TERRAIN_AMBIENT_LIGHT) * lambert
    }
    return (vertexLight(a) + vertexLight(b) + vertexLight(c)) / 3.0
}

/**
 * 受光系数 → 绢帛军图三配色（切片-07 §地形渲染风格）：0 谷底阴影青灰 #3A4048，
 * 0.5 绢帛暖黑底 #1C1A14，1 山顶受光米褐 #B8A88A；两段线性过渡不跳色。
 */
private fun reliefColor(coeff: Double): Color {
    val t = coeff.coerceIn(0.0, 1.0).toFloat()
    return if (t < 0.5f) {
        lerp(Color(SandboxTokens.valleySlate), Color(SandboxTokens.silkBase), t / 0.5f)
    } else {
        lerp(Color(SandboxTokens.silkBase), Color(SandboxTokens.summitBeige), (t - 0.5f) / 0.5f)
    }
}

/**
 * 战役路线叠加：行军尾迹折线贴地投影，暖金描边；高程采样失败回落基准面，不抛异常。
 * 路线压在地形晕渲之上、标注之下；站点不足 2 的尾迹整条不画（数据闸门，不补假线）。
 */
fun DrawScope.drawSandboxTrails(scene: SandboxScene, rig: CameraRig) {
    val trails = scene.visibleTrails()
    if (trails.isEmpty()) return
    val proj = SandboxRigProjection(size.width, size.height, rig)
    val strokeWidth = ROUTE_STROKE_DP.dp.toPx()

    trails.forEach { trail ->
        val points = trail.points.map { p ->
            val h = runCatching { scene.elevation.heightAt(p.lat, p.lng) }.getOrElse { 0.0 }
            val up = if (h.isFinite()) h.coerceAtLeast(0.0) else 0.0
            val (east, north) = p.toLocalKm(rig.focus)
            proj.project(east, north, up)
        }
        if (points.size < 2) return@forEach
        points.zipWithNext { pa, pb ->
            val segment = Path().apply {
                moveTo(pa.offset.x, pa.offset.y)
                lineTo(pb.offset.x, pb.offset.y)
            }
            drawPath(
                segment,
                Color(SandboxTokens.brandGold),
                alpha = ROUTE_ALPHA,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeWidth),
            )
        }
    }
}

/** 画面纵向占比：地形贴片按视口高度的比例落位，避免远近缩放时贴片飘出屏。 */
private const val RIG_HEIGHT_RATIO: Float = 0.42f

/** 行军路线线宽（dp）。 */
private const val ROUTE_STROKE_DP: Int = 2

/** 路线可见段透明度。 */
private const val ROUTE_ALPHA: Float = 0.85f
