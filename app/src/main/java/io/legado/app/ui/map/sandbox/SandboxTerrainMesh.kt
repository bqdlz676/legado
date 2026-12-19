package io.legado.app.ui.map.sandbox

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 沙盘地形网格 · 纯 JVM 装配层（ui/map/sandbox 独占，无 Android / Compose 依赖）。
 *
 * 分工：本件只把 [TerrainElevation] 高度场采样成局部 km 网格 → 三角索引 → 面积加权顶点法线；
 * 投影、上色、深度排序全部留给渲染 pass。装配是**同步可调用纯函数**：静态快照帧、单测、
 * 真机首帧走同一入口，不挂后台协程，避免静态帧拍不到三角面。
 *
 * 兜底约定：采样器返 NaN / 无穷 / 抛异常 → 该点钳 0.0；整片无有效高程时 [SandboxTerrainMesh.flat]
 * 置 true，渲染层回落平面绢底，不造半残隆起。
 */

/** 局部 3D 向量：东 X / 北 Y / 上 Z。 */
data class SandboxVec3(val x: Double, val y: Double, val z: Double) {

    operator fun plus(o: SandboxVec3): SandboxVec3 =
        SandboxVec3(x + o.x, y + o.y, z + o.z)

    fun cross(o: SandboxVec3): SandboxVec3 = SandboxVec3(
        y * o.z - z * o.y,
        z * o.x - x * o.z,
        x * o.y - y * o.x,
    )

    fun dot(o: SandboxVec3): Double = x * o.x + y * o.y + z * o.z

    fun length(): Double = sqrt(x * x + y * y + z * z)

    /** 归一化；退化零向量兜底朝上（法线不能指向地下）。 */
    fun normalize(): SandboxVec3 {
        val l = length()
        if (l <= 1e-12) return SandboxVec3(0.0, 0.0, 1.0)
        var nx = x / l
        var ny = y / l
        var nz = z / l
        // 背面剔除口径下法线必须朝上：z 为负说明绕向翻了，整体取反。
        if (nz < 0.0) {
            nx = -nx; ny = -ny; nz = -nz
        }
        return SandboxVec3(nx, ny, nz)
    }
}

/** 网格顶点：局部世界坐标 (eastKm, northKm, up) + 单位法线。 */
data class SandboxMeshVertex(
    val east: Double,
    val north: Double,
    val up: Double,
    val normal: SandboxVec3,
)

/**
 * 装配好的地形网格。
 *
 * @param vertices 行优先顶点序列；行 0 北缘、列 0 西缘
 * @param indices 三角索引展平序列，每 3 个 int 一三角
 * @param triangles 三角面总数（渲染预算核算用）
 * @param flat 整片无有效高程（全 0）= true，渲染层可不画隆起面
 */
class SandboxTerrainMesh(
    val cols: Int,
    val rows: Int,
    val west: Double,
    val east: Double,
    val north: Double,
    val south: Double,
    val vertices: List<SandboxMeshVertex>,
    val indices: List<Int>,
    val triangles: Int,
    val flat: Boolean,
) {

    /**
     * 顶点受光系数缓存（法线只由网格决定，太阳方向是常量）：一次算定，绘制每帧只做三角平均。
     * 原实现每帧每三角重做 3 次 dot + 三角函数，属于纯重复计算。
     */
    internal val vertexLighting: DoubleArray by lazy(LazyThreadSafetyMode.NONE) {
        val sunAz = Math.toRadians(SandboxConfig.TERRAIN_SUN_AZIMUTH_DEG)
        val sunAlt = Math.toRadians(SandboxConfig.TERRAIN_SUN_ALTITUDE_DEG)
        val sx = sin(sunAz) * cos(sunAlt)
        val sy = cos(sunAz) * cos(sunAlt)
        val sz = sin(sunAlt)
        val ambient = SandboxConfig.TERRAIN_AMBIENT_LIGHT
        DoubleArray(vertices.size) { i ->
            val n = vertices[i].normal
            val lambert = (n.x * sx + n.y * sy + n.z * sz).coerceAtLeast(0.0)
            ambient + (1.0 - ambient) * lambert
        }
    }

    /**
     * 全网格有效高程峰值（等高线 bandColor 归一用）：网格建好后不变，一次算定；
     * 原实现每帧遍历全部顶点。无有效非负峰值时保留 NEGATIVE_INFINITY 语义由调用方判 bandValid。
     */
    internal val peakUp: Double by lazy(LazyThreadSafetyMode.NONE) {
        var maxUp = Double.NEGATIVE_INFINITY
        for (v in vertices) {
            if (v.up.isFinite() && v.up > maxUp) maxUp = v.up
        }
        maxUp
    }
}

