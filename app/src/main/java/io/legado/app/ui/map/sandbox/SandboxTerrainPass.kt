package io.legado.app.ui.map.sandbox

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp

/**
 * 沙盘地形上屏 pass（Compose Canvas 绘制层，ui/map/sandbox 独占）。
 *
 * 管线：纯 JVM 网格 [SandboxTerrainMesh] → 相机姿态（yaw / tilt / distance / pan）正交投影 →
 * 画家算法按深度排序 → 逐三角 Lambert 法线光照 + 环境光填色。
 *
 * 性能口径：网格顶点 / 索引在装配层一次缓存，本 pass 不重建网格；每帧只做投影与排序。
 * 2026-12-20 穷举垃圾点优化：投影结果写进 [SandboxRenderScratch] 的原始类型数组（原每帧
 * 每顶点 new RigProjectedPoint）；三角深度与排序索引走预分配数组 + 原始类型快排（原每帧
 * new ArrayList<TriEntry> + data class + 装箱比较器）；整帧复用同一个 Path（原每三角 new Path）；
 * 顶点受光系数在网格上 lazy 缓存（原每帧每三角重复点积）；尾迹整条复用一条 Path + 单个
 * Stroke（原每段 new Path + new Stroke），投影不再每点装箱 Pair。
 *
 * 投影为正交（无透视除法）：近大远小的纵深由「分层视差 + 坡面明暗」模拟，取舍理由见
 * `docs/研究/接线/接线-3D.md` 透视取舍节；本 pass 不改 core/globe 共用投影契约。
 */

private val TERRAIN_LOW_COLOR: Color = Color(SandboxTokens.bgSurface)
private val TERRAIN_HIGH_COLOR: Color = Color(SandboxTokens.brandGold)

/**
 * 地形网格上屏：投影 → 画家算法远先近后 → 逐三角填色。
 * 整片无有效高程（[SandboxTerrainMesh.flat]）时跳过隆起面，保留绢帛底，不画平贴色块。
 */
internal fun DrawScope.drawSandboxTerrain(
    mesh: SandboxTerrainMesh,
    rig: CameraRig,
    scratch: SandboxRenderScratch = SandboxRenderScratch(),
) {
    if (mesh.flat) return
    val proj = SandboxRigProjection(size.width, size.height, rig)

    val verts = mesh.vertices
    val vertexCount = verts.size
    val inds = mesh.indices
    val triCount = inds.size / 3
    if (vertexCount == 0 || triCount == 0) return

    scratch.ensureTerrain(vertexCount, triCount)
    val px = scratch.px
    val py = scratch.py
    val depth = scratch.depth
    val buf = scratch.projBuf
    // 顶点投影一次，写进原始类型数组，三角共用
    for (i in 0 until vertexCount) {
        val v = verts[i]
        proj.projectInto(v.east, v.north, v.up, buf)
        px[i] = buf.x
        py[i] = buf.y
        depth[i] = buf.depth
    }

    // 画家算法：三角按平均深度升序（远 → 近）；正交无背面剔除，坡面双面可见。
    val triDepth = scratch.triDepth
    val order = scratch.order
    for (t in 0 until triCount) {
        val base = t * 3
        val a = inds[base]
        val b = inds[base + 1]
        val c = inds[base + 2]
        triDepth[t] = (depth[a] + depth[b] + depth[c]) / 3.0
        order[t] = t
    }
    scratch.sortTriOrder(triCount)

    val lighting = mesh.vertexLighting
    val path = scratch.path
    for (k in 0 until triCount) {
        val base = order[k] * 3
        val a = inds[base]
        val b = inds[base + 1]
        val c = inds[base + 2]
        val lit = (lighting[a] + lighting[b] + lighting[c]) / 3.0
        path.reset()
        path.moveTo(px[a], py[a])
        path.lineTo(px[b], py[b])
        path.lineTo(px[c], py[c])
        path.close()
        drawPath(path, reliefColor(lit))
    }
}

/** 受光系数 → 绢帛面到暖金的地貌色：0 暗部绢帛，1 受光暖金，中段过渡不跳色。 */
private fun reliefColor(coeff: Double): Color {
    val t = coeff.coerceIn(0.0, 1.0).toFloat()
    return lerp(TERRAIN_LOW_COLOR, TERRAIN_HIGH_COLOR, t)
}

/**
 * 战役路线叠加：行军尾迹折线贴地投影，暖金描边；高程采样失败回落基准面，不抛异常。
 * 路线压在地形晕渲之上、标注之下；站点不足 2 的尾迹整条不画（数据闸门，不补假线）。
 *
 * 优化：一条尾迹只建一条 Path、只建一个 Stroke，不再逐段 new Path / new Stroke；
 * 投影经 [writeLocalKm] + [SandboxRigProjection.projectInto] 写进预分配缓冲，不产生中间列表。
 */
internal fun DrawScope.drawSandboxTrails(
    scene: SandboxScene,
    rig: CameraRig,
    scratch: SandboxRenderScratch = SandboxRenderScratch(),
) {
    val trails = scene.visibleTrails()
    if (trails.isEmpty()) return
    val proj = SandboxRigProjection(size.width, size.height, rig)
    val strokeWidth = ROUTE_STROKE_DP.dp.toPx()
    val stroke = Stroke(width = strokeWidth)
    val color = Color(SandboxTokens.brandGold)
    val localKm = scratch.localKm
    val buf = scratch.projBuf
    val path = scratch.path
    val elevation = scene.elevation
    val focus = rig.focus

    trails.forEach { trail ->
        val pts = trail.points
        if (pts.size < 2) return@forEach
        val h0 = try {
            elevation.heightAt(pts[0].lat, pts[0].lng)
        } catch (_: Throwable) {
            0.0
        }
        val up0 = if (h0.isFinite()) h0.coerceAtLeast(0.0) else 0.0
        writeLocalKm(pts[0].lat, pts[0].lng, focus, localKm)
        proj.projectInto(localKm[0], localKm[1], up0, buf)
        path.reset()
        path.moveTo(buf.x, buf.y)
        for (i in 1 until pts.size) {
            val p = pts[i]
            val h = try {
                elevation.heightAt(p.lat, p.lng)
            } catch (_: Throwable) {
                0.0
            }
            val up = if (h.isFinite()) h.coerceAtLeast(0.0) else 0.0
            writeLocalKm(p.lat, p.lng, focus, localKm)
            proj.projectInto(localKm[0], localKm[1], up, buf)
            path.lineTo(buf.x, buf.y)
        }
        drawPath(path, color, alpha = ROUTE_ALPHA, style = stroke)
    }
}

/** 行军路线线宽（dp）。 */
private const val ROUTE_STROKE_DP: Int = 2

/** 路线可见段透明度。 */
private const val ROUTE_ALPHA: Float = 0.85f