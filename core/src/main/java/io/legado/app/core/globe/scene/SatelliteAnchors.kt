package io.legado.app.core.globe.scene

import io.legado.app.core.globe.GlobeProjection
import io.legado.app.core.globe.GlobeVec3

/**
 * 卫星球面锚点内核（纯 JVM，不读盘、不解析 JSON、不联网）。
 *
 * ## 定位
 *
 * 把六颗星按真实高度比摆到球外：地心距 = 半径比 × R⊕。记录由接线层从
 * `topics/relativity/satellites.json` 装载后注入；core 只吃 DTO，不碰文件与 JSON 解析。
 *
 * ## 半径比口径（验收硬线②）
 *
 * - 优先用记录自带的 `globe_radius_ratio`（R⊕ 倍数，目录硬数值：ISS 1.0627 / GPS 4.1671 /
 *   北斗 GEO 6.6107 / 北斗 IGSO 6.6107 / Galileo 4.6409 / 天宫 1.0611）。
 * - 该字段缺失时，按轨道半长轴 a（km）与 R⊕ 现算：ratio = aKm / R⊕；本件不硬编码第二份
 *   高度数表。
 * - 两者都缺失：[radiusRatioOf] 返回 null，[reasonOf] 给出可读原因，由场景装配层把该项
 *   记 null + reason，不静默跳过、不留空白态。
 *
 * ## 方向口径
 *
 * 锚定经纬由记录可选注入；缺省落赤道，按记录序号均分经度（0–360°），保证六颗星在球外
 * 环带上不叠在同一点。真实轨道星下点推进归 `SatelliteOrbit` / `SatelliteSkyView`，本件
 * 只出场景锚点，不做过境解算。
 */
class SatelliteAnchors(
    /** 注入记录表；次序即展示次序，缺省经度均分按此序。 */
    records: List<SatelliteAnchorRecord>,
) {

    /**
     * 一颗卫星的锚点记录（对应 satellites.json 单条目字段子集）。
     *
     * @param id 卫星标识（json `id` 字段）
     * @param ratioOverride `globe_radius_ratio`（R⊕ 倍数）；null = 字段缺失，走 aKm 现算
     * @param aKm 轨道半长轴 km（json `orbit.a_km`）；ratio 缺失时的现算输入
     * @param anchorLatDeg 锚定纬度（度）；null = 缺省赤道
     * @param anchorLngDeg 锚定经度（度）；null = 按序号均分赤道经度
     */
    data class SatelliteAnchorRecord(
        val id: String,
        val ratioOverride: Double? = null,
        val aKm: Double? = null,
        val anchorLatDeg: Double? = null,
        val anchorLngDeg: Double? = null,
    )

    /**
     * 解析后的锚点产物。
     *
     * @param id 卫星标识
     * @param radiusRatio 地心距 / R⊕
     * @param radiusKm 地心距 km（ratio × R⊕）
     * @param point 球外锚点向量（地心笛卡尔，km）
     * @param fromFallback true = 比例来自 aKm 现算而非目录 ratio 字段
     */
    data class ResolvedAnchor(
        val id: String,
        val radiusRatio: Double,
        val radiusKm: Double,
        val point: GlobeVec3,
        val fromFallback: Boolean,
    )

    /** id → 记录索引；查找 O(1)，重复 id 取首条。 */
    private val byId: Map<String, SatelliteAnchorRecord> =
        records.associateBy { it.id }

    /** 记录次序（缺省经度均分与全量解析都按此序）。 */
    private val orderedIds: List<String> = records.map { it.id }

    /** 全部注入 id（次序同入参）。 */
    fun ids(): List<String> = orderedIds

    /**
     * 半径比（R⊕ 倍数）；ratio 字段优先，缺失用 aKm / R⊕ 现算；都不可用返回 null。
     * 非有限值 / 非正值按缺失处理，不产负半径或 NaN。
     */
    fun radiusRatioOf(satId: String): Double? {
        val record = byId[satId] ?: return null
        record.ratioOverride?.let { override ->
            if (override.isFinite() && override > 0.0) return override
        }
        val semiMajor = record.aKm
        if (semiMajor != null && semiMajor.isFinite() && semiMajor > 0.0) {
            return semiMajor / GlobeSpheroid.R_EARTH_KM
        }
        return null
    }

    /**
     * 不可解析原因；可解析返回 null。原因逐条可读，供上层「缺数据」分支提示，不静默放过。
     */
    fun reasonOf(satId: String): String? {
        if (!byId.containsKey(satId)) return "satellites.json 无 $satId 记录"
        if (radiusRatioOf(satId) == null) {
            return "$satId 缺 globe_radius_ratio 且 orbit.a_km 缺失，无法摆高"
        }
        return null
    }

    /**
     * 锚点向量；不可解析返回 null。方向取注入锚定经纬，缺省赤道按序号均分。
     * 向量长度 = R⊕ × ratio；方向经 [GlobeProjection.direction]，与球面其他件同轴系。
     */
    fun anchorOf(satId: String): GlobeVec3? {
        val ratio = radiusRatioOf(satId) ?: return null
        val record = byId.getValue(satId)
        val index = orderedIds.indexOf(satId).coerceAtLeast(0)
        val split = if (orderedIds.isEmpty()) 360.0 else 360.0 / orderedIds.size
        val lat = record.anchorLatDeg ?: 0.0
        val lng = record.anchorLngDeg ?: index * split
        val dir = GlobeProjection.direction(lat, lng)
        return dir * (GlobeSpheroid.R_EARTH_KM * ratio)
    }

    /**
     * 全量解析表：可解析条目出 [ResolvedAnchor]，不可解析条目出 null（原因查 [reasonOf]）。
     * 不静默跳过：场景装配层逐项核对 null 并记 reason。
     */
    fun resolveAll(): List<ResolvedAnchor?> = orderedIds.map { id ->
        val ratio = radiusRatioOf(id) ?: return@map null
        val point = anchorOf(id) ?: return@map null
        val fromFallback = byId.getValue(id).ratioOverride == null
        ResolvedAnchor(
            id = id,
            radiusRatio = ratio,
            radiusKm = GlobeSpheroid.R_EARTH_KM * ratio,
            point = point,
            fromFallback = fromFallback,
        )
    }
}
