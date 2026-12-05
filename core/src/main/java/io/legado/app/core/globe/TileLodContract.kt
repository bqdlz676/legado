package io.legado.app.core.globe

import kotlin.math.abs
import kotlin.math.ceil

/**
 * 底图分级与瓦片裁切内核（纯 JVM 纯函数，零平台依赖，不联网、不读图片文件）。
 *
 * 归属理由：给定视口（中心经纬、缩放级别、视口宽高），算出需加载的瓦片编号集合、
 * 每瓦片 LOD 级别与加载优先级、跨级过渡混合权重、边缘一圈预取；缺瓦降用低一级父瓦片
 * 并标记降级，完全无瓦给占位几何。瓦片是否存在只由调用方传入的 [TileTable] 元数据
 * 决定，本文件不持有下载器、不读缓存、不采样纹理。
 *
 * 与同包两件的分工（边界互不越界）：
 *  - [TerrainMeshTiling]（W32）：高度场 → 地形三角网格几何，管的是「格点怎么切三角、
 *    顶点怎么压表」；本件不产三角、不碰高程。
 *  - [MapLabelPlacement]（W52）：地名标注的密度档位与避让落位，管的是「标点放哪、谁
 *    让谁」；本件不决定标注显隐，不读标注候选。
 *  - 本件只管「当前视口要哪几张瓦片、各算哪一级 LOD、先加载谁、缺了退哪一级」；
 *    解码、贴图上传、纹理缓存、离线预缓存策略一律归上层另单接线。
 *
 * 坐标约定（逐字对齐 [GlobeTileContract]）：z 级整球切为 2^z × 2^z 格，x 列东向
 * 递增、y 行南向递增，原点在左上角；经度 ∈ (-180, 180]，纬度 ∈ [-90, 90]。
 *
 * 边界口径（对齐写码期必读 §1.3：边界进类型，禁 `null` / 默认值兜底 / 静默降级）：
 *  - 缩放越界、视口宽高 / 瓦片边长非正、经纬越界或非有限、瓦片表为空、跨级权重非法
 *    → [TileLodResult.InsufficientData]，带可读原因；
 *  - 视口内部分瓦片缺失、由低一级父瓦片顶替 → [TileLodResult.Degraded]；
 *  - 瓦片表已装入但视口区域无任何可服务瓦片（含父级）→ [TileLodResult.Placeholder]，
 *    给占位几何而不是空白态；
 *  - 其余正常裁切 → [TileLodResult.Tiled]。全程不抛异常穿透、不返 `null`。
 */

/**
 * 视口请求快照（不可变；调用方按相机当前帧装入，本内核不改任何状态）。
 *
 * @param centerLat 视口中心纬度（度）；合法区间 [-90, 90]，越界走 INVALID_COORD 分支
 * @param centerLng 视口中心经度（度）；合法区间 (-180, 180]，越界走 INVALID_COORD 分支
 * @param zoom 请求缩放级别；合法区间 [GlobeTileContract.MIN_ZOOM, GlobeTileContract.MAX_ZOOM]
 * @param widthPx 视口宽 px；≤0 走 INVALID_VIEWPORT_SIZE 分支（除零 / 退化窗口无定义）
 * @param heightPx 视口高 px；≤0 同上
 * @param tilePx 单瓦片边长 px；≤0 同上，默认 [GlobeTileContract.DEFAULT_TILE_PX]
 */
data class ViewportSpec(
    val centerLat: Double,
    val centerLng: Double,
    val zoom: Int,
    val widthPx: Int,
    val heightPx: Int,
    val tilePx: Int = GlobeTileContract.DEFAULT_TILE_PX,
)

/**
 * 瓦片可用性元数据表（由调用方装入快照；本内核只做成员查询，不联网、不反查磁盘）。
 *
 * 为什么用不可变集合而不是下载端口：「瓦片是否就绪」属上层缓存 / 下载状态，端口注入后
 * B 段可换任意数据源实现，本内核不绑查询口径。
 */
data class TileTable(val available: Set<GlobeTileCoord>) {

    /** 某坐标在本层级瓦片表中是否已就绪；越界坐标自然不在表内，返回 false。 */
    fun has(coord: GlobeTileCoord): Boolean = coord in available

    /** 表为空（上层尚未装入任何瓦片元数据）；与「表已装但区域未覆盖」区分两个分支。 */
    val isEmpty: Boolean get() = available.isEmpty()
}

