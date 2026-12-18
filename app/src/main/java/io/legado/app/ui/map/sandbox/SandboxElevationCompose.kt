package io.legado.app.ui.map.sandbox

/**
 * 一个地点的抬升输入（纯 JVM）。
 * `placeElevation` 来自数据（`places[].elevation`），`baseY` 是场景基准面（一般 0）。
 */
data class PlaceHeightInput(
    val id: String,
    val x: Double,
    val y: Double,
    val placeElevation: Double,
    val baseY: Double = 0.0,
)

/** 一个地点的最终高度与它是怎么来的（便于调试与单测断言）。 */
data class ComposedHeight(
    val id: String,
    val finalY: Double,
    val terrainPart: Double,
    val placePart: Double,
)

/**
 * 地点高度 = 地形采样 + 地点自身抬升（纯 JVM）。
 *
 * 为什么要叠而不取其一：地形给的是「这块地多高」，地点抬升给的是「这座建筑比它脚下那块地高多少」。
 * 取其一都会错——只取地形，山门和殿宇一样高；只取抬升，整座园子变平板。
 *
 * 四条兜底（写死）：
 * 1. 地形采样返回 NaN 或无穷 → 按 0 算（`TerrainElevation` 的契约要求无数据返 0，但实现方可能违约）；
 * 2. 地点抬升本身 NaN → 按 0；
 * 3. 叠加结果超出 [-50, 300] 世界单位 → clamp（防一格坏数据把整场景顶穿）；
 * 4. 出界（地形返回 0 而地点在边界外）不特殊处理——建筑仍按自身抬升立起来。
 */
object SandboxElevationCompose {

    /** 世界单位下限（水下）。 */
    const val MIN_WORLD_Y: Double = -50.0

    /** 世界单位上限（山巅）。 */
    const val MAX_WORLD_Y: Double = 300.0

    fun compose(placeElevation: Double, terrainHeight: Double, baseY: Double = 0.0): Double {
        val t = if (terrainHeight.isFinite()) terrainHeight else 0.0
        val p = if (placeElevation.isFinite()) placeElevation else 0.0
        val b = if (baseY.isFinite()) baseY else 0.0
        val y = b + t + p
        return if (!y.isFinite()) b else y.coerceIn(MIN_WORLD_Y, MAX_WORLD_Y)
    }

    /**
     * 批量合成。输入顺序不影响输出顺序（按输入原序返回，便于与列表对齐）。
     * terrain 为 null 时等价于全平面（与 `TerrainElevation.Flat` 同义）。
     */
    fun composeAll(places: List<PlaceHeightInput>, terrain: TerrainElevation?): List<ComposedHeight> =
        places.map { pl ->
            val t = if (terrain == null) 0.0 else {
                val raw = runCatching { terrain.heightAt(pl.y, pl.x) }.getOrElse { 0.0 }
                if (raw.isFinite()) raw else 0.0
            }
            val p = if (pl.placeElevation.isFinite()) pl.placeElevation else 0.0
            ComposedHeight(
                id = pl.id,
                finalY = compose(pl.placeElevation, t, pl.baseY),
                terrainPart = t,
                placePart = p,
            )
        }

    /** 单个地点的最终高度，语义同 [composeAll]，供逐点取用。 */
    fun heightOf(place: PlaceHeightInput, terrain: TerrainElevation?): ComposedHeight {
        val t = if (terrain == null) 0.0 else {
            val raw = runCatching { terrain.heightAt(place.y, place.x) }.getOrElse { 0.0 }
            if (raw.isFinite()) raw else 0.0
        }
        val p = if (place.placeElevation.isFinite()) place.placeElevation else 0.0
        return ComposedHeight(
            id = place.id,
            finalY = compose(place.placeElevation, t, place.baseY),
            terrainPart = t,
            placePart = p,
        )
    }
}
