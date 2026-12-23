package io.legado.app.ui.map.sandbox

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import io.legado.app.constant.AppLog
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

/** 太阳光方向（东 / 北 / 上单位分量），由配置方位角 / 高度角在首次装配时算定一份。 */
private val SUN_DIR: SandboxVec3 = SandboxVec3(
    x = sin(Math.toRadians(SandboxConfig.TERRAIN_SUN_AZIMUTH_DEG)) *
        cos(Math.toRadians(SandboxConfig.TERRAIN_SUN_ALTITUDE_DEG)),
    y = cos(Math.toRadians(SandboxConfig.TERRAIN_SUN_AZIMUTH_DEG)) *
        cos(Math.toRadians(SandboxConfig.TERRAIN_SUN_ALTITUDE_DEG)),
    z = sin(Math.toRadians(SandboxConfig.TERRAIN_SUN_ALTITUDE_DEG)),
)

// 帧间复用缓冲：顶点投影标量 + 三角排序序；仅在网格变长时扩容，避免每帧 new 列表 / 排序条目对象。
// 为什么放文件级：地形绘制只在主线程循环内发生，缓冲不跨线程共享；几何结果帧内读完即弃，不留跨帧残留。
private var projX = FloatArray(0)
private var projY = FloatArray(0)
private var projDepth = DoubleArray(0)
private var triOrder = IntArray(0)
private var triDepth = DoubleArray(0)
private var triTmp = IntArray(0)

// 排序结果跨帧复用：画家算法只随相机姿态或网格变化；姿态 / 网格 / 画幅未变即跳过深度扫面与归并。
// 与上方标量缓冲同口径：只在主线程绘制循环访问，不跨线程共享。
private var lastTerrainMesh: SandboxTerrainMesh? = null
private var lastTerrainPoseKey: Long = 0L
private var lastTerrainViewportW: Float = 0f
private var lastTerrainViewportH: Float = 0f
private var lastTerrainMaxUp: Double = 1.0

/** 瞬态 Path：帧内逐三角 reset 重建，画完即弃；不与任何跨帧缓存路径共用实例。 */
private val terrainPath = Path()

/** 路线尾迹复用 Path：逐段 reset 重建，避免每段 new Path；帧内读完即弃。 */
private val trailPath = Path()

/** 路线投影点复用缓冲：每条尾迹画前清空，容量跨帧保留，避免每帧 new 列表。 */
private val trailPoints = ArrayList<Offset>()

/**
 * 地形网格上屏：投影 → 画家算法远先近后 → 逐三角填色。
 * 整片无有效高程（[SandboxTerrainMesh.flat]）时跳过隆起面，保留绢帛底，不画平贴色块。
 */
