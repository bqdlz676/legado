package io.legado.app.ui.map.hud

/**
 * 地图 HUD 主控件预算（MAP-ENTER-01 默认最多四个主控件；MAP-HUD-01 分层）。
 *
 * 〔为什么收口在这里〕HUD 是与 3D 渲染分离的独立叠加层，主控件数量必须在装配前由纯 JVM 口径
 * 裁决，避免壳层随手再挂一件导致四视图主控件超限。图例 [LegendHud]、罗盘 [CompassHud] 为本批
 * 预留槽位，后续批次落地时同样计入这四个名额，不另开口径。
 *
 * 〔包结构预留位置〕后续两件与本批两件同包：ui/map/hud/LegendHud.kt、
 * ui/map/hud/CompassHud.kt；本批只登记槽位与预算，不挂节点、不留兼容空壳。
 *
 * 〔适用条件〕槽位枚举只登记主控件；装饰性标签、批注浮层、回放时间轴不计入主控件预算。
 */
enum class HudControlSlot {
    /** 比例尺条（本批交付：ScaleBarHud）。 */
    SCALE_BAR,

    /** 缩放条（本批交付：ZoomBarHud）。 */
    ZOOM_BAR,

    /** 图层开关行（既有 LayerChipRow，计入主控件）。 */
    LAYER_TOGGLE,

    /** 图例（后续批次预留，本批不落地；接口位置见包结构预留说明）。 */
    LEGEND,

    /** 罗盘（后续批次预留，本批不落地；接口位置见包结构预留说明）。 */
    COMPASS,
}

/**
 * 主控件预算单源：纯 JVM 裁决，不读渲染帧、不持宿主句柄。
 */
object HudControlBudget {

    /** MAP-ENTER-01 上限：默认主控件最多四件。 */
    const val MAX_MAIN_CONTROLS: Int = 4

    /**
     * 本批默认挂载的主控件：比例尺 + 缩放条 + 既有图层开关，三件；预算内余一件，
     * 留给后续图例或罗盘先落地其一。
     */
    val DEFAULT_REGISTERED: List<HudControlSlot> = listOf(
        HudControlSlot.SCALE_BAR,
        HudControlSlot.ZOOM_BAR,
        HudControlSlot.LAYER_TOGGLE,
    )

    /** 后续批次预留、本批未落地的槽位。 */
    val RESERVED_FUTURE: Set<HudControlSlot> = setOf(
        HudControlSlot.LEGEND,
        HudControlSlot.COMPASS,
    )

    /**
     * 登记清单是否在四件预算内；重复槽位按一件计。
     * 空清单视为在预算内（空 HUD 不遮地图，对应 kill switch 兜底口径）。
     */
    fun fitsBudget(registered: List<HudControlSlot>): Boolean =
        registered.distinct().size <= MAX_MAIN_CONTROLS

    /** 某槽位是否属于后续预留：本批装配时不得挂载预留槽位。 */
    fun isReservedFuture(slot: HudControlSlot): Boolean = slot in RESERVED_FUTURE
}
