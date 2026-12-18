package io.legado.app.core.world

/**
 * 渲染侧只读查询：由同一份 [WorldSnapshot] 派生渲染参数（MAP-STATE-01 消费者之一）。
 *
 * 为什么查询器只持快照引用：渲染、通行、知识卡、回放四类消费者全读同一状态；查询器
 * 不得各自缓存一份派生状态、不得直读资产源，否则同一帧内多路派生会互相漂移。所有取值
 * 都是对快照与预设的纯派生，getter 不写状态。
 *
 * 边界：本件只给渲染取数口径（季节 / 天气 / 时刻 / 雾曲线 / 地表与水面材质键 / 物象 token /
 * 天光强度 / 雾浓度系数）；不接 GL 管线、不持有纹理与着色器，装配层在 app 侧取数上屏。
 */
class RenderStateQuery(
    private val snapshot: WorldSnapshot,
) {
    /** 当前季节（透传快照，不另判）。 */
    val season: Season get() = snapshot.season

    /** 当前天气（透传快照，不另判）。 */
    val weather: Weather get() = snapshot.weather

    /** 当日时刻（0–24，已被服务侧收束到合法区间）。 */
    val timeOfDay: Double get() = snapshot.timeOfDay

    /** 缩放 LOD 档位。 */
    val zoomTier: Int get() = snapshot.zoomTier

    /** 雾起始距离（取自季节预设，不变量 fog_end > fog_start）。 */
    val fogStart: Double get() = snapshot.preset.fogStart

    /** 雾满距离。 */
    val fogEnd: Double get() = snapshot.preset.fogEnd

    /** 雾色 hex `#RRGGBB`。 */
    val fogColor: String get() = snapshot.preset.fogColor

    /** 该季物象素材 token 列表（只读副本口径）。 */
    val floraTokens: List<FloraToken> get() = snapshot.preset.floraTokens

    /** 陆地地表材质键：取自季节预设，不自行拼材质名。 */
    val groundMaterialKey: String get() = snapshot.preset.surfaceMaterial

    /**
     * 水面 / 冰面渲染状态：与通行规则共用同一 [SurfaceState.derive] 结果，
     * 渲染材质键从这里取，不另起一套结冰判定。
     */
    val waterSurface: SurfaceState get() = SurfaceState.derive(snapshot)

    /**
     * 天光强度（0–1）：按时刻分昼 / 晨昏 / 夜三档；纯派生，不读系统时钟。
     * 0 = 夜间，0.5 = 晨昏交界，1 = 白昼。
     */
    val daylight: Double
        get() = when (snapshot.timeOfDay) {
        in 6.0..18.0 -> 1.0
        in 5.0..6.0, in 18.0..19.0 -> 0.5
        else -> 0.0
    }

    /**
     * 雾浓度系数（相对基线 1.0）：阴天 / 雨 / 雪抬浓雾，晴为基线；
     * 天气联动口径，具体雾距仍由预设雾曲线决定，本系数只做天气级微调。
     */
    val fogDensity: Double
        get() = when (snapshot.weather) {
            Weather.CLEAR -> 1.0
            Weather.CLOUDY -> 1.15
            Weather.RAIN -> 1.30
            Weather.SNOW -> 1.25
        }
}