fun DrawScope.drawSandboxTerrain(mesh: SandboxTerrainMesh, rig: CameraRig) {
    if (mesh.flat) return
    val proj = SandboxRigProjection(size.width, size.height, rig)

    // 顶点投影：结果按顶点序写回复用标量缓冲，供三角索引按下标取深度 / 落点。
    val vCount = mesh.vertices.size
    if (projX.size < vCount) {
        projX = FloatArray(vCount); projY = FloatArray(vCount); projDepth = DoubleArray(vCount)
    }
    mesh.vertices.forEachIndexed { i, v ->
        val p = proj.project(v.east, v.north, v.up)
        projX[i] = p.x
        projY[i] = p.y
        projDepth[i] = p.depth
    }

    // 画家算法：三角按平均深度升序（远 → 近）；正交无背面剔除，坡面双面可见。
    // 深度相等时按原索引 tie-break，复刻稳定排序的相对遮挡顺序。
    val tCount = mesh.triangles
    if (triOrder.size < tCount) {
        triOrder = IntArray(tCount); triDepth = DoubleArray(tCount)
    }
    // 姿态 / 网格 / 画幅未变时复用上一帧三角序与高程基准：投影落点仍逐帧重算（路径坐标需要），
    // 但深度扫面与归并排序整段跳过；网格由装配层按 SandboxMeshTier 限三角预算，排序量随档收敛。
    val poseKey = sandboxTerrainPoseKey(rig, size.width, size.height)
    val poseUnchanged = mesh === lastTerrainMesh && poseKey == lastTerrainPoseKey &&
        lastTerrainViewportW == size.width && lastTerrainViewportH == size.height
    if (!poseUnchanged) {
        // 高程归一基准：扫一遍顶点取最高 up，三角按平均 up 落低 / 中 / 高带；网格平平时基准取 1 防除零。
        var maxUp = 0.0
        mesh.vertices.forEach { v -> if (v.up > maxUp) maxUp = v.up }
        if (maxUp <= 0.0) maxUp = 1.0
        lastTerrainMaxUp = maxUp
        for (k in 0 until tCount) {
            val i = k * 3
            val a = mesh.indices[i]
            val b = mesh.indices[i + 1]
            val c = mesh.indices[i + 2]
            triOrder[k] = k
            triDepth[k] = (projDepth[a] + projDepth[b] + projDepth[c]) / 3.0
        }
        sortTriOrder(triOrder, tCount, triDepth)
        lastTerrainMesh = mesh
        lastTerrainPoseKey = poseKey
        lastTerrainViewportW = size.width
        lastTerrainViewportH = size.height
    }
    val maxUp = lastTerrainMaxUp

    for (k in 0 until tCount) {
        val i = triOrder[k] * 3
        val a = mesh.indices[i]
        val b = mesh.indices[i + 1]
        val c = mesh.indices[i + 2]
        val lit = faceLighting(mesh, a, b, c)
        val avgUp = (mesh.vertices[a].up + mesh.vertices[b].up + mesh.vertices[c].up) / 3.0
        val upNorm = (avgUp / maxUp).coerceIn(0.0, 1.0)
        terrainPath.reset()
        terrainPath.moveTo(projX[a], projY[a])
        terrainPath.lineTo(projX[b], projY[b])
        terrainPath.lineTo(projX[c], projY[c])
        terrainPath.close()
        drawPath(terrainPath, reliefColor(lit, upNorm))
    }
}

/**
 * 三角序原地归并排序：按（平均深度升序，原索引 tie-break）重排 order 前 count 项。
 * 为什么不用 Array<Int>.sortedWith / IntArray.sortWith：Kotlin 的 IntArray 没有 sortWith，
 * 装箱成 List<Int> 又会每帧分配 N 个 Integer 与 Comparator 对象；原地归并 O(n log n) 最坏界、
 * 稳定且天然以原索引 tie-break，临时区复用文件级缓冲不逐帧分配。
 */
private fun sortTriOrder(order: IntArray, count: Int, depth: DoubleArray) {
    if (triTmp.size < count) triTmp = IntArray(count)
    var width = 1
    while (width < count) {
        var l = 0
        while (l < count) {
            val m = minOf(l + width, count)
            val r = minOf(l + width * 2, count)
            var i = l
            var j = m
            var k = l
            while (i < m && j < r) {
                val ai = order[i]
                val aj = order[j]
                val di = depth[ai]
                val dj = depth[aj]
                if (di < dj || (di == dj && ai <= aj)) triTmp[k++] = order[i++] else triTmp[k++] = order[j++]
            }
            while (i < m) triTmp[k++] = order[i++]
            while (j < r) triTmp[k++] = order[j++]
            for (q in l until r) order[q] = triTmp[q]
            l += width * 2
        }
        width *= 2
    }
}