/**
 * 跨级过渡混合权重（当前级 ↔ 粗父级 morph 帧上的分摊比）。
 *
 * @param current 当前（目标）层级权重；∈ [0, 1]
 * @param coarse 粗父级权重；∈ [0, 1]
 * @param valid 两者均有限、落在 [0,1]、且和在 [WEIGHT_EPS] 容差内为 1；非法走
 *   INVALID_BLEND_WEIGHT 分支，不静默归一化
 */
data class BlendWeights(val current: Double, val coarse: Double) {

    /** 权重合法性：有限性 + 区间 + 和为一；容差集中在 [TileLodContract.WEIGHT_EPS]。 */
    fun valid(): Boolean = current.isFinite() && coarse.isFinite() &&
        current >= 0.0 && current <= 1.0 &&
        coarse >= 0.0 && coarse <= 1.0 &&
        abs(current + coarse - 1.0) <= TileLodContract.WEIGHT_EPS

    companion object {
        /** 纯当前级：无过渡帧时的单位权重。 */
        val SolidCurrent: BlendWeights = BlendWeights(current = 1.0, coarse = 0.0)

        /** 纯粗父级：降级顶替瓦片使用的单位权重。 */
        val SolidCoarse: BlendWeights = BlendWeights(current = 0.0, coarse = 1.0)
    }
}

/**
 * 单张已规划瓦片快照（不可变；排序与加载优先级由本内核一次性算出，上层只按序取用）。
 *
 * @param coord 本瓦片实际取用的坐标；降级顶替时指向父级坐标，原始缺失坐标见 Degraded.missing
 * @param lod 本瓦片实际层级（= coord.z）；与请求级别不一致即降级顶替
 * @param priority 加载优先级序号：0 为视口中心，向外按曼哈顿距离递增；预取环排在可见集之后
 * @param prefetch true = 边缘预取环瓦片（视口外一圈），false = 视口可见集
 * @param degraded true = 目标层级缺瓦，由低一级父瓦片顶替；false = 目标层级原样就绪
 * @param parentCoord 降级顶替所用的父级坐标；原样就绪时为 null
 * @param blend 跨级过渡混合权重；降级顶替瓦片恒为 [BlendWeights.SolidCoarse]
 */
data class PlannedTile(
    val coord: GlobeTileCoord,
    val lod: Int,
    val priority: Int,
    val prefetch: Boolean,
    val degraded: Boolean,
    val parentCoord: GlobeTileCoord?,
    val blend: BlendWeights,
)

/**
 * 占位几何快照（表已装入但视口区域无任何可服务瓦片时给出）。
 *
 * @param centerLat 视口中心纬度（回显，供上层画占位框定位）
 * @param centerLng 视口中心经度（回显）
 * @param west 占位框西界（度，估算）
 * @param east 占位框东界（度，估算）
 * @param north 占位框北界（度，估算）
 * @param south 占位框南界（度，估算）
 * @param approxCols 占位框横向估算瓦片格数（供上层决定占位细分）
 */
data class PlaceholderTile(
    val centerLat: Double,
    val centerLng: Double,
    val west: Double,
    val east: Double,
    val north: Double,
    val south: Double,
    val approxCols: Int,
)

/** 拒入原因枚举：输入 / 配置不足，未产出有效裁切；reason 说明拒入分支。 */
enum class TileInsufficientReason {
    /** 请求缩放级别在硬边界 [GlobeTileContract.MIN_ZOOM, GlobeTileContract.MAX_ZOOM] 之外。 */
    ZOOM_OUT_OF_RANGE,

    /** 视口宽 / 高 / 瓦片边长 ≤0：退化窗口，格数与跨度口径无定义。 */
    INVALID_VIEWPORT_SIZE,

    /** 经纬非有限（NaN / 无穷）或落在合法区间之外。 */
    INVALID_COORD,

    /** 瓦片表为空：上层尚未装入任何元数据，与「区域未覆盖」分开处理。 */
    EMPTY_TILE_TABLE,

    /** 跨级权重非有限、越出 [0,1] 或和不为一（超 [TileLodContract.WEIGHT_EPS] 容差）。 */
    INVALID_BLEND_WEIGHT,

    /** 中心落入极区退化带（|lat|≥85°），等距圆柱切片纵横比失真，不参与拼接。 */
    POLAR_DEGENERATE,
}

/** 降级原因枚举：部分产物仍可用，reason 说明降级由哪一类缺瓦触发。 */
enum class TileDegradedReason {
    /** 视口内部分目标层级缺瓦，已由低一级父瓦片顶替；缺失清单见 Degraded.missing。 */
    PARTIAL_MISSING_SERVED_BY_PARENT,
}

