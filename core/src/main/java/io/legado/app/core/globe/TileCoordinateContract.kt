package io.legado.app.core.globe

import kotlin.math.floor
import kotlin.math.abs

/**
 * 瓦片坐标契约（纯 JVM 纯函数，零平台依赖）。
 *
 * 归属理由：层级 z / 行列 (x, y) / 经纬度 / 层级画布全局像素四者互转、八邻接枚举、
 * 拼缝容差判定，全是只吃标量与不可变数据类的纯数学；瓦片下载、贴图采样、纹理缓存、
 * 翻页与渲染一律归上层，本文件不持有数据源、不读平台上下文。
 *
 * 投影口径：等距圆柱（plate carrée）切片，与 [GlobeProjection] 的经纬度约定逐字对齐——
 * 纬度 lat ∈ [-90, 90]，经度 lng ∈ (-180, 180]；z 级整球切为 cols = rows = 2^z 格，
 * 经度每格 360°/cols，纬度每格 180°/rows；x 列东向递增，y 行南向递增，原点在左上角。
 * 本文件只读消费 [GlobeProjection.wrapLng] / [GlobeProjection.clampLat] 的归一化口径，
 * 不改 [GlobeProjection] 一行。
 *
 * 边界口径（对齐写码期必读 §1.3：边界进类型，禁 `null` / 默认值兜底 / 静默降级）：
 *  - 层级非法（负层级 / 超最大层级）、行列越界、瓦片边长非正（除零）→ [TileContractResult.OutOfRange]；
 *  - 数据源未提供目标瓦片 → [TileContractResult.MissingTile]；
 *  - 坐标非有限（NaN / 无穷）、极区投影退化 → [TileContractResult.InsufficientData]；
 *  - 其余正常解析 → [TileContractResult.Resolved]。全程不抛异常穿透、不返回 `null`。
 */

/** 瓦片行列坐标（XYZ 四叉树编号；z 层级，x 列，y 行；x/y 合法区间见 [GlobeTileContract]）。 */
data class GlobeTileCoord(
    val z: Int,
    val x: Int,
    val y: Int,
)

/** 瓦片地理边界（度；north/south 为纬向上下边，west/east 为经向左右边）。 */
data class GlobeTileBounds(
    val west: Double,
    val east: Double,
    val north: Double,
    val south: Double,
)

/**
 * 层级 z 整幅瓦片画布上的全局像素点。
 * @param px 画布全局 x px（原点在画布左上角，东向递增）
 * @param py 画布全局 y px（原点在画布左上角，南向递增）
 * @param z 所属层级
 * @param tilePx 单瓦片边长 px；全局画布宽高 = 2^z × tilePx
 */
data class GlobeTilePixel(
    val px: Double,
    val py: Double,
    val z: Int,
    val tilePx: Int,
)

/** 八邻接方向；枚举顺序即 [GlobeTileContract.neighbors] 产出顺序（先北半圈再南半圈，顺时针）。 */
enum class GlobeNeighborDir {
    /** 正北（同列上一行）。 */
    N,

    /** 东北（右列上一行）。 */
    NE,

    /** 正东（右列同行）。 */
    E,

    /** 东南（右列下一行）。 */
    SE,

    /** 正南（同列下一行）。 */
    S,

    /** 西南（左列下一行）。 */
    SW,

    /** 正西（左列同行）。 */
    W,

    /** 西北（左列上一行）。 */
    NW,
}

/**
 * 邻接枚举条目：解析到瓦片为 [Present]；行向越界（极区方向无对应瓦片）为 [Absent]，
 * 带请求坐标与缺失原因，供上层决定是否降级取邻级瓦片，core 不凭空补瓦片。
 */
sealed interface GlobeNeighborEntry {
    data class Present(val dir: GlobeNeighborDir, val coord: GlobeTileCoord) : GlobeNeighborEntry
    data class Absent(val dir: GlobeNeighborDir, val coord: GlobeTileCoord, val reason: String) : GlobeNeighborEntry
}

/** 拼缝容差判定快照（不可变；matched 为实测缝差是否落在容差带内）。 */
data class GlobeSeamCheck(
    val matched: Boolean,
    val gapPx: Double,
    val tolerancePx: Double,
)

/**
 * 瓦片契约统一结果（恒非 null）。四态之外不抛异常、不返 `null`：
 * @param T 成功态承载的数据类型；失败态一律落 Nothing 分支。
 */
