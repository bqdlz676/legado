package io.legado.app.ui.map.crossing.shell

import io.legado.app.ui.map.crossing.model.Cell
import io.legado.app.ui.map.crossing.model.CorpsView
import io.legado.app.ui.map.crossing.model.Geo
import io.legado.app.ui.map.crossing.model.Morale
import io.legado.app.ui.map.crossing.terrain.GeoProjection

/**
 * P1-6 棋子拾取判定与详情卡展示态（纯 JVM，不引 Compose 类型）。
 *
 * 坐标 → 命中全部走 [GeoProjection.distanceMeters] 米制距离，不做像素比较，避免不同密度屏幕
 * 拾取漂移；命中半径按格宽折算（[PICK_RADIUS_CELLS] 格），口径复用 [GeoProjection.gridN]。
 *
 * 情报掩码口径只读模型字段：未观测敌军只按 [CorpsView.reportLat]/[CorpsView.reportLng] 定位；
 * 主坐标缺失（NaN 占位）不反推旧位置；壳层不在此另建视野 / 情报判断，不改解析层口径。
 */

/** 拾取命中半径（格）：留约 0.2 格余量吸收格边界反投影精度误差（见卡片预期风险）。 */
internal const val PICK_RADIUS_CELLS: Double = 1.2

/** 命中结果：选中部队 + 参与判定的坐标（观测分支取实时坐标，盲区取上次上报坐标）。 */
internal data class CorpsPick(
    val corps: CorpsView,
    val location: Geo,
)

/**
 * 取部队参与命中判定的坐标。
 * 存活且未投降才可被点选；未观测只认上次上报坐标，无上报记录返回 null（不拿主坐标反推）。
 */
internal fun corpsLocation(corps: CorpsView): Geo? {
    if (!corps.alive || corps.surrendered) return null
    return when {
        corps.observed -> Geo(corps.lat, corps.lng)
            .takeIf { !it.lat.isNaN() && !it.lng.isNaN() }
        else -> {
            val lat = corps.reportLat
            val lng = corps.reportLng
            if (lat == null || lng == null || lat.isNaN() || lng.isNaN()) null else Geo(lat, lng)
        }
    }
}

/**
 * 拾取主入口：在存活部队中按米制距离选半径内最近一支。
 *
 * 规则：空链 / 越界（NaN 坐标）→ null；同距并列取链中先出现的一支（确定性 tie-break）；
 * 已观测与未观测分支只在定位坐标上分流，不互相拷贝字段。
 */
internal fun pickCorps(
    tapGeo: Geo,
    corps: List<CorpsView>,
    projection: GeoProjection,
    hitRadiusMeters: Double,
): CorpsPick? {
    if (tapGeo.lat.isNaN() || tapGeo.lng.isNaN()) return null
    var best: CorpsPick? = null
    var bestDistance = Double.POSITIVE_INFINITY
    for (c in corps) {
        val location = corpsLocation(c) ?: continue
        val distance = projection.distanceMeters(tapGeo, location)
        if (distance > hitRadiusMeters) continue
        if (distance < bestDistance) {
            bestDistance = distance
            best = CorpsPick(c, location)
        }
    }
    return best
}

/**
 * 画布点（局部像素）→ 经纬度：先按格宽反算格列行，再由投影回 geo；越界格由投影钳制。
 * 尺寸不可用（≤0）返回 null，不落到左上角格。
 */
internal fun offsetToGeo(
    x: Float,
    y: Float,
    minDimension: Float,
    projection: GeoProjection,
): Geo? {
    if (minDimension <= 0f) return null
    val step = minDimension / projection.gridN
    val col = ((x / step) - 0.5).toInt().coerceIn(0, projection.gridN - 1)
    val row = ((y / step) - 0.5).toInt().coerceIn(0, projection.gridN - 1)
    return projection.toGeo(Cell(col, row))
}

/** 详情卡一行：标签 + 文案；null 补给不建行，不以 0 冒充满补 / 断粮。 */
internal data class DetailLine(val label: String, val value: String)

/** 详情卡展示态：可见文案与无障碍描述同口径（[semantics] 由同一组 [lines] 拼出）。 */
internal data class CorpsDetailView(
    val name: String,
    val observed: Boolean,
    val lines: List<DetailLine>,
    val semantics: String,
)

/** 士气中文短标：与名册行同一口径，纯映射不读状态。 */
private fun moraleLabel(morale: Morale): String = when (morale) {
    Morale.HIGH -> "高昂"
    Morale.STEADY -> "平稳"
    Morale.WAVERING -> "动摇"
    Morale.BROKEN -> "溃散"
}

/** 数值保留一位小数（与既有 round1 同口径：截断到 0.1，不四舍五入）。 */
private fun rounded1(value: Double): String = ((value * 10).toInt() / 10.0).toString()

/**
 * 部队 → 详情卡展示态纯映射：只读入参、不回写。
 *
 * observed 分支：兵力 / 疲劳 / 士气 / 暴露姿态 / 补给等级 / 断粮回合 / 据高；
 * 未观测分支：只出盲区占位文案，不显示实时坐标、目标点、意图、后勤与据高。
 * 补给 / 断粮为 null（未探明）不出行；highGround 掩码 false 不下发真实据高。
 */
internal fun buildCorpsDetail(corps: CorpsView): CorpsDetailView {
    val lines = mutableListOf<DetailLine>()
    if (corps.observed) {
        lines += DetailLine("兵力", rounded1(corps.strength))
        lines += DetailLine("疲劳", rounded1(corps.fatigue))
        lines += DetailLine("士气", moraleLabel(corps.morale))
        if (corps.exposed) lines += DetailLine("姿态", "已暴露")
        // 补给 / 断粮：null = 未探明，不出行；0 是真实满补，照实显示。
        corps.supply?.let { lines += DetailLine("补给", "等级 $it") }
        corps.supplyCutTurns?.let { lines += DetailLine("断粮", "$it 回合") }
        // 高地：掩码 false 不下发真实据高；只有引擎下发 true 才标注制高点。
        if (corps.highGround) lines += DetailLine("据高", "制高点")
    } else {
        // 未观测单一分支：只出盲区占位；不显示坐标、目标点、意图、后勤与据高。
        lines += DetailLine("情报", corps.blindZoneLabel ?: "情报空白区：方位不明")
    }
    val semantics = lines.joinToString("，") { "${it.label}${it.value}" }
    return CorpsDetailView(corps.name, corps.observed, lines, semantics)
}