/** 网格细分档位：只决定边点数与三角预算，不削减隆起 / 光照有无。 */
enum class SandboxMeshTier { HIGH, MID, LOW }

object SandboxTerrainMeshBuilder {

    /**
     * 短边 dp → 档位。非有限 / 读不到回落 [SandboxMeshTier.MID] 保守档；
     * 阈值口径对齐地形地球仪 `TerrainDemSource.deviceTier`（380 / 300）。
     */
    fun tierOf(shortSideDp: Float): SandboxMeshTier {
        val side = if (shortSideDp.isFinite()) shortSideDp.coerceAtLeast(0f) else 320f
        return when {
            side >= 380f -> SandboxMeshTier.HIGH
            side >= 300f -> SandboxMeshTier.MID
            else -> SandboxMeshTier.LOW
        }
    }

    /** 档位 → 边点数；格数 = steps²，三角 = 2·(steps-1)²。 */
    private fun stepsOf(tier: SandboxMeshTier): Int = when (tier) {
        SandboxMeshTier.HIGH -> SandboxConfig.TERRAIN_MESH_STEPS_HIGH
        SandboxMeshTier.MID -> SandboxConfig.TERRAIN_MESH_STEPS_MID
        SandboxMeshTier.LOW -> SandboxConfig.TERRAIN_MESH_STEPS_LOW
    }

    /** 档位三角预算上限（装配后 [SandboxTerrainMesh.triangles] 不得越过此线）。 */
    fun triangleBudget(tier: SandboxMeshTier): Int = when (tier) {
        SandboxMeshTier.HIGH -> SandboxConfig.TERRAIN_MESH_TRIS_HIGH
        SandboxMeshTier.MID -> SandboxConfig.TERRAIN_MESH_TRIS_MID
        SandboxMeshTier.LOW -> SandboxConfig.TERRAIN_MESH_TRIS_LOW
    }