sealed interface TileContractResult<out T> {

    /** 正常解析成功；value 为不可变结果快照。 */
    data class Resolved<T>(val value: T) : TileContractResult<T>

    /**
     * 越界。
     * @param dimension 越界维度名：zoom / tileX / tileY / tilePx / pixelX / pixelY / tolerancePx
     * @param requested 实际越界值（Int 维度也提升 Double 统一携带）
     * @param bounds 合法区间的可读说明（含依据常量名，便于回源）
     */
    data class OutOfRange(
        val dimension: String,
        val requested: Double,
        val bounds: String,
    ) : TileContractResult<Nothing>

    /** 目标瓦片在当前数据源中缺失；coord 为请求坐标。 */
    data class MissingTile(val coord: GlobeTileCoord) : TileContractResult<Nothing>

    /** 数据不足 / 输入退化；reason 为可读原因（非有限坐标、极区退化等），不静默降级。 */
    data class InsufficientData(val reason: String) : TileContractResult<Nothing>
}

object GlobeTileContract {

    /** 层级下限：0 级整球一张瓦片（XYZ 惯例根节点）。 */
    const val MIN_ZOOM: Int = 0

    /**
     * 层级上限：18 级。
     * 依据：通用 slippy-map 出图主流区间 0–19；core 不绑数据源，取 18 留一档余量，
     * 同时避免 2^z 列数继续放大后位运算 / 画布尺寸溢出；再高的细分归上层数据源策略。
     */
    const val MAX_ZOOM: Int = 18

    /**
     * 默认单瓦片边长 px：256。
     * 依据：XYZ 瓦片惯例边长 256px（OSM / Google 切片同口径）；512 高清瓦片由调用方显式传入，
     * core 不内置第二套边长常量。
     */
    const val DEFAULT_TILE_PX: Int = 256

    /**
     * 拼缝容差（px）：0.5。
     * 依据：屏幕渲染亚像素采样惯例——半像素以内的浮点对齐抖动不判拼缝断裂，整像素错位才判脱缝；
     * 容差带集中在此处，散落在判定函数里的魔法数一律回收到本常量。
     */
    const val SEAM_TOLERANCE_PX: Double = 0.5

    /**
     * 极区退化纬度阈值（度）：|lat| ≥ 85.0 视为极区投影退化。
     * 依据：对齐 [GlobeCameraContract.PITCH_LIMIT_DEG]=85.0 的高纬剔除口径，两处同一阈值，
     * 避免相机侧已按 85° 限幅、瓦片侧却仍在极区切片造成口径分裂；此线以上球面东西向收敛于
     * 极点，等距圆柱切片纵横比严重失真，不参与瓦片拼接。
     */
    const val POLAR_DEGENERATE_LAT: Double = 85.0

    // ── 失败原因常量：集中一处，测试与上层按同一文案回源，禁散落字符串字面量。 ──

    /** 坐标非有限（NaN / 无穷），无法投影到瓦片网格。 */
    const val REASON_NONFINITE_COORD: String = "经纬度非有限值（NaN/无穷），无法投影到瓦片网格"

    /** 极区投影退化：高纬切片东西向收敛于极点，纵横比失真。 */
    const val REASON_POLAR_DEGENERATE: String = "极区投影退化：|lat|≥85° 东西向切片在球面收敛于极点，瓦片纵横比失真，不参与拼接"

    /** 行向邻接越界：该方向无对应瓦片。 */
    const val REASON_ROW_OUT_OF_BAND: String = "行向越界：该邻接方向无对应瓦片（极区方向不补瓦片）"

    /** 两片瓦片不共边，无法判定拼缝。 */
    const val REASON_NOT_ADJACENT: String = "两片瓦片不共边，无法判定拼缝对齐"

    // ─────────────────────────── 层级与网格 ───────────────────────────

    /** z 级网格列数 = 行数 = 2^z；层级非法时返回 [TileContractResult.OutOfRange]。 */
    fun tileCount(z: Int): TileContractResult<Int> = when {
        z < MIN_ZOOM -> TileContractResult.OutOfRange(
            dimension = "zoom",
            requested = z.toDouble(),
            bounds = "[$MIN_ZOOM, $MAX_ZOOM]",
        )
        z > MAX_ZOOM -> TileContractResult.OutOfRange(
            dimension = "zoom",
            requested = z.toDouble(),
            bounds = "[$MIN_ZOOM, $MAX_ZOOM]",
        )
        else -> TileContractResult.Resolved(1 shl z)
    }

