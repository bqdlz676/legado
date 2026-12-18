package io.legado.app.core.world

import io.legado.app.core.data.source.AssetSource

/**
 * 世界状态服务（纯 JVM 内核，零平台依赖）：从资产源装载季节 / biome / 平台预设，产出只读快照。
 *
 * 为什么归 core：状态口径与渲染 / 规则 / 卡片解耦；本件不 import `android.*`、
 * `androidx.*`、`io.legado.app.ui.*`（纯度闸 `data_scripts/check-core-purity.py` 机械判红），
 * 装配层（app）注入 [AssetSource] 供数，内核不直读 AssetManager。
 *
 * 范围边界（MAP-SEASON-01）：季节预设、biome 地域气候预设、平台档位映射、
 * 节气 ↔ 季节 ↔ 物象联动查询；通行规则、知识卡片、事件回放、冰面同源判定属 P0STATE 另单，
 * 本件不接其消费口、不改任何渲染着色。
 *
 * 不变量（与渲染取数同源口，单测逐条断言）：
 * 1. 同一快照多次读取逐字段一致（不可变，无回写通道）；
 * 2. 缺预设 / 缺字段回落内置默认，不抛穿透、不留空白态；
 * 3. `fog_end > fog_start`；`timeOfDay ∈ [0, 24]`；`zoomTier ≥ 0`。
 */
class WorldStateService(
    private val source: AssetSource,
) {

    /**
     * 按季节取预设；缺件 / 畸形回落内置兜底，字段再逐字段回落默认。
     * 渲染与规则都必须经此口取数，不各自直读资产文件，保证同源。
     */
    fun presetFor(season: Season): SeasonPreset = SeasonPreset.load(source, season)

    /**
     * 按 biome 键取地域气候预设；缺件 / 畸形回落内置兜底。
     * 渲染与规则都经此口取数，不各自直读资产文件，保证同源。
     */
    fun biomeFor(biomeId: String): BiomePreset = BiomePreset.load(source, biomeId)

    /**
     * 按平台档位取渲染配置；档位缺失 / 未知回落默认档位，再缺回落内置兜底。
     */
    fun platformFor(tier: String?): PlatformTierConfig =
        PlatformConfiguration.load(source).resolve(tier)

    /** 归属某季节的二十四节气（农历时序）；季节物象组经 [presetFor] 联动。 */
    fun termsFor(season: Season): List<SolarTerm> = SolarTerm.termsFor(season)

    /**
     * 产只读快照：时刻 / 档位越界收束到最近合法值；选中对象原样携入。
     *
     * @param season 目标季节。
     * @param timeOfDay 当日时刻（0–24）；越界夹取，不抛异常。
     * @param zoomTier 缩放 LOD 档；负值收束到 0。
     * @param selectedObjectId 选中对象键；未选中传 null。
     */
    fun snapshot(
        season: Season,
        timeOfDay: Double = WorldSnapshot.DEFAULT_TIME_OF_DAY,
        zoomTier: Int = WorldSnapshot.DEFAULT_ZOOM_TIER,
        selectedObjectId: String? = null,
    ): WorldSnapshot {
        val clampedTime = timeOfDay.coerceIn(
            WorldSnapshot.MIN_TIME_OF_DAY,
            WorldSnapshot.MAX_TIME_OF_DAY,
        )
        val clampedZoom = zoomTier.coerceAtLeast(WorldSnapshot.DEFAULT_ZOOM_TIER)
        return WorldSnapshot(
            season = season,
            preset = presetFor(season),
            timeOfDay = clampedTime,
            zoomTier = clampedZoom,
            selectedObjectId = selectedObjectId,
        )
    }

    /** 默认快照：春季兜底季 + 正午 + 0 档；首屏 / 缺配置占位用。 */
    fun defaultSnapshot(): WorldSnapshot = snapshot(Season.SPRING)
}