    /**
     * 高程采样器 → 网格（同步纯函数）。
     *
     * @param elevation 地形高度采样器；空数据实现返 0.0
     * @param focus 网格中心（相机焦点经纬度）
     * @param halfSpanDeg 包围盒半宽（度），取 [SandboxConfig.TERRAIN_MESH_HALF_SPAN_DEG]
     * @param tier 细分档位
     */
    fun build(
        elevation: TerrainElevation,
        focus: LatLng,
        halfSpanDeg: Double,
        tier: SandboxMeshTier,
    ): SandboxTerrainMesh {
        val cols = stepsOf(tier)
        val rows = cols
        val west = focus.lng - halfSpanDeg
        val east = focus.lng + halfSpanDeg
        val north = focus.lat + halfSpanDeg
        val south = focus.lat - halfSpanDeg

        // 1) 采样高程（世界单位），行 0 北缘；违约采样器抛异常 / NaN 一律钳 0。
        val heights = ArrayList<ArrayList<Double>>(rows)
        var maxAbs = 0.0
        for (r in 0 until rows) {
            val row = ArrayList<Double>(cols)
            val lat = north - r / (rows - 1.0) * (north - south)
            for (c in 0 until cols) {
                val lng = west + c / (cols - 1.0) * (east - west)
                val h = runCatching { elevation.heightAt(lat, lng) }.getOrElse { 0.0 }
                val v = if (h.isFinite()) h.coerceAtLeast(0.0) else 0.0
                row.add(v)
                if (v > maxAbs) maxAbs = v
            }
            heights.add(row)
        }
        val flat = maxAbs <= 1e-6

        // 2) 局部 km 坐标：以 focus 为原点，等距圆柱近似（视野有限，弧形误差可忽略）。
        fun localKm(lat: Double, lng: Double): Pair<Double, Double> {
            val midLat = Math.toRadians((focus.lat + lat) / 2)
            val eastKm = (lng - focus.lng) * SandboxConfig.EARTH_RADIUS_KM * cos(midLat)
            val northKm = (lat - focus.lat) * SandboxConfig.EARTH_RADIUS_KM
            return eastKm to northKm
        }

        // 3) 顶点世界坐标；法线累加器按面积加权跨相邻面共享。
        val rawVertices = ArrayList<SandboxMeshVertex>(cols * rows)
        val normalAcc = Array(cols * rows) { SandboxVec3(0.0, 0.0, 0.0) }
        for (r in 0 until rows) {
            val lat = north - r / (rows - 1.0) * (north - south)
            for (c in 0 until cols) {
                val lng = west + c / (cols - 1.0) * (east - west)
                val (e, n) = localKm(lat, lng)
                rawVertices.add(SandboxMeshVertex(e, n, heights[r][c], SandboxVec3(0.0, 0.0, 1.0)))
            }
        }

        fun idx(r: Int, c: Int) = r * cols + c

        // 4) 三角索引：每格两三角 (00,10,11) / (00,11,01)；同时累加法线。
        val indices = ArrayList<Int>((rows - 1) * (cols - 1) * 6)
        for (r in 0 until rows - 1) {
            for (c in 0 until cols - 1) {
                val i00 = idx(r, c)
                val i10 = idx(r, c + 1)
                val i01 = idx(r + 1, c)
                val i11 = idx(r + 1, c + 1)
                indices.add(i00); indices.add(i10); indices.add(i11)
                indices.add(i00); indices.add(i11); indices.add(i01)

                val p00 = rawVertices[i00]
                val p10 = rawVertices[i10]
                val p11 = rawVertices[i11]
                val p01 = rawVertices[i01]
                accumulateFace(normalAcc, i00, i10, i11, p00, p10, p11)
                accumulateFace(normalAcc, i00, i11, i01, p00, p11, p01)
            }
        }

        // 5) 法线归一回写；退化面法线兜底朝上。
        val vertices = rawVertices.mapIndexed { i, v ->
            v.copy(normal = normalAcc[i].normalize())
        }

        return SandboxTerrainMesh(
            cols = cols,
            rows = rows,
            west = west,
            east = east,
            north = north,
            south = south,
            vertices = vertices,
            indices = indices,
            triangles = indices.size / 3,
            flat = flat,
        )
    }

    /** 单三角面法线（未归一）按面积累加进三个顶点的共享法线。 */
    private fun accumulateFace(
        acc: Array<SandboxVec3>,
        aIdx: Int,
        bIdx: Int,
        cIdx: Int,
        a: SandboxMeshVertex,
        b: SandboxMeshVertex,
        c: SandboxMeshVertex,
    ) {
        val ab = SandboxVec3(b.east - a.east, b.north - a.north, b.up - a.up)
        val ac = SandboxVec3(c.east - a.east, c.north - a.north, c.up - a.up)
        val fn = ab.cross(ac)
        acc[aIdx] = acc[aIdx] + fn
        acc[bIdx] = acc[bIdx] + fn
        acc[cIdx] = acc[cIdx] + fn
    }
}