    /** 层级越界时携带原始失败结果；合法返回 null。供各入口统一先卡层级再算网格。 */
    private fun zoomOutOfRange(z: Int): TileContractResult.OutOfRange? = when {
        z < MIN_ZOOM -> TileContractResult.OutOfRange(
            dimension = "zoom",
            requested = z.toDouble(),
            bounds = "[$MIN_ZOOM, $MAX_ZOOM]",
        )
        z > MAX_ZOOM -> TileContractResult.OutOfRange(
            dimension = "zoom",
            requested = z.toDouble(),
            bounds = "[$MIN_ZOOM, $MAX_ZOOM]",
        )
        else -> null
    }

    // ─────────────────────────── 经纬度 ↔ 瓦片 ───────────────────────────

    /**
     * 经纬度 → 瓦片坐标。
     * 经度按 [GlobeProjection.wrapLng] 回绕到 (-180, 180]，跨 ±180° 经线时列号按列数取模；
     * 纬度先 [GlobeProjection.clampLat] 夹取，行号落在首末行内；极区退化 / 非有限坐标走失败分支。
     */
    fun tileAt(lat: Double, lng: Double, z: Int): TileContractResult<GlobeTileCoord> {
        zoomOutOfRange(z)?.let { return it }
        val cols = 1 shl z

        if (!lat.isFinite() || !lng.isFinite()) {
            return TileContractResult.InsufficientData(REASON_NONFINITE_COORD)
        }
        val latClamped = GlobeProjection.clampLat(lat)
        if (abs(latClamped) >= POLAR_DEGENERATE_LAT) {
            return TileContractResult.InsufficientData(REASON_POLAR_DEGENERATE)
        }

        val lngWrapped = GlobeProjection.wrapLng(lng)
        val rawX = (lngWrapped + 180.0) / 360.0 * cols
        // 经度回绕：日界线两侧列号按列数取模，负列号同样回绕到东端。
        val x = (((floor(rawX).toInt() % cols) + cols) % cols)

        val rows = cols
        val rawY = (90.0 - latClamped) / 180.0 * rows
        val y = floor(rawY).toInt().coerceIn(0, rows - 1)

        return TileContractResult.Resolved(GlobeTileCoord(z, x, y))
    }

    /** 瓦片坐标 → 地理边界（度）；层级 / 行列越界走 [TileContractResult.OutOfRange]。 */
    fun tileBounds(coord: GlobeTileCoord): TileContractResult<GlobeTileBounds> {
        zoomOutOfRange(coord.z)?.let { return it }
        val cols = 1 shl coord.z

        if (coord.x < 0 || coord.x >= cols) {
            return TileContractResult.OutOfRange(
                dimension = "tileX",
                requested = coord.x.toDouble(),
                bounds = "[0, ${cols - 1}]",
            )
        }
        if (coord.y < 0 || coord.y >= cols) {
            return TileContractResult.OutOfRange(
                dimension = "tileY",
                requested = coord.y.toDouble(),
                bounds = "[0, ${cols - 1}]",
            )
        }

        val tileW = 360.0 / cols
        val tileH = 180.0 / cols
        val west = coord.x * tileW - 180.0
        val east = west + tileW
        val north = 90.0 - coord.y * tileH
        val south = north - tileH
        return TileContractResult.Resolved(GlobeTileBounds(west, east, north, south))
    }

    // ─────────────────────────── 经纬度 ↔ 画布像素 ───────────────────────────

    /**
     * 经纬度 → 层级画布全局像素。
     * @param tilePx 单瓦片边长 px；非正走 [TileContractResult.OutOfRange]（除零分支），不静默换默认值。
     */
    fun geoToPixel(
        lat: Double,
        lng: Double,
        z: Int,
        tilePx: Int = DEFAULT_TILE_PX,
    ): TileContractResult<GlobeTilePixel> {
        zoomOutOfRange(z)?.let { return it }
        val cols = 1 shl z

        if (tilePx <= 0) {
            return TileContractResult.OutOfRange(
                dimension = "tilePx",
                requested = tilePx.toDouble(),
                bounds = "正整数（>0）",
            )
        }
        if (!lat.isFinite() || !lng.isFinite()) {
            return TileContractResult.InsufficientData(REASON_NONFINITE_COORD)
        }
        val latClamped = GlobeProjection.clampLat(lat)
        if (abs(latClamped) >= POLAR_DEGENERATE_LAT) {
            return TileContractResult.InsufficientData(REASON_POLAR_DEGENERATE)
        }

        val lngWrapped = GlobeProjection.wrapLng(lng)
        val canvas = cols * tilePx
        val px = (lngWrapped + 180.0) / 360.0 * canvas
        val py = (90.0 - latClamped) / 180.0 * canvas
        return TileContractResult.Resolved(GlobeTilePixel(px, py, z, tilePx))
    }