/** 地形姿态签名：偏航 / 倾角 / 距离 / 平移 + 画幅位模式混入；投影输入任一变化即失效排序缓存。 */
private fun sandboxTerrainPoseKey(rig: CameraRig, w: Float, h: Float): Long {
    var key = 0x9E3779B9L
    key = key * 31 + rig.yawDeg.toRawBits()
    key = key * 31 + rig.tiltDeg.toRawBits()
    key = key * 31 + rig.distance.toRawBits()
    key = key * 31 + rig.panEastKm.toRawBits()
    key = key * 31 + rig.panNorthKm.toRawBits()
    key = key * 31 + w.toRawBits()
    key = key * 31 + h.toRawBits()
    return key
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

/** 受光系数 → 绢帛面到暖金的地貌色：0 暗部绢帛，1 受光暖金，中段过渡不跳色。 */
/**
 * 晕渲 + 高程分带：coeff 为斜射光照度（低 → 高），upNorm 为归一化高程（0 谷底 → 1 峰脊）。
 * 低带取石青（谷底 / 水面口径），中带取绢面，高带取暖金；照度再向暖金做小幅混入，
 * 不叠硬等高线（等高线提取留待高程栅格插口）。
 */
private fun reliefColor(coeff: Double, upNorm: Double): Color {
    val t = coeff.coerceIn(0.0, 1.0).toFloat()
    val base = when {
        upNorm <= TERRAIN_LOW_UP_NORM -> Color(SandboxTokens.stoneBlue).copy(alpha = TERRAIN_LOW_ALPHA)
        upNorm >= TERRAIN_HIGH_UP_NORM -> Color(SandboxTokens.brandGold)
        else -> Color(SandboxTokens.bgSurface)
    }
    return lerp(base, Color(SandboxTokens.brandGold), t * TERRAIN_LIGHT_GOLD_MIX)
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
        trailPoints.clear()
        trail.points.forEach { p ->
            // 采样异常留痕：高程采样契约本不该抛；兜底仍回落 0.0，计数限流只记前 3 起，避免逐点 / 逐帧刷屏。
            val h = runCatching { scene.elevation.heightAt(p.lat, p.lng) }.getOrElse { ex ->
                trailSampleErrorCount++
                if (trailSampleErrorCount <= TRAIL_SAMPLE_ERROR_LOG_CAP) {
                    runCatching { AppLog.put("路线高程采样失败，回落基准面", ex) }
                }
                0.0
            }
            val up = if (h.isFinite()) h.coerceAtLeast(0.0) else 0.0
            val (east, north) = p.toLocalKm(rig.focus)
            val pt = proj.project(east, north, up)
            trailPoints.add(Offset(pt.x, pt.y))
        }
        if (trailPoints.size < 2) return@forEach
        trailPoints.zipWithNext { pa, pb ->
            trailPath.reset()
            trailPath.moveTo(pa.x, pa.y)
            trailPath.lineTo(pb.x, pb.y)
            drawPath(
                trailPath,
                Color(SandboxTokens.brandGold),
                alpha = ROUTE_ALPHA,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeWidth),
            )
        }
    }
}

/** 行军路线线宽（dp）。 */
/** 高程分带阈值（归一化 up）：≤低带进石青，≥高带进暖金，中间绢面。 */
private const val TERRAIN_LOW_UP_NORM: Double = 0.22
private const val TERRAIN_HIGH_UP_NORM: Double = 0.72
/** 低带石青不透明度比率；照度向暖金混入上限。 */
private const val TERRAIN_LOW_ALPHA: Float = 0.35f
private const val TERRAIN_LIGHT_GOLD_MIX: Float = 0.28f

private const val ROUTE_STROKE_DP: Int = 2

/** 路线可见段透明度。 */
private const val ROUTE_ALPHA: Float = 0.85f

/** 高程采样异常留痕上限：达到后不再写日志，仅主线程绘制循环访问，不跨线程共享。 */
private const val TRAIL_SAMPLE_ERROR_LOG_CAP: Int = 3

/** 路线高程采样异常计数：配合上限限流，避免日志被逐点逐帧刷爆。 */
private var trailSampleErrorCount = 0
