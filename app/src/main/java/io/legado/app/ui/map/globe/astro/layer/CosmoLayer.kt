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

    private var tropics: List<GeoLine> = emptyList()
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

        val (southTropic, northTropic) = CosmoGeometry.tropicLatitudes()
        tropics = listOf(
            GeoLine(northTropic, -180.0, northTropic, 180.0),
            GeoLine(southTropic, -180.0, southTropic, 180.0),
        )

        // 直射点：纬度取赤纬；经度由既有 Sun.direction 同一向量反解（冲突 1 天地一条线），不另造太阳位置公式。
        val sunDir = Sun.direction(state.utcMillis)
        val (_, subsolarLng) = Geo.latLng(sunDir)
        val subsolarLat = CosmoGeometry.subSolarLatitude(state.declinationDeg)
        subsolar = GlobeDot(
            direction = Geo.direction(subsolarLat, subsolarLng),
            active = true,
            role = ROLE_SUBSOLAR,
        )

        val reigning = state.reigningElement
        anchors = Wuxing.ANCHORS.map { anchor ->
            GlobeDot(
                direction = Geo.direction(anchor.lat, anchor.lng),
                active = anchor.element == reigning,
                role = anchor.direction,
            )
        }

        val (west, east) = CosmoGeometry.houLineEndpoints(state.declinationDeg)
        houLine = GeoLine(west.first, west.second, east.first, east.second)
    }

    /** 回归线两条（并入既有经纬网格 Path）。 */
    fun tropicLines(): List<GeoLine> = tropics

    /** 直射点图元；未入道相为 null。 */
    fun subsolarDot(): GlobeDot? = subsolar

    /** 五方锚点图元（与 [Wuxing.ANCHORS] 同序）。 */
    fun anchorDots(): List<GlobeDot> = anchors

    /** 物候锋线；未入道相为 null。 */
    fun houFrontierLine(): GeoLine? = houLine

    private fun clear() {
        tropics = emptyList()
        subsolar = null
        anchors = emptyList()
        houLine = null
    }

    private companion object {
        /** 直射点角色键；五方锚点角色键直接取方位字（东 / 南 / 中 / 西 / 北）。 */
        const val ROLE_SUBSOLAR: String = "subsolar"
    }
}
