package io.legado.app.core.world

import io.legado.app.core.data.source.AssetSource

/**
 * 世界状态服务（纯 JVM 内核，零平台依赖）：从资产源装载季节预设，产出只读快照。
 *
 * 为什么归 core：状态口径与渲染 / 规则 / 卡片解耦；本件不 import `android.*`、
 * `androidx.*`、`io.legado.app.ui.*`（纯度闸 `data_scripts/check-core-purity.py` 机械判红），
 * 装配层（app）注入 [AssetSource] 供数，内核不直读 AssetManager。
 *
 * 范围边界：季节 / biome / 平台预设与节气联动（MAP-SEASON-01）经 presetFor/biomeFor/
 * platformFor/termsFor 同源取数；天气只携枚举口径；不直接编造渲染着色。
 *
 * 不变量（与渲染取数同源口，单测逐条断言）：
 * 1. 同一快照多次读取逐字段一致（不可变，无回写通道）；
 * 2. 缺预设 / 缺字段 / 读取异常回落内置默认，不抛穿透、不留空白态；
 * 3. `fog_end > fog_start`；`timeOfDay ∈ [0, 24]`；`zoomTier ≥ 0`；
 * 4. 状态只能经 [update] 单向换代，新快照版本号递增，旧快照不被回写。
 */
class WorldStateService(
    private val source: AssetSource,
) {

    /** 当前持有的最新快照；@Volatile 保证装配层读到的引用不被指令重排。 */
    @Volatile
    private var current: WorldSnapshot = buildSnapshot(
        season = Season.SPRING,
        weather = Weather.CLEAR,
        timeOfDay = WorldSnapshot.DEFAULT_TIME_OF_DAY,
        zoomTier = WorldSnapshot.DEFAULT_ZOOM_TIER,
        selectedObjectId = null,
        version = 0,
    )

    /**
     * 按季节取预设；缺件 / 畸形 / 读取异常回落内置兜底，字段再逐字段回落默认。
     * 渲染与规则都必须经此口取数，不各自直读资产文件，保证同源。
     */
    fun presetFor(season: Season): SeasonPreset =
        runCatching { SeasonPreset.load(source, season) }.getOrDefault(SeasonPreset.FALLBACK)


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
     * 产只读快照（纯工厂口，不改动服务持有的当前快照）：时刻 / 档位越界收束到合法值。
     *
     * @param season 目标季节。
     * @param timeOfDay 当日时刻（0–24）；越界夹取，不抛异常。
     * @param zoomTier 缩放 LOD 档；负值收束到 0。
     * @param selectedObjectId 选中对象键；未选中传 null。
     * @param weather 天气；缺省晴，畸形串在枚举侧回落。
     */
    fun snapshot(
        season: Season,
        timeOfDay: Double = WorldSnapshot.DEFAULT_TIME_OF_DAY,
        zoomTier: Int = WorldSnapshot.DEFAULT_ZOOM_TIER,
        selectedObjectId: String? = null,
        weather: Weather = WorldSnapshot.DEFAULT_WEATHER,
    ): WorldSnapshot = buildSnapshot(
        season = season,
        weather = weather,
        timeOfDay = timeOfDay,
        zoomTier = zoomTier,
        selectedObjectId = selectedObjectId,
        version = 0,
    )

    /**
     * 只读读取入口：返回当前快照。读取异常 / 快照缺失时回落内置默认快照（kill switch），
     * 绝不抛异常穿透、不留空白态。
     */
    fun currentSnapshot(): WorldSnapshot =
        runCatching { current }.getOrElse { defaultSnapshot() }

    /**
     * 单向更新：按入参产出新的不可变快照，版本号在当前版本上递增一档并替换持有值。
     * 旧快照引用不受影响（不可变）；消费方下次经 [currentSnapshot] 读到换代后的快照。
     *
     * @param season 目标季节。
     * @param weather 天气；缺省晴。
     * @param timeOfDay 当日时刻（0–24）；越界夹取。
     * @param zoomTier 缩放 LOD 档；负值收束到 0。
     * @param selectedObjectId 选中对象键；未选中传 null。
     */
    fun update(
        season: Season,
        weather: Weather = Weather.CLEAR,
        timeOfDay: Double = WorldSnapshot.DEFAULT_TIME_OF_DAY,
        zoomTier: Int = WorldSnapshot.DEFAULT_ZOOM_TIER,
        selectedObjectId: String? = null,
    ): WorldSnapshot {
        val next = buildSnapshot(
            season = season,
            weather = weather,
            timeOfDay = timeOfDay,
            zoomTier = zoomTier,
            selectedObjectId = selectedObjectId,
            version = current.version + 1,
        )
        current = next
        return next
    }

    /** 默认快照：春季兜底季 + 晴 + 正午 + 0 档；首屏 / 缺配置占位用。 */
    fun defaultSnapshot(): WorldSnapshot = snapshot(Season.SPRING)

    /** 内部构造侧：时刻 / 档位收束到合法区间，预设读取异常回落内置兜底。 */
    private fun buildSnapshot(
        season: Season,
        weather: Weather,
        timeOfDay: Double,
        zoomTier: Int,
        selectedObjectId: String?,
        version: Int,
    ): WorldSnapshot {
        val clampedTime = timeOfDay.coerceIn(
            WorldSnapshot.MIN_TIME_OF_DAY,
            WorldSnapshot.MAX_TIME_OF_DAY,
        )
        val clampedZoom = zoomTier.coerceAtLeast(WorldSnapshot.DEFAULT_ZOOM_TIER)
        val preset = runCatching { SeasonPreset.load(source, season) }
            .getOrDefault(SeasonPreset.FALLBACK)
        return WorldSnapshot(
            season = season,
            preset = preset,
            timeOfDay = clampedTime,
            zoomTier = clampedZoom,
            selectedObjectId = selectedObjectId,
            weather = weather,
            version = version,
        )
    }
}
