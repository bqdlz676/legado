package io.legado.app.ui.map.hud

import io.legado.app.ui.main.TerrainFactionPalette
import kotlinx.coroutines.CancellationException

/**
 * 图例纯 JVM 模型（MAP-HUD-01 独立成层）。
 *
 * 〔分层断言〕本件不读 3D 渲染帧数据、不持渲染句柄；势力色只经既有色表
 * [TerrainFactionPalette] 出口解析，不在本层重复登记任何色值。
 *
 * 〔kill switch〕构建走 [buildSafe]：协程取消（[CancellationException]）原样上抛；其余异常
 * 回落空条目表，图例按空态隐藏、不遮地图，与 DEM 缓存 / 装载层先例同口径。
 *
 * 〔条目上限〕默认最多显示 8 条势力色；收起态只留首条摘要，展开态按上限截断，不溢出屏幕。
 */
object LegendModel {

    /**
     * 图例条目：[id] 对应势力标识，[label] 为展示名，[argb] 为色表出口解析出的 ARGB Long。
     */
    data class LegendEntry(
        val id: String,
        val label: String,
        val argb: Long,
    )

    /** 收起态保留的摘要条数。 */
    const val MIN_VISIBLE = 1

    /** 展开态最多显示条目数（对应 8 条势力色上限）。 */
    const val DEFAULT_MAX_VISIBLE = 8

    /**
     * 由势力来源表构建图例条目。
     *
     * 〔色值口径〕逐条调 [TerrainFactionPalette.colorOf] 取色；未登记势力由色表按序号在
     * 轮换 token 内确定性取色，本层不另造色号。
     *
     * @param sources 势力来源表（标识 + 展示名）；空表返回空表
     */
    fun build(sources: List<FactionSource>): List<LegendEntry> =
        sources.mapIndexed { index, source ->
            val color = TerrainFactionPalette.colorOf(source.id, index)
            LegendEntry(id = source.id, label = source.label, argb = color.value)
        }

    /**
     * 安全构建：异常回落空表（kill switch），不把故障冒泡到渲染层。
     *
     * 〔取消语义〕[CancellationException] 不属于失败，原样上抛，避免把协程取消误记成图例损坏。
     */
    fun buildSafe(sources: List<FactionSource>): List<LegendEntry> = try {
        build(sources)
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (_: Throwable) {
        emptyList()
    }

    /**
     * 可见条数裁决：收起态留 [MIN_VISIBLE] 条摘要；展开态取 [maxVisible] 上限；空表为 0。
     *
     * 〔适用条件〕[maxVisible] 非正时回落 [MIN_VISIBLE]；条数不抛除零、不出现负数。
     */
    fun visibleCount(expanded: Boolean, total: Int, maxVisible: Int = DEFAULT_MAX_VISIBLE): Int {
        if (total <= 0) return 0
        val cap = maxVisible.coerceAtLeast(MIN_VISIBLE)
        return if (expanded) total.coerceAtMost(cap) else MIN_VISIBLE.coerceAtMost(total)
    }

    /** 展开 / 收起切换：取反。 */
    fun toggle(expanded: Boolean): Boolean = !expanded
}

/**
 * 势力来源：标识对齐色表登记的 side id，[label] 为图例展示名。
 */
data class FactionSource(
    val id: String,
    val label: String,
)
