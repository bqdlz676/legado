package io.legado.app.ui.map.sandbox

/**
 * 落文 · 3D 沙盘规格常数收口（切片-06「3D 沙盘 · 氛围渲染」「3D 地图交互」）。
 *
 * 为什么单独收口：切片-06 给了一批硬上限（势力多边形 / 光柱 / 粒子 / 河流 / draw call）
 * 与交互数值（倾角、缩放距离、呼吸周期、信息卡时长），散落到渲染层必然出现「同一上限
 * 两套数字」。本文件只放从切片逐字对齐的数值，纯 Kotlin 无 Android 依赖，JVM 单测可直接引用。
 *
 * 单位口径：地形世界单位（光柱高度 / 雾气距离 / 相机距离）；dp / sp 留给 Compose 壳层换算。
 */
object SandboxConfig {

    // ─────────────────────────── 性能硬上限（切片-06 性能硬上限表）───────────────────────────

    /** 势力多边形同时渲染上限：≤12 个。 */
    const val MAX_POWER_SECTORS: Int = 12

    /** 都城光柱同时竖立上限：≤8 根，其余降级为地面亮点。 */
    const val MAX_CAPITAL_PILLARS: Int = 8

    /** 单根光柱金粉粒子下限（每柱 8-12 粒）。 */
    const val PILLAR_PARTICLES_MIN: Int = 8

    /** 单根光柱金粉粒子上限（每柱 8-12 粒）。 */
    const val PILLAR_PARTICLES_MAX: Int = 12

    /** 光柱粒子总数上限：12 粒 × 8 柱 = 96 粒。 */
    const val MAX_PILLAR_PARTICLES: Int = 96

    /** 河流管同时可见上限：≤8 条。 */
    const val MAX_RIVERS: Int = 8

    /** 城池标签：全部合并进 1 张 atlas 纹理，一次 draw call。 */
    const val LABEL_ATLAS_COUNT: Int = 1

    /** 整场景 draw call 上限：≤20。 */
    const val MAX_DRAW_CALLS: Int = 20

    // ─────────────────────────── 三级城池（切片-06 §二 古城池）───────────────────────────

    /** 都城光柱高度：12 单位。 */
    const val CAPITAL_PILLAR_HEIGHT: Double = 12.0

    /** 郡邑光柱高度：6 单位。 */
    const val COUNTY_PILLAR_HEIGHT: Double = 6.0

    /** 关隘 / 渡口不打柱，只画地面脉冲圆点。 */
    const val PASS_PILLAR_HEIGHT: Double = 0.0

    /** 光柱底部在地表上方浮起的高度：1 单位，不陷进地形。 */
    const val PILLAR_BASE_LIFT: Double = 1.0

    /** 关隘 / 渡口暖金脉冲呼吸周期：1200ms。 */
    const val PASS_PULSE_MS: Long = 1200L

    /** 城池标签字号：8sp（竖排小字，墨色 serif）。 */
    const val LABEL_TEXT_SP: Int = 8

    // ─────────────────────────── 势力色块（切片-06 §一 势力范围）───────────────────────────

    /** 己方势力填充不透明度：0.12。 */
    const val OWN_FILL_ALPHA: Float = 0.12f

    /** 敌方势力填充不透明度：0.10。 */
    const val ENEMY_FILL_ALPHA: Float = 0.10f

    /** 盟友势力填充不透明度：0.08。 */
    const val ALLY_FILL_ALPHA: Float = 0.08f

    /** 中立区域：无填充，只画边界。 */
    const val NEUTRAL_FILL_ALPHA: Float = 0f

    /** 势力边界虚线线宽：1px。 */
    const val POWER_BOUNDARY_WIDTH_PX: Int = 1

    /** 势力交界处渐变流动帧率：2fps（shader 慢速流动，不抢主循环）。 */
    const val BORDER_BLEND_FPS: Int = 2

    // ─────────────────────────── 河流（切片-06 §三 河流）───────────────────────────

    /** 河面反光带流动帧率：2fps。 */
    const val RIVER_FLOW_FPS: Int = 2

    /** 河道 Catmull-Rom 样条每段采样点数（渲染管带用，纯几何可测）。 */
    const val RIVER_SAMPLES_PER_SEGMENT: Int = 12

    /** 贴地高度 → 屏幕垂直抬升换算（像素 / 世界单位）；与回放域贴地抬升同一口径。 */
    const val GROUND_LIFT_PX_PER_UNIT: Float = 0.5f

    // ─────────────────────────── 叠加效果（切片-06 §四 叠加效果）───────────────────────────

    /** 行军尾迹粒子数：8-12 粒渐隐。 */
    const val TRAIL_PARTICLES_MIN: Int = 8
    const val TRAIL_PARTICLES_MAX: Int = 12

    /** 雾气从地形边缘开始的距离：260 单位，制造远景朦胧。 */
    const val FOG_START_UNITS: Double = 260.0

    // ─────────────────────────── 视角操控（切片-06 §3D 地图交互）───────────────────────────

    /** 上下倾斜上限：55°。 */
    const val TILT_MAX_DEG: Double = 55.0