    /**
     * 画布全局像素 → 经纬度（[geoToPixel] 的逆映射）；画布外像素、非有限值、极区退化各走失败分支。
     */
    fun pixelToGeo(
        px: Double,
        py: Double,
        z: Int,
        tilePx: Int = DEFAULT_TILE_PX,
    ): TileContractResult<Pair<Double, Double>> {
        zoomOutOfRange(z)?.let { return it }
        val cols = 1 shl z

        if (tilePx <= 0) {
            return TileContractResult.OutOfRange(
                dimension = "tilePx",
                requested = tilePx.toDouble(),
                bounds = "正整数（>0）",
            )
        }
        if (!px.isFinite() || !py.isFinite()) {
            return TileContractResult.InsufficientData(REASON_NONFINITE_COORD)
        }

        val canvas = cols * tilePx
        if (px < 0.0 || px > canvas) {
            return TileContractResult.OutOfRange(
                dimension = "pixelX",
                requested = px,
                bounds = "[0, $canvas]",
            )
        }
        if (py < 0.0 || py > canvas) {
            return TileContractResult.OutOfRange(
                dimension = "pixelY",
                requested = py,
                bounds = "[0, $canvas]",
            )
        }

        val lng = GlobeProjection.wrapLng(px / canvas * 360.0 - 180.0)
        val lat = GlobeProjection.clampLat(90.0 - py / canvas * 180.0)
        if (abs(lat) >= POLAR_DEGENERATE_LAT) {
            return TileContractResult.InsufficientData(REASON_POLAR_DEGENERATE)
        }
        return TileContractResult.Resolved(lat to lng)
    }

    /** 画布全局像素 → 瓦片坐标；先验画布范围，再按瓦片边长切行列。 */
    fun pixelToTile(
        px: Double,
        py: Double,
        z: Int,
        tilePx: Int = DEFAULT_TILE_PX,
    ): TileContractResult<GlobeTileCoord> {
        return when (val geo = pixelToGeo(px, py, z, tilePx)) {
            is TileContractResult.Resolved -> tileAt(geo.value.first, geo.value.second, z)
            is TileContractResult.OutOfRange -> geo
            is TileContractResult.MissingTile -> geo
            is TileContractResult.InsufficientData -> geo
        }
    }

    // ─────────────────────────── 数据源查找 / 邻接 ───────────────────────────

    /**
     * 按坐标查瓦片是否已在数据源中；坐标本身越界走 [OutOfRange]，合法但未收录走 [MissingTile]。
     * @param present 当前层级已收录的瓦片坐标集合（不可变快照，由调用方装入）
     */
    fun lookup(
        coord: GlobeTileCoord,
        present: Set<GlobeTileCoord>,
    ): TileContractResult<GlobeTileCoord> {
        return when (val bounds = tileBounds(coord)) {
            is TileContractResult.Resolved ->
                if (coord in present) {
                    TileContractResult.Resolved(coord)
                } else {
                    TileContractResult.MissingTile(coord)
                }
            is TileContractResult.OutOfRange -> bounds
            is TileContractResult.MissingTile -> bounds
            is TileContractResult.InsufficientData -> bounds
        }
    }

    /**
     * 枚举八邻接瓦片；列向跨 ±180° 经线自动回绕，行向越界（极区方向）记为 [GlobeNeighborEntry.Absent]。
     * 返回顺序固定为 [GlobeNeighborDir] 枚举序；非法坐标整体走 [TileContractResult.OutOfRange]。
     */
    fun neighbors(coord: GlobeTileCoord): TileContractResult<List<GlobeNeighborEntry>> {
        val bounds = tileBounds(coord)
        if (bounds !is TileContractResult.Resolved) {
            return when (bounds) {
                is TileContractResult.OutOfRange -> bounds
                is TileContractResult.MissingTile -> bounds
                is TileContractResult.InsufficientData -> bounds
                else -> TileContractResult.InsufficientData("瓦片边界查询返回未知分支")
            }
        }
        val cols = 1 shl coord.z

        val entries = GlobeNeighborDir.entries.map { dir ->
            val dx = dir.dx()
            val dy = dir.dy()
            val nx = (((coord.x + dx) % cols) + cols) % cols
            val ny = coord.y + dy
            val neighbor = GlobeTileCoord(coord.z, nx, ny)
            if (ny < 0 || ny >= cols) {
                GlobeNeighborEntry.Absent(dir, neighbor, REASON_ROW_OUT_OF_BAND)
            } else {
                GlobeNeighborEntry.Present(dir, neighbor)
            }
        }
        return TileContractResult.Resolved(entries)
    }