/** 占位原因枚举：表已装入但视口区域（含父级）无可服务瓦片。 */
enum class TilePlaceholderReason {
    /** 视口目标层级与其父级均无就绪瓦片，区域未覆盖，给占位几何。 */
    REGION_UNCOVERED,
}

/**
 * 分级裁切统一结果（sealed 四态；恒非 null，四态之外不抛异常、不返 `null`）。
 */
sealed interface TileLodResult {

    /**
     * 正常裁切：可见集全部在目标层级就绪，无降级顶替。
     * @param tiles 按 [PlannedTile.priority] 升序的规划瓦片清单（含边缘预取环）
     * @param effectiveZoom 本帧有效缩放级别（= 请求级别）
     */
    data class Tiled(
        val tiles: List<PlannedTile>,
        val effectiveZoom: Int,
    ) : TileLodResult

    /**
     * 降级分支：部分目标层级缺瓦，由父级顶替；[missing] 为未能在目标层级就绪的原始坐标。
     * @param tiles 规划瓦片清单（含降级顶替条目，degraded=true），按优先级升序
     * @param missing 目标层级缺失、且已被父级顶替或仍无服务的原始瓦片坐标
     * @param reason 降级触发类别
     */
    data class Degraded(
        val tiles: List<PlannedTile>,
        val missing: List<GlobeTileCoord>,
        val reason: TileDegradedReason,
    ) : TileLodResult

    /**
     * 占位分支：表已装入但视口区域无可服务瓦片；[tiles] 为估算占位几何，不冒充底图。
     */
    data class Placeholder(
        val tiles: List<PlaceholderTile>,
        val reason: TilePlaceholderReason,
    ) : TileLodResult

    /** 输入 / 配置不足：未产出有效裁切；[reason] 为拒入分支。 */
    data class InsufficientData(val reason: TileInsufficientReason) : TileLodResult
}

/**
 * 底图分级与裁切内核；公开入口 [plan]，内部纯函数逐分支收口，可被纯 JVM 直接单测。
 */
object TileLodContract {

    /**
     * 跨级权重和容差：|current + coarse - 1| ≤ 此值判和为一。依据：浮点 morph 帧末位
     * 抖动不超过 1e-6；再宽会把「两段权重都少给」混进合法态。容差集中在此，不散落魔法数。
     */
    const val WEIGHT_EPS: Double = 1e-6

    /** 边缘预取环宽度（瓦片格）：视口可见窗口向外扩一圈，供滑动帧提前加载。 */
    const val PREFETCH_RING: Int = 1

    /**
     * 主入口：视口 + 瓦片表 + 过渡权重 → 分级裁切快照。
     *
     * @param viewport 视口请求快照；坐标 / 尺寸合法性逐分支校验
     * @param table 已就绪瓦片元数据表（调用方装入；空表走 EMPTY_TILE_TABLE）
     * @param transition 当前级 ↔ 粗父级混合权重；非法走 INVALID_BLEND_WEIGHT
     */
    fun plan(
        viewport: ViewportSpec,
        table: TileTable,
        transition: BlendWeights = BlendWeights.SolidCurrent,
    ): TileLodResult {
        // ① 缩放硬边界：低于根层级或超 18 级属非法请求，入口即拒，不静默夹取。
        if (viewport.zoom < GlobeTileContract.MIN_ZOOM || viewport.zoom > GlobeTileContract.MAX_ZOOM) {
            return TileLodResult.InsufficientData(TileInsufficientReason.ZOOM_OUT_OF_RANGE)
        }

        // ② 视口尺寸闸：宽 / 高 / 边长任一 ≤0，跨度格数与除零口径无定义，显式拒绝。
        if (viewport.widthPx <= 0 || viewport.heightPx <= 0 || viewport.tilePx <= 0) {
            return TileLodResult.InsufficientData(TileInsufficientReason.INVALID_VIEWPORT_SIZE)
        }

        // ③ 经纬闸：非有限或越界直接拒入；不在内核里静默回绕 / 夹取后假装合法。
        if (!viewport.centerLat.isFinite() || !viewport.centerLng.isFinite()) {
            return TileLodResult.InsufficientData(TileInsufficientReason.INVALID_COORD)
        }
        if (viewport.centerLat < -90.0 || viewport.centerLat > 90.0 ||
            viewport.centerLng <= -180.0 || viewport.centerLng > 180.0
        ) {
            return TileLodResult.InsufficientData(TileInsufficientReason.INVALID_COORD)
        }

        // ④ 瓦片表空：上层还没装入任何元数据，与「区域未覆盖」分开，不造空清单兜底。
        if (table.isEmpty) {
            return TileLodResult.InsufficientData(TileInsufficientReason.EMPTY_TILE_TABLE)
        }

        // ⑤ 权重闸：有限性 + 区间 + 和为一；非法不静默归一化到单位权重。
        if (!transition.valid()) {
            return TileLodResult.InsufficientData(TileInsufficientReason.INVALID_BLEND_WEIGHT)
        }

        // ⑥ 中心瓦片解析：极区退化 / 坐标退化交由坐标契约判，映射到本内核拒入分支。
        val centerResolved = GlobeTileContract.tileAt(
            lat = viewport.centerLat,
            lng = viewport.centerLng,
            z = viewport.zoom,
        )
        val center = when (centerResolved) {
            is TileContractResult.Resolved -> centerResolved.value
            is TileContractResult.InsufficientData ->
                return TileLodResult.InsufficientData(TileInsufficientReason.POLAR_DEGENERATE)
            else -> return TileLodResult.InsufficientData(TileInsufficientReason.INVALID_COORD)
        }

        return planWindow(viewport, table, transition, center)
    }

