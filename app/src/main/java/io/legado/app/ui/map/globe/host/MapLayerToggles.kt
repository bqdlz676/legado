package io.legado.app.ui.map.globe.host

import io.legado.app.ui.map.globe.render.FrameSnapshot
import io.legado.app.ui.map.globe.replay.power.PowerLayer

/**
 * 图层开关八项（契约 211 D17 / F-12）：疆域 / 城池 / 河流 / 行军路线 / 等高线 / 卫星底图 / 大气 / 云层。
 *
 * 〔为什么纯 JVM〕验收判据是「关一项该层图元归零、其余层一字不差、切视图后开关保持」，
 * 这三条都必须能在单测里断言；把开关塞进 Compose 状态就只能靠肉眼看，二十条线各写一遍必然各不相同。
 *
 * 〔默认值口径〕疆域 / 城池 / 河流 / 行军路线默认开：前三层是「读图即懂」的底图信息，
 * 行军路线是回放兜底快照的必带项（首帧兜底不空白判据：快照必须带齐路线 / 光针 / 标签）；
 * 等高线 / 卫星底图默认关：专业层，用户显式打开才出现。
 * 大气 / 云层默认开：外圈辉光是球壳与绢帛暗底之间的边缘分界（视觉基线，关掉后球缘像硬切剪纸），
 * 云壳薄环 opacity 0.3 不压地表信息；规格未写默认值，按「首帧既有像素不改动」取开。
 *
 * 〔消费口径〕[apply] 在宿主取回快照后做一次不可变改写：关掉的行军路线置 null、城池（光针 + 城邑标签）清空、
 * 疆域换空层；大气 / 云层 / 河流 / 等高线 / 卫星底图把可见性门投影进快照
 * （atmosVisible / cloudVisible / riverVisible / contourVisible / satelliteVisible），
 * 渲染门在 EarthGlobePass 读这些字段。注：等高线 / 卫星的球面绘制块尚未接线（无晕渲层 / 卫星纹理 pass），
 * 门先按单源→快照→渲染门口径就位，图元落位后直接挂进门内，不再回摸开关。
 *
 * 〔单源边界〕本类是八项图层唯一可变真源（states 一份 mutableMap）；快照字段只是每帧不可变投影，
 * scene / 门面不另存任何图层可见性布尔，避免两处漂移。
 *
 * 适用条件：开关是进程内 UI 状态，不落盘——舆图每进一次回到 F-12 默认值，避免用户上次关掉的层
 * 变成下次「以为图坏了」的隐性问题。
 */
class MapLayerToggles(
    powerOn: Boolean = true,
    cityOn: Boolean = true,
    riverOn: Boolean = true,
    routeOn: Boolean = true,
    contourOn: Boolean = false,
    satelliteOn: Boolean = false,
    // 默认开：理由见类注「默认值口径」；可见性与散射参数分离，关掉只跳过辉光壳绘制。
    atmosOn: Boolean = true,
    cloudOn: Boolean = true,
) {

    private val states: MutableMap<MapLayer, Boolean> = mutableMapOf(
        MapLayer.POWER to powerOn,
        MapLayer.CITY to cityOn,
        MapLayer.RIVER to riverOn,
        MapLayer.ROUTE to routeOn,
        MapLayer.CONTOUR to contourOn,
        MapLayer.SATELLITE to satelliteOn,
        MapLayer.ATMOSPHERE to atmosOn,
        MapLayer.CLOUD to cloudOn,
    )

    /** 某层当前是否开着；未登记的层按关处理，不抛、不猜。 */
    fun isOn(layer: MapLayer): Boolean = states[layer] == true

    /** 翻转某层；返回翻转后的状态，便于壳层直接拿去做文案。 */
    fun toggle(layer: MapLayer): Boolean {
        val next = !isOn(layer)
        states[layer] = next
        return next
    }

    /** 显式置位（回填 / 恢复用）；不传就不动，避免误清其它层。 */
    fun setOn(layer: MapLayer, on: Boolean) {
        states[layer] = on
    }

    /** 当前全开 / 全关层清单，供壳层小字读数（如「已隐 2 层」），也便于单测核对。 */
    fun enabled(): Set<MapLayer> = states.filterValues { it }.keys
    fun disabled(): Set<MapLayer> = states.filterValues { !it }.keys

    /**
     * 把开关落到一帧快照上；返回新快照，**不改入参**（快照不可变是渲染层的前提）。
     * 只动本开关能负责的八层：行军路线、城池、疆域、大气、云层、河流、等高线、卫星底图。
     * 其余字段原样带过去——尤其 cosmo / sky 两个可空域必须等价，否则关一个图层会把道相一起关掉。
     */
    fun apply(snapshot: FrameSnapshot): FrameSnapshot {
        var out = snapshot
        if (!isOn(MapLayer.ROUTE)) {
            out = out.copy(route = null, routeProgress = 0.0)
        }
        if (!isOn(MapLayer.CITY)) {
            // 城池层 = 光针 + 城邑地名标签：只清光针会留下一地漂浮的名字，看着像「图只剩字」。
            // 事实核对：`visibleLabels` 里装的只有地名（都城 / 普通两级，见 `GlobePlace.tier`），
            // 山川 / 河流文字不在这张表里，因此整表清空就等于「城池层归零」，不会误伤别的层。
            out = out.copy(markers = emptyList(), visibleLabels = emptyList())
        }
        if (!isOn(MapLayer.POWER)) {
            out = out.copy(powerLayer = PowerLayer(emptyList()))
        }
        if (!isOn(MapLayer.ATMOSPHERE)) {
            // 投影大气可见性门：关 = 辉光壳整层跳过；AtmosphereSpec 的半径 / 散射 alpha 不动
            // （可见性与散射两件事分开），重新打开后参数逐位恢复。渲染门：EarthGlobePass 读 snapshot.atmosVisible。
            out = out.copy(atmosVisible = false)
        }
        if (!isOn(MapLayer.CLOUD)) {
            // 投影云层可见性门：关 = 云壳环整层跳过；云层自转推进仍在 scene.update 继续，重新打开不从头转。
            // 渲染门：EarthGlobePass 读 snapshot.cloudVisible。
            out = out.copy(cloudVisible = false)
        }
        // 河流 / 等高线 / 卫星底图可见性门：与大气 / 云层同口径，快照只存投影布尔、不回写开关。
        // 为什么双向写（开→true、关→false）：等高线 / 卫星默认关，而快照每帧由 scene 全新装配，
        // 字段默认值只是缺省兜底；用户打开后必须靠本处把 true 投影进快照，只在关时写 false 永远开不回来。
        // 渲染门：EarthGlobePass 读 snapshot.riverVisible / contourVisible / satelliteVisible。
        out = out.copy(
            riverVisible = isOn(MapLayer.RIVER),
            contourVisible = isOn(MapLayer.CONTOUR),
            satelliteVisible = isOn(MapLayer.SATELLITE),
        )
        return out
    }
}

/**
 * 八项图层的枚举；[label] 是顶栏中文短签，顺序即陈列顺序，壳层与单测同源取，不另造一份标签表。
 * 追加新层只在本枚举加一行 + 在 [MapLayerToggles] 加一个默认值，别处不动。
 */
enum class MapLayer(val label: String) {
    POWER("疆域"),
    CITY("城池"),
    RIVER("河流"),
    ROUTE("行军路线"),
    CONTOUR("等高线"),
    SATELLITE("卫星底图"),
    // 大气 / 云层：可见性门已进快照（atmosVisible / cloudVisible），chip 可点、apply 投影归零。
    ATMOSPHERE("大气"),
    CLOUD("云层"),
}