    /**
     * 两片瓦片是否共边（四邻接，含日界线东西两侧的横向回邻）；对角不算共边，非法坐标返回 false。
     * 供拼缝判定先做几何前置筛选：不共边的两片不进缝差比较。
     */
    fun isAdjacent(a: GlobeTileCoord, b: GlobeTileCoord): Boolean {
        if (a.z != b.z) return false
        val aBounds = tileBounds(a)
        val bBounds = tileBounds(b)
        if (aBounds !is TileContractResult.Resolved || bBounds !is TileContractResult.Resolved) return false
        val cols = 1 shl a.z

        val dx = when {
            // 日界线两侧：左列 0 与右列 cols-1 互为东西邻。
            a.x == 0 && b.x == cols - 1 -> -1
            a.x == cols - 1 && b.x == 0 -> 1
            else -> b.x - a.x
        }
        val dy = b.y - a.y
        // 共边：横纵位移恰有一项为 ±1，另一项为 0。
        return ((dx == 1 || dx == -1) && dy == 0) || (dx == 0 && (dy == 1 || dy == -1))
    }

    // ─────────────────────────── 拼缝容差 ───────────────────────────

    /**
     * 共边瓦片在理想网格上的理论缝差：共边为 0.0；不共边返回 [InsufficientData]，
     * 避免把两片无关瓦片的像素差误当拼缝问题。实测缝差由上层采样后交 [seamCheck] 判定。
     */
    fun seamBetween(a: GlobeTileCoord, b: GlobeTileCoord): TileContractResult<Double> =
        if (isAdjacent(a, b)) TileContractResult.Resolved(0.0)
        else TileContractResult.InsufficientData(REASON_NOT_ADJACENT)

    /**
     * 拼缝容差判定：实测缝差绝对值 ≤ [tolerancePx] 判对齐（matched=true），否则判脱缝。
     * @param measuredGapPx 实测共享边错位 px（带符号；判定取绝对值）
     * @param tolerancePx 容差带宽；非正 / 非有限走 [TileContractResult.OutOfRange]
     */
    fun seamCheck(
        measuredGapPx: Double,
        tolerancePx: Double = SEAM_TOLERANCE_PX,
    ): TileContractResult<GlobeSeamCheck> {
        if (!measuredGapPx.isFinite()) {
            return TileContractResult.InsufficientData(REASON_NONFINITE_COORD)
        }
        if (!tolerancePx.isFinite() || tolerancePx <= 0.0) {
            return TileContractResult.OutOfRange(
                dimension = "tolerancePx",
                requested = tolerancePx,
                bounds = "正数（>0），默认 $SEAM_TOLERANCE_PX",
            )
        }
        val matched = abs(measuredGapPx) <= tolerancePx
        return TileContractResult.Resolved(GlobeSeamCheck(matched, measuredGapPx, tolerancePx))
    }

    // ─────────────────────────── 内部辅助 ───────────────────────────

    /** 邻接方向列向 / 行向位移：x 东向 +1，y 南向 +1。 */
    private fun GlobeNeighborDir.dx(): Int = when (this) {
        GlobeNeighborDir.N, GlobeNeighborDir.S -> 0
        GlobeNeighborDir.NE, GlobeNeighborDir.E, GlobeNeighborDir.SE -> 1
        GlobeNeighborDir.NW, GlobeNeighborDir.W, GlobeNeighborDir.SW -> -1
    }

    private fun GlobeNeighborDir.dy(): Int = when (this) {
        GlobeNeighborDir.E, GlobeNeighborDir.W -> 0
        GlobeNeighborDir.NE, GlobeNeighborDir.N, GlobeNeighborDir.NW -> -1
        GlobeNeighborDir.SE, GlobeNeighborDir.S, GlobeNeighborDir.SW -> 1
    }
}