    /** 距地面最近缩放距离：90 单位。 */
    const val CAMERA_MIN_DISTANCE: Double = 90.0

    /** 距地面最远缩放距离：560 单位。 */
    const val CAMERA_MAX_DISTANCE: Double = 560.0

    /** 双击棋子后俯瞰视角倾角：45°。 */
    const val PIECE_FLYOVER_TILT_DEG: Double = 45.0

    // ─────────────────────────── 时间轴 / 推演播放（切片-06）───────────────────────────

    /** 自动播放每回合时长：1.2s。 */
    const val TURN_DURATION_MS: Long = 1200L

    /** 无 `phases` 定义时时间轴等分兜底段数（布局兜底口径，非规格数值；有战役阶段时不使用）。 */
    const val FALLBACK_PHASE_SEGMENTS: Int = 4

    /** 信息卡自动消失时长：3 秒，不遮挡地形。 */
    const val INFO_CARD_TTL_MS: Long = 3000L

    /** 拖拽预演虚线的临时意图标记存活时长（无新指令前保留）。 */
    const val PREVIEW_LINE_TTL_MS: Long = 60_000L

    // ─────────────────────────── 测距换算（切片-06：双棋子捏合显示距离 / 行军天数）───────────────────────────

    /** 一里约合公里数（沿用大地测量惯例：1 里 = 0.5 km）。 */
    const val KM_PER_LI: Double = 0.5

    /** 日行里数三档：30 / 50 / 80 里。 */
    const val DAILY_LI_SLOW: Int = 30
    const val DAILY_LI_MARCH: Int = 50
    const val DAILY_LI_FAST: Int = 80

    /** 地球半径（公里），haversine 测距用。 */
    const val EARTH_RADIUS_KM: Double = 6371.0

    // ─────────────────────────── 地形网格（3D 隆起上屏 pass）───────────────────────────

    /** 高配网格边点数：格数 = steps²，三角 = 2·(steps-1)²；只调密度，不削隆起 / 光照。 */
    const val TERRAIN_MESH_STEPS_HIGH: Int = 28

    /** 标配网格边点数。 */
    const val TERRAIN_MESH_STEPS_MID: Int = 20

    /** 低配网格边点数。 */
    const val TERRAIN_MESH_STEPS_LOW: Int = 14

    /** 高配三角面预算上限（实际 2·(28-1)² = 1458，留余量）。 */
    const val TERRAIN_MESH_TRIS_HIGH: Int = 1600

    /** 标配三角面预算上限（实际 2·(20-1)² = 722）。 */
    const val TERRAIN_MESH_TRIS_MID: Int = 800

    /** 低配三角面预算上限（实际 2·(14-1)² = 338）。 */
    const val TERRAIN_MESH_TRIS_LOW: Int = 400

    /** 网格包围盒半宽（度）：以相机 focus 为中心的局部贴片；局部等距圆柱近似在视野内误差可忽略。 */
    const val TERRAIN_MESH_HALF_SPAN_DEG: Double = 6.0

    /** 环境光底：背光面不压黑，保留绢帛面可读层次（口径对齐地形地球仪 AMBIENT_LIGHT）。 */
    const val TERRAIN_AMBIENT_LIGHT: Double = 0.38

    /** 斜射光方位角（度，顺时针自正北）：240° 西北侧光，坡面反差明显。 */
    const val TERRAIN_SUN_AZIMUTH_DEG: Double = 240.0

    /** 斜射光高度角（度，自地平线仰角）：35° 低侧光。 */
    const val TERRAIN_SUN_ALTITUDE_DEG: Double = 35.0

    /**
     * 地形网格垂直夸张：世界单位高度 → 屏幕抬升倍率（展示层拉伸，水平位置与高程取数不变）。
     * 与战役栅格系数 [CAMPAIGN_CELL_LIFT_RATIO] 是两个维度：前者管「抬到屏幕上多高」，
     * 后者管「战役 JSON 单格本身隆起多高」；不互相派生，避免两套夸张系数口径漂移。
     */
    const val TERRAIN_LIFT_EXAGGERATION: Double = 1.0

    // ─────────────────────────── 战役 JSON 栅格高程（3D 沙盘接引擎数据）───────────────────────────

    /** 战役资产路径单源（垓下 SRTM 概略栅格，96×96）。 */
    const val CAMPAIGN_ASSET_PATH: String = "map/campaigns/gaixia.json"

    /** 单格隆起高度系数：满幅隆起高度 = 0.34 × 单格世界宽度（战役栅格自身的高程缩放，非屏幕抬升倍率）。 */
    const val CAMPAIGN_CELL_LIFT_RATIO: Double = 0.34

    /**
     * 顶栏展示用夸张倍数标签：概数口径（随战役资产规格标注），不参与几何计算；
     * 实时抬升只认 [TERRAIN_LIFT_EXAGGERATION] 与 [CAMPAIGN_CELL_LIFT_RATIO]，高程取 JSON minEl/maxEl。
     */
    const val CAMPAIGN_EXAGGERATION_TAG: Int = 6

    /** 单帧绘制预算（毫秒）：连续超预算时网格档位向下降采样，不削减粒子 / 效果。 */
    const val FRAME_BUDGET_MS: Long = 18L
}
