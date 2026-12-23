package io.legado.app.ui.map.globe.astro.layer

import io.legado.app.ui.map.globe.astro.Sun
import io.legado.app.ui.map.globe.astro.cosmo.CosmoState
import io.legado.app.ui.map.globe.astro.cosmo.Wuxing
import io.legado.app.ui.map.globe.geo.Geo
import io.legado.app.ui.map.globe.math.Vec3

/**
 * 一条并入既有线框 Path 的地理线（回归线 / 物候锋线共用同一批绘通道，冲突 3）。
 *
 * @property latA 西端纬度；@property lngA 西端经度；@property latB 东端纬度；@property lngB 东端经度。
 */
data class GeoLine(
    val latA: Double,
    val lngA: Double,
    val latB: Double,
    val lngB: Double,
)

/**
 * 一个并入既有标记 sprite 批绘的球面点（直射点 / 五方锚点共用同一批绘通道，冲突 3）。
 *
 * @property direction 单位球面方向（模型空间；倾斜由渲染模型矩阵施加）。
 * @property active 是否当令：直射点恒当令；锚点当令取 `brandGold`，非当令 `textTertiary` alpha 0.35（§4.3 第 4 条）。
 * @property role 方位 / 角色键（东 / 南 / 中 / 西 / 北 / subsolar），供拾取与高亮回写。
 */
data class GlobeDot(
    val direction: Vec3,
    val active: Boolean,
    val role: String,
)

/**
 * 道相合并绘制层（纯 JVM 几何持有者，不碰 Canvas；体例对齐 [AsterismLayer]）。
 *
 * 〔账目（冲突 3 第 1 条）〕图元清点：回归线 2 条、直射点 1 件、五方锚点 5 个、物候锋线 1 条；
 * 独立 draw call 新增 = 0——两条回归线并入既有经纬网格同一条 Path 一次描边；直射点与五方锚点
 * 并入既有标记 sprite 批绘；物候锋线并入既有线框 Path。[addedPasses] 恒为 0，不靠砍图元守预算。
 *
 * 〔零残留（冲突 13 第 1 条）〕[bind] 传 null 时全部图元清空；切回地图模式后球面回纯地理，
 * 不留半套国学叠加。本层不注册 shader / 纹理 / 位图，不新增独立 pass（冲突 16 第 1 条）。
 *
 * 〔逐帧分配（§4.6.3 第 3 条）〕图元列表只在 [bind] 时重建，渲染帧只读不可变列表，
 * 不在帧循环内回写或新建集合。
 */
class CosmoLayer {

    /** 当前帧道相状态；null = 道相未启用，全部图元不挂接。 */
    var state: CosmoState? = null
        private set

    /** 本层新增独立 draw pass 数；恒 0（DoD：DrawBudget 新增 pass = 0，冲突 3 第 2 条）。 */
    val addedPasses: Int = 0

    /**
     * 两条回归线：纬度由 `CosmoGeometry.tropicLatitudes()` 给出，即**历算倾角 23.44°**（视觉 23.5° 由模型矩阵施加，
     * 双轨口径见冲突 5 第 3 条），**全生命周期恒定**，故建一次。
     * 旧实现放在 `bind` 里每帧重建 —— 每帧白扔 2 个 `GeoLine`，而回归线一个像素都不会动；
     * 这是 H3「bind 不必每帧调」之外的另一半：就算真每帧调，也不该重建常量图元。
     *
     * 曾经这里写的是「只由视觉倾角 23.5° 决定」，与实现（23.44）不符：若按 23.5 建线，线与直射点钳制带会差 0.06°，
     * 验收「回归线纬度 = 北回归线」的用例会红，而写注释的人会以为实现错了。数值以 `CosmoParams.AXIAL_TILT_ASTRONOMICAL_DEG` 为准。
     */
    private val tropics: List<GeoLine> = run {
        val (southTropic, northTropic) = CosmoGeometry.tropicLatitudes()
        listOf(
            GeoLine(northTropic, -180.0, northTropic, 180.0),
            GeoLine(southTropic, -180.0, southTropic, 180.0),
        )
    }
    /**
     * 五方锚点的球面方向：锚点经纬是常量表（[Wuxing.ANCHORS]），方向自然也是常量，
     * 故预计算一次。每帧重算 5 次 `Geo.direction` = 每秒 300 次三角函数白算，
     * 而锚点位置一岁不动。与 [tropics] 同一条口径：常量图元的几何在字段里算，不在 `bind` 里算。
     */
    private val anchorDirections: List<Vec3> = CosmoGeometry.anchorDirections()
    private var subsolar: GlobeDot? = null
    private var anchors: List<GlobeDot> = emptyList()
    private var houLine: GeoLine? = null

