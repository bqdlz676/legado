package io.legado.app.ui.map.hud

/**
 * HUD 叠加层显隐裁决（MAP-HUD-01 纯 JVM 状态，便于单测兜底口径）。
 *
 * 〔分层断言〕HUD 层独立于 3D 场景树：本状态只裁决「挂不挂节点」，不读任何渲染帧状态。
 *
 * 〔kill switch〕[enabled] 为整层总开关：关闭后整层不渲染、不占布局，地图照常显示。
 * 子件故障按槽位隔离：单个子件失败只隐藏该槽位，其余子件与地图不受影响；整层装配失败
 * （[markLayerFailed]）隐藏整层。恢复由 [markChildOk] / [markLayerOk] 回写。
 */
class HudLayerState(
    initialEnabled: Boolean = true,
) {

    /** 整层总开关：false 时整层 HUD 不挂载节点。 */
    var enabled: Boolean = initialEnabled
        private set

    /** 整层装配失败标记：true 时整层隐藏。 */
    private var layerFailed: Boolean = false

    /** 已失败的子件槽位：仅对应槽位隐藏，不牵连其余子件。 */
    private val childFailed: MutableSet<HudLayerSlot> = mutableSetOf()

    /** 拨动整层 kill switch。 */
    fun setEnabled(enabled: Boolean) {
        this.enabled = enabled
    }

    /** 登记整层装配失败。 */
    fun markLayerFailed() {
        layerFailed = true
    }

    /** 整层恢复：清失败标记。 */
    fun markLayerOk() {
        layerFailed = false
    }

    /** 登记某子件槽位失败（仅隐藏该槽位）。 */
    fun markChildFailed(slot: HudLayerSlot) {
        childFailed.add(slot)
    }

    /** 某子件恢复：清对应失败标记。 */
    fun markChildOk(slot: HudLayerSlot) {
        childFailed.remove(slot)
    }

    /** 整层是否渲染：总开关打开且整层未失败。 */
    fun layerVisible(): Boolean = enabled && !layerFailed

    /** 某槽位是否渲染：整层可见且该子件未失败。 */
    fun slotVisible(slot: HudLayerSlot): Boolean = layerVisible() && slot !in childFailed
}

/**
 * HUD 主控件槽位（与 [HudControlBudget] 预算口径对齐）。
 */
enum class HudLayerSlot {
    /** 比例尺条。 */
    SCALE_BAR,

    /** 缩放条。 */
    ZOOM_BAR,

    /** 罗盘。 */
    COMPASS,

    /** 图例。 */
    LEGEND,
}