    /**
     * 内部纯核心：中心瓦片已定，展开可见窗口 + 预取环，逐格查表、定降级、排优先级。
     * @param center 中心瓦片坐标（已通过坐标契约解析）
     */
    private fun planWindow(
        viewport: ViewportSpec,
        table: TileTable,
        transition: BlendWeights,
        center: GlobeTileCoord,
    ): TileLodResult {
        val cols = 1 shl viewport.zoom

        // 视口跨度（瓦片格）：宽高按瓦片边长向上取整；不足一格按一格计，避免窄视口漏裁。
        val spanX = ceil(viewport.widthPx.toDouble() / viewport.tilePx).toInt().coerceAtLeast(1)
        val spanY = ceil(viewport.heightPx.toDouble() / viewport.tilePx).toInt().coerceAtLeast(1)

        // 可见窗口：以中心格为基准向两侧铺开；半跨度向下取整，余量落在东侧 / 南侧。
        val halfX = spanX / 2
        val halfY = spanY / 2
        val visibleRange = TileRange(
            xStart = center.x - halfX,
            xEndExclusive = center.x - halfX + spanX,
            yStart = center.y - halfY,
            yEndExclusive = center.y - halfY + spanY,
        )
        val prefetchRange = visibleRange.expand(PREFETCH_RING)

        val visibleEntries = ArrayList<PlannedTile>()
        val prefetchEntries = ArrayList<PlannedTile>()
        val missing = ArrayList<GlobeTileCoord>()

        // ⑦ 逐格查表：可见集就绪 / 父级顶替入条目，父级也缺记进 missing；预取环只收
        //    可服务条目，预取缺瓦不阻断本帧状态判定。
        for (coord in enumerate(prefetchRange, cols, center)) {
            val inVisible = visibleRange.contains(coord.x, coord.y)
            val served = serve(coord, table, transition, prefetch = !inVisible)
            // 目标层级缺瓦（即便由父级顶替）也要记入 missing，供降级清单回显缺口；
            // 预取格缺瓦不阻断本帧状态判定，不进 missing。
            if (inVisible && !table.has(coord)) {
                missing += coord
            }
            when {
                served != null && inVisible -> visibleEntries += served
                served != null -> prefetchEntries += served
            }
        }

        // ⑧ 出口分流：可见集一张可服务瓦片都没有 → 占位几何；有缺瓦但部分可服务 → 降级；
        //    全部就绪 → Tiled。
        if (visibleEntries.isEmpty()) {
            return TileLodResult.Placeholder(
                tiles = listOf(buildPlaceholder(viewport, spanX, spanY)),
                reason = TilePlaceholderReason.REGION_UNCOVERED,
            )
        }

        // 父级顶替去重：相邻缺瓦子格、可见格与预取格可能同退一个父格；按 coord 全局去重，
        // 可见条目优先占位；缺失记录仍逐条保留（missing 描述子格缺口，不随条目合并）。
        val dedup = LinkedHashMap<GlobeTileCoord, PlannedTile>()
        (visibleEntries + prefetchEntries).forEach { dedup.putIfAbsent(it.coord, it) }
        val distinctVisible = dedup.values.filter { !it.prefetch }
        val distinctPrefetch = dedup.values.filter { it.prefetch }
        val orderedVisible = rank(distinctVisible, center)
        val orderedPrefetch = rank(distinctPrefetch, center)
        // 优先级序号在全表（可见集 + 预取环）上连续重排：可见集先占 0 起序号，预取环接续。
        val allTiles = (orderedVisible + orderedPrefetch)
            .mapIndexed { index, entry -> entry.copy(priority = index) }

        return if (missing.isEmpty()) {
            TileLodResult.Tiled(tiles = allTiles, effectiveZoom = viewport.zoom)
        } else {
            TileLodResult.Degraded(
                tiles = allTiles,
                missing = missing.toList(),
                reason = TileDegradedReason.PARTIAL_MISSING_SERVED_BY_PARENT,
            )
        }
    }