    /**
     * 绑定一帧道相状态；传 null 清空全部图元（退出道相零残留）。
     * 重复绑定先清旧，不留双份图元（体例对齐 [AsterismLayer.loadGroups]）。
     */
    fun bind(state: CosmoState?) {
        this.state = state
        if (state == null) {
            clear()
            return
        }

        // 回归线是常量图元，已由字段初始化建好，这里不再重建（见 [tropics]）。

        // 直射点：纬度、经度都由既有 Sun.direction 同一向量反解（冲突 1 天地一条线）。
        // 为什么不再拿 CosmoState.declinationDeg 当纬度：那个值是按**历算倾角 23.44°** 的 `arcsin(sin23.44·sinλ)` 算的读数，
        // 太阳向量 `Sun.direction` 走的是既有模型的**视觉倾角 23.5°**；两者差 0.06°（不是「按日 / 按秒」的粒度差——
        // 两边都随 λ 连续）。混用会让光点在二至附近偏离晨昏线最多 0.07°，
        // 验收「两侧读同一个 sunDir、逐位相等」就永远差一点。绘点跟向量，读数跟历算，两轨各自说清。
        val sunDir = Sun.direction(state.utcMillis)
        val (rawLat, rawLng) = Geo.latLng(sunDir)
        // Sun.direction 属上游（astro/Sun.kt），对 NaN/∞ 时刻没有兜底义务；这里按「赤道本初子午线」兜底，
        // 保证图层永不持有 NaN 坐标（NaN 进 Canvas 会让整条叠加消失，比画在 (0,0) 更糟）。
        val sunFinite = rawLat.isFinite() && rawLng.isFinite()
        val sunLat = if (sunFinite) rawLat else 0.0
        val sunLng = if (sunFinite) rawLng else 0.0
        subsolar = GlobeDot(
            // 有限时直接用上游向量本体。旧写法 `Geo.direction(latLng(sunDir))` 是「向量 → 纬经 → 向量」的往返，
            // 白算两次三角函数，且会引入 1e-16 级偏差——而本层与天上那份太阳的验收口径正是
            // 「两侧读同一个 sunDir、逐位相等」。只有上游给出非有限纬经时才重建兜底方向。
            direction = if (sunFinite && sunDir.dot(sunDir) > 0.0) sunDir.normalize() else Geo.direction(sunLat, sunLng),
            active = true,
            role = ROLE_SUBSOLAR,
        )

        val reigning = state.reigningElement
        anchors = Wuxing.ANCHORS.mapIndexed { i, anchor ->
            GlobeDot(
                direction = anchorDirections[i],
                active = anchor.element == reigning,
                role = anchor.direction,
            )
        }

        // 物候锋线跟着同一条直射纬度走（与光点同源，避免「光点在线上、锋线在历算纬度」两套线）。
        val (west, east) = CosmoGeometry.houLineEndpoints(sunLat)
        houLine = GeoLine(west.first, west.second, east.first, east.second)
    }

    /**
     * 回归线两条（并入既有经纬网格 Path）。
     * 注意「未入道相不画」的语义由 state 判：图元本身是常量，但对外仍要返空表，
     * 否则宿主在非道相也会把两条回归线画上去（这是把常量图元提出字段后的唯一语义陷阱）。
     */
    fun tropicLines(): List<GeoLine> = if (state == null) emptyList() else tropics

    /** 直射点图元；未入道相为 null。 */
    fun subsolarDot(): GlobeDot? = subsolar

    /** 五方锚点图元（与 [Wuxing.ANCHORS] 同序）。 */
    fun anchorDots(): List<GlobeDot> = anchors

    /** 物候锋线；未入道相为 null。 */
    fun houFrontierLine(): GeoLine? = houLine

    /**
     * 当前应画图元数：null→0，道相就绪→2 回归线 + 1 物候线 + 1 直射点 + 5 锚点 = 9。
     *
     * 为什么单独给一个计数入口：预算账（冲突 3）与零残留（冲突 13）都要能被单测直接断言，
     * 而断言不该为了数图元去搭 DrawScope；计数与 [bind] 同源，避免「图元清了、计数没清」的半套状态。
     */
    fun primitiveCount(): Int {
        if (state == null) return 0
        var n = tropics.size + anchors.size
        if (houLine != null) n += 1
        if (subsolar != null) n += 1
        return n
    }

    /**
     * 退出道相并清空全部图元；等价 `bind(null)`，但语义专用于「宿主销毁 / 切回地相」。
     * 幂等：重复调用不抛，第二次起不做任何事。
     */
    fun detach() {
        if (state == null && anchors.isEmpty() && subsolar == null && houLine == null) return
        bind(null)
    }

    private fun clear() {
        // tropics 不清：它是恒定常量图元，清掉反而要在下次 bind 重建（且 state==null 时
        // primitiveCount 已按 state 判 0，不会把回归线算进去）。
        subsolar = null
        anchors = emptyList()
        houLine = null
    }

    private companion object {
        /** 直射点角色键；五方锚点角色键直接取方位字（东 / 南 / 中 / 西 / 北）。 */
        const val ROLE_SUBSOLAR: String = "subsolar"
    }
}
