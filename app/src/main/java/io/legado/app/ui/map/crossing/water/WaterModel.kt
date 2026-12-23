package io.legado.app.ui.map.crossing.water

/**
 * 水系叠层领域模型（crossing/water 包内纯 JVM 快照，不引 Compose / Android 资源）。
 *
 * 数据口径：几何 / 分期 / 置信度字段全部来自打包资产 `map/water/`（Natural Earth 50m / 10m，
 * Public Domain；古河道 / 古湖泽为文献推定折线）；壳层不造坐标、不补默认地名。
 */

/** 水系要素类别：今河 / 湖面 / 岸线 / 古河道 / 古湖泽 / 湖中线。 */
enum class WaterKind {
    /** 今存河道（rivers.js / z3-6 / z7+ 分级河网）。 */
    RIVER,

    /** 湖面多边形（lakes_poly.json / lake_polygon.tsv）。 */
    LAKE,

    /** 中国海岸线（coastline_cn.json）。 */
    COASTLINE,

    /** 历史河道（黄河汉 / 唐 / 清三期；rivers.js 内古河道条目同归此档）。 */
    ANCIENT_RIVER,

    /** 古湖泽（云梦泽汉 / 唐两期）。 */
    ANCIENT_LAKE,

    /** 湖中线（lakes.json，10m rivers lake centerlines 的湖体中线代理折线）。 */
    LAKE_CENTERLINE,
}

/** 经纬度点（度，纬北正南负、经东正西负；WGS-84）。 */
data class WaterLatLng(val lat: Double, val lng: Double)

/**
 * 古河道 / 古湖泽文献顶点：对应 geojson `vertices` 数组逐条（文献明载经行地点）。
 *
 * @param name 顶点地名（积石、龙门、孟津等）
 * @param srcNote 出处注记（文献原文 / 交叉合验说明）；无登记为空串
 * @param confidence 置信度 high / medium / low；无登记为 null
 */
data class WaterVertex(
    val name: String,
    val lat: Double,
    val lng: Double,
    val srcNote: String,
    val confidence: String?,
)

/**
 * 线状水系：河段 / 古河道 / 岸线 / 湖中线。
 *
 * @param rings 有序折线表；MultiLineString 展开为多条；单条 LineString 为单元素表
 * @param fromYear / toYear 分期起止年份（公元纪年，负值 = 公元前）；无分期锚点为 null
 * @param assetColor 资产登记色值（仅作溯源留存，上屏色走组件 token，不在渲染层解 hex）
 * @param scalerank Natural Earth 原始比例尺等级；无登记为 null
 * @param strahler 拓扑推级；未解析台账内条目留空，不补等级
 * @param degraded 几何 / 字段残缺已按兜底口径降级（不抛、不造半残面）
 * @param unresolved 命中 `water_unresolved.tsv` 未解析登记；按默认档绘制并降透明度，不宣称分级
 * @param defectNote 命中 `_defects.tsv` 缺陷条的可读说明；无登记为 null
 * @param majorTier `major_rivers.tsv` curated 档位：`core`=长度等数字已核干流；`branch`=几何收录待回填；
 *   null = 非 curated 重点水系。档位只取表内真实字段（名 / 英文名 / neTokens 命中、length_km 是否留空），不按长度数值猜级
 * @param sourceOrdinal 要素在本图层快照内的 0 基序号；缺陷册 `feature_index` 对齐用，无源序号为 -1
 * @param vertices 古河道文献顶点表；无登记为空表
 * @param gapAfter 缺环断点：顶点序号之后的那一段连线断开不绘；空集 = 全程相连
 */
data class WaterLine(
    val kind: WaterKind,
    val id: String,
    val name: String,
    val nameEn: String,
    val eraLabel: String,
    val fromYear: Int?,
    val toYear: Int?,
    val rings: List<List<WaterLatLng>>,
    val assetColor: String?,
    val scalerank: Int?,
    val strahler: String?,
    val confidence: String?,
    val degraded: Boolean,
    val unresolved: Boolean,
    val defectNote: String?,
    val source: String?,
    val majorTier: String? = null,
    val sourceOrdinal: Int = -1,
    val vertices: List<WaterVertex> = emptyList(),
    val gapAfter: Set<Int> = emptySet(),
)

/**
 * 面状水系：湖面 / 古湖泽。
 *
 * @param rings 外环在前、孔洞环在后；Polygon 外环单环，MultiPolygon 展开多外环
 * @param areaBand 面积量级（巨型 / 大型 / 中型 / 小型 / 微型）；无登记为 null
 * @param region 归属（cn / global）；无登记为 null
 * @param centerlineRef 湖中线引用（lake_polygon.tsv centerline_ref 列）；无登记为 null
 * @param vertices 古湖泽文献顶点表；无登记为空表
 */
data class WaterPoly(
    val kind: WaterKind,
    val id: String,
    val name: String,
    val nameEn: String,
    val rings: List<List<WaterLatLng>>,
    val areaBand: String?,
    val region: String?,
    val confidence: String?,
    /** 湖中线引用（lake_polygon.tsv centerline_ref 列）；无登记为 null。 */
    val centerlineRef: String?,
    val degraded: Boolean,
    val unresolved: Boolean,
    val source: String?,
    val vertices: List<WaterVertex> = emptyList(),
)

/**
 * 《水经注》词条（shuijingzhu.tsv）。
 *
 * @param matchId 命中对应水系记录的 id；未命中为 null——点不到不造假链路，交界面列入未接通项
 * @param lineRef 底本行号（底本 / line 列），溯源用
 */
data class ShuijingEntry(
    val river: String,
    val reach: String,
    val ancientName: String,
    val modernName: String,
    val note: String,
    val source: String,
    val confidence: String,
    val lineRef: String,
    val matchId: String?,
)

/**
 * 水系装配快照（恒非 null；异常归一为降级态，不向外抛穿透）。
 *
 * @param eraYear 接口年份（未传则回落共享纪年锚点）；无锚点为 null
 * @param eraLabel 朝代口径（ContextAnchor.eraOf → Chronology.dynastyOf）；无锚点为 null
 * @param eraGanzhi 干支纪年（Chronology.yearGanzhi）；无锚点为 null
 * @param warnings 降级留痕（残缺 / 退化段 / 未解析计数），供界面如实标注
 * @param missing 缺片清单（文件名）；缺片图层不造空画
 * @param degraded 任一图层走过兜底口径即 true
 */
data class WaterSnapshot(
    val rivers: List<WaterLine>,
    val lakePolys: List<WaterPoly>,
    val coastlines: List<WaterLine>,
    val ancientRivers: List<WaterLine>,
    val ancientLakes: List<WaterPoly>,
    val entries: List<ShuijingEntry>,
    val eraYear: Int?,
    val eraLabel: String?,
    val eraGanzhi: String?,
    val warnings: List<String>,
    val missing: List<String>,
    val degraded: Boolean,
    /** 湖中线折线（lakes.json）：湖体内部中线代理，与湖面多边形分层叠加。 */
    val lakeCenterlines: List<WaterLine> = emptyList(),
) {
    /** 五类几何全空 = 无任何可画水系；界面按缺数据兜底，不叠空层。 */
    val isEmpty: Boolean
        get() = rivers.isEmpty() && lakePolys.isEmpty() && coastlines.isEmpty() &&
            ancientRivers.isEmpty() && ancientLakes.isEmpty() && lakeCenterlines.isEmpty()
}