    /**
     * 单格服务决策：目标层级就绪 → 原样条目；缺瓦且 z>0 时试父级顶替；父级也缺 → null。
     *
     * @param prefetch 该格是否属于预取环（回显到条目标记）
     */
    private fun serve(
        coord: GlobeTileCoord,
        table: TileTable,
        transition: BlendWeights,
        prefetch: Boolean,
    ): PlannedTile? {
        if (table.has(coord)) {
            return PlannedTile(
                coord = coord,
                lod = coord.z,
                priority = 0,
                prefetch = prefetch,
                degraded = false,
                parentCoord = null,
                blend = transition,
            )
        }
        val parent = parentOf(coord) ?: return null
        if (table.has(parent)) {
            return PlannedTile(
                coord = parent,
                lod = parent.z,
                priority = 0,
                prefetch = prefetch,
                degraded = true,
                parentCoord = parent,
                blend = BlendWeights.SolidCoarse,
            )
        }
        return null
    }

    /** 父级坐标：z>0 时行列整数右移一格（四叉树父节点，x/2、y/2 四子并一父）；z=0 无根可退返 null。 */
    private fun parentOf(coord: GlobeTileCoord): GlobeTileCoord? {
        if (coord.z <= GlobeTileContract.MIN_ZOOM) return null
        return GlobeTileCoord(z = coord.z - 1, x = coord.x / 2, y = coord.y / 2)
    }

    /**
     * 优先级排序：先按到中心的曼哈顿距离升序，同距离按 x、y 字典序确定性破平；
     * 排序后重写 priority 序号（0 起），全程无随机数，同输入两次跑出逐位相同顺序。
     */
    private fun rank(entries: List<PlannedTile>, center: GlobeTileCoord): List<PlannedTile> {
        val sorted = entries.sortedWith(
            compareBy<PlannedTile> {
                abs(it.coord.x - center.x) + abs(it.coord.y - center.y)
            }.thenBy { it.coord.x }
                .thenBy { it.coord.y },
        )
        return sorted.mapIndexed { index, entry -> entry.copy(priority = index) }
    }

    /** 占位几何：按视口跨度在中心经纬四周估算经向 / 纬向框，供上层画占位底框。 */
    private fun buildPlaceholder(viewport: ViewportSpec, spanX: Int, spanY: Int): PlaceholderTile {
        val cols = 1 shl viewport.zoom
        val tileLng = 360.0 / cols
        val tileLat = 180.0 / cols
        val halfLng = spanX * tileLng / 2.0
        val halfLat = spanY * tileLat / 2.0
        return PlaceholderTile(
            centerLat = viewport.centerLat,
            centerLng = viewport.centerLng,
            west = viewport.centerLng - halfLng,
            east = viewport.centerLng + halfLng,
            north = viewport.centerLat + halfLat,
            south = viewport.centerLat - halfLat,
            approxCols = spanX,
        )
    }

    /** 半开行列窗口；x 列东向、y 行南向。 */
    private data class TileRange(
        val xStart: Int,
        val xEndExclusive: Int,
        val yStart: Int,
        val yEndExclusive: Int,
    ) {
        /** 四边各扩 [ring] 格（预取环）；越界由枚举器按回绕 / 行向剔除处理。 */
        fun expand(ring: Int): TileRange = TileRange(
            xStart = xStart - ring,
            xEndExclusive = xEndExclusive + ring,
            yStart = yStart - ring,
            yEndExclusive = yEndExclusive + ring,
        )

        fun contains(x: Int, y: Int): Boolean =
            x in xStart until xEndExclusive && y in yStart until yEndExclusive
    }

    /** 枚举窗口内全部瓦片坐标：列向跨 ±180° 经线取模回绕；行向越界直接跳过，不凭空补瓦片；顺序固定供确定性排序收口。 */
    private fun enumerate(range: TileRange, cols: Int, center: GlobeTileCoord): List<GlobeTileCoord> {
        val out = ArrayList<GlobeTileCoord>()
        for (y in range.yStart until range.yEndExclusive) {
            if (y < 0 || y >= cols) continue
            for (x in range.xStart until range.xEndExclusive) {
                val wrappedX = (((x % cols) + cols) % cols)
                out += GlobeTileCoord(center.z, wrappedX, y)
            }
        }
        return out
    }
}
