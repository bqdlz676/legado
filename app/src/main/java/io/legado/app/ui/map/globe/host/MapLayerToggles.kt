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
 * 〔开关收口口径〕[apply] 在宿主取回快照后做一次不可变改写：
 *  - 行军路线置 null、城池（光针 + 城邑标签）清空、疆域换空层；
 *  - 八层状态折成 [FrameSnapshot.layerMask] 位掩码写回快照；渲染层逐位判定，关闭的层整段
 *    跳过绘制，零 draw call（不是画透明填充）。
 * 河流 / 等高线 / 卫星底图的数据兜底当前为空（矢量 / 纹理插口见 FrameSnapshot 字段注释），
 * 开关位已接线：关闭即零绘制；插口就位后图元自动出现，本类不返工。
 *
 * 〔单源边界〕本类是八项图层唯一可变真源（states 一份 mutableMap）；快照 layerMask 只是每帧
 * 不可变投影，scene / 门面不另存任何图层可见性布尔，避免两处漂移。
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

    /** 八层开关折成位掩码：第 i 位 = [MapLayer.ordinal]，与 [FrameSnapshot.layerMask] 同口径。 */
    fun mask(): Int = states.filterValues { it }.keys.fold(0) { acc, layer -> acc or layer.bit }

    /**
     * 把开关落到一帧快照上；返回新快照，**不改入参**（快照不可变是渲染层的前提）。
     * 路线 / 城池 / 疆域三层直接清数据；其余层靠 [layerMask] 位关闭。
     * 尤其 cosmo / sky 两个可空域必须等价原样带过去，否则关一个图层会把道相一起关掉。
     */
    fun apply(snapshot: FrameSnapshot): FrameSnapshot {
        var out = snapshot.copy(layerMask = mask())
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
        return out
    }
}

/** 快照层位判定：第 [MapLayer.ordinal] 位为 1 即该层开。渲染层入口先判位再取数据。 */
fun FrameSnapshot.layerOn(layer: MapLayer): Boolean =
    (layerMask ushr layer.ordinal) and 1 == 1

/**
 * 八项图层的枚举；[label] 是顶栏中文短签，顺序即陈列顺序，壳层与单测同源取，不另造一份标签表。
 * 追加新层只在本枚举加一行 + 在 [MapLayerToggles] 加一个默认值，别处不动。
 * 〔位序约束〕ordinal 即掩码位，既有八项的先后顺序不可重排，重排会平移旧掩码位。
 */
enum class MapLayer(val label: String) {
    POWER("疆域"),
    CITY("城池"),
    RIVER("河流"),
    ROUTE("行军路线"),
    CONTOUR("等高线"),
    SATELLITE("卫星底图"),
    // 大气 / 云层：位已进快照 layerMask，chip 可点、apply 投影归零。
    ATMOSPHERE("大气"),
    CLOUD("云层"),
    ;

    /** 位掩码位：1 shl ordinal；与 [FrameSnapshot.layerMask] 一一对应，禁另造偏移表。 */
    val bit: Int get() = 1 shl ordinal
}
