package io.legado.app.ui.map.globe.relativity

/**
 * 相对论专题 · 展示层数据模型（纯 Kotlin，不引 Android / Compose 类型，普通 JVM 单测可直造）。
 *
 * 〔口径红线〕数值全部回源 `assets/topics/relativity/` 五件冻结 JSON：
 * 六星轨道 / 钟差读 `satellites.json`，四段标题 / 公式 / 示范值读 `derivation.json`，
 * 锚点半径 / 热区 / 推近系数读 `globe_anchor.json`，星下点轨迹 / 可见圈读 `ground_track.json`，
 * 晶振漂移隔离口径读 `observer_runtime.json`。展示层只做投影与动效，不另算一套相对论数。
 *
 * 〔不回填数据包〕本包只读取既有字段；R1 冻结字段一个不改，新增展示口径另起块。
 */

/** 轨道标称参数（回源 satellites.json `orbit` 块；缺考字段落兜底零值，不脑补）。 */
data class RelativityOrbit(
    /** 标称高度 km，回源 orbit.altitudeKm。 */
    val altitudeKm: Double,
    /** 标称速度 km/s，回源 orbit.speedKms。 */
    val speedKms: Double,
    /** 轨道周期 min，回源 orbit.periodMin。 */
    val periodMin: Double,
    /** 偏心率无量纲，回源 orbit.e。 */
    val e: Double,
    /** 轨道倾角 度，回源 orbit.i。 */
    val iDeg: Double,
    /** 根数历元 ISO 串，回源 orbit.epochISO；缺考 null。 */
    val epochISO: String?,
)

/** 钟差四分量（回源 satellites.json `clock` 块，单位 μs/日；展示层不做频差复算）。 */
data class RelativityClock(
    /** 狭义动钟变慢分量 refSrUsPerDay。 */
    val refSrUsPerDay: Double,
    /** 广义引力频移分量 refGrUsPerDay。 */
    val refGrUsPerDay: Double,
    /** 净日差 refNetUsPerDay。 */
    val refNetUsPerDay: Double,
    /** 偏心率周期起伏幅度 refEccTermUsPerDay，圆轨道为 0。 */
    val refEccTermUsPerDay: Double,
)

/** 星下点单点（回源 ground_track.json `subsats[]`；跨 ±180° 用 unwrapLng 连续经度）。 */
data class RelativityTrackPoint(
    /** 相对历元偏移秒 tOffsetSec。 */
    val tOffsetSec: Double,
    /** 纬度 度 lat。 */
    val lat: Double,
    /** 经度 度 lng（接缝处可能断线，画线取 unwrapLng）。 */
    val lng: Double,
    /** 解卷绕连续经度 unwrapLng。 */
    val unwrapLng: Double,
)

/** 地球仪锚点（回源 globe_anchor.json `satellites[]` 块；缺考落安全兜底）。 */
data class RelativityAnchor(
    /** 轨道半径（地球半径倍数）orbitRadiusInEarthRadii。 */
    val orbitRadiusInEarthRadii: Double,
    /** 最小点按半径 px minTapRadiusPx。 */
    val minTapRadiusPx: Int,
    /** 高亮环色 highlight.color；缺考 null，渲染层回暖金 token。 */
    val highlightColor: String?,
    /** 镜头推近系数 cameraPushIn.distanceFactor。 */
    val cameraPushInFactor: Double,
)

/** 一颗专题卫星的展示快照（3D 地球仪 / 2D 平面 / 天球三处视角共用同一份）。 */
data class RelativitySatellite(
    /** 主键 id，回源 satellites.json `id`。 */
    val id: String,
    /** 中文名 name。 */
    val name: String,
    /** 英文名 nameEn。 */
    val nameEn: String,
    val orbit: RelativityOrbit,
    val clock: RelativityClock,
    /** 置信度 confidence；缺考 null。 */
    val confidence: String?,
    /** 现役说明 lifecycle；缺考 null。 */
    val lifecycle: String?,
    /** 来源 source；缺考 null。 */
    val source: String?,
    val anchor: RelativityAnchor,
    /** 星下点轨迹 120 点；缺件空表，渲染层走兜底不空白。 */
    val subsats: List<RelativityTrackPoint>,
    /** 可见圈半径 km footprintRadiusKm；缺考 null。 */
    val footprintRadiusKm: Double?,
    /** 可见圈中心角 rad footprintCentralAngleRad；缺考 null。 */
    val footprintCentralAngleRad: Double?,
)

/** derivation.json 四段演化中的一段（示范星 GPS；逐星数值见 [RelativitySatellite.clock]）。 */
data class RelativityStage(
    /** 段序 1..4，回源 stages[].index。 */
    val index: Int,
    /** 段标题 title。 */
    val title: String,
    /** 段符号 symbol。 */
    val symbol: String,
    /** 公式口径 formula。 */
    val formula: String,
    /** 输出量名 output.name。 */
    val outputName: String,
    /** 输出单位 output.unit。 */
    val unit: String,
    /** GPS 示范值 valueUsPerDay（derivation 口径，不代表逐星读数）。 */
    val valueUsPerDay: Double,
    /** 解释 explain。 */
    val explain: String,
    /** 出处 source。 */
    val source: String,
    /** 段4 工厂频偏 gpsFactoryOffsetUsPerDay；其余段 null。 */
    val gpsFactoryOffsetUsPerDay: Double?,
    /** 段4 文献参考值 literatureReferenceUsPerDay；其余段 null。 */
    val literatureReferenceUsPerDay: Double?,
    /** 段4 与文献差 literatureDiffUsPerDay；其余段 null。 */
    val literatureDiffUsPerDay: Double?,
)

/** 晶振漂移与相对论效应的隔离口径（回源 observer_runtime.json `phoneClock` / `clock_separation`）。 */
data class RelativitySeparation(
    /** 典型晶振 ppm typical_ppm；缺考 null。 */
    val driftPpm: Double?,
    /** 典型日漂 秒/日 typical_drift_seconds_per_day；缺考 null。 */
    val driftSecondsPerDay: Double?,
    /** 晶振漂移说明 phoneDriftNote；缺考 null。 */
    val phoneDriftNote: String?,
    /** 分列记账规则 clock_separation.rule；缺考 null。 */
    val rule: String?,
)

/** 专题数据集：五件 JSON 装配后的不可变快照；缺件降级为空表 / 兜底值，不抛穿透。 */
data class RelativityDataset(
    val satellites: List<RelativitySatellite>,
    val stages: List<RelativityStage>,
    val separation: RelativitySeparation,
    /** 2D 投影口径 groundMode.projection；缺考 null。 */
    val groundModeProjection: String?,
) {
    /** 按 id 取卫星；未命中 null（调用方走兜底，不臆造）。 */
    fun satellite(id: String?): RelativitySatellite? =
        satellites.firstOrNull { it.id == id }

    /** 按段序取段口径；未命中 null。 */
    fun stage(index: Int): RelativityStage? =
        stages.firstOrNull { it.index == index }

    companion object {
        /** 全缺件兜底数据集：空表 + 零值隔离口径，保证展示层不空白、不崩。 */
        val EMPTY: RelativityDataset = RelativityDataset(
            satellites = emptyList(),
            stages = emptyList(),
            separation = RelativitySeparation(null, null, null, null),
            groundModeProjection = null,
        )
    }
}
