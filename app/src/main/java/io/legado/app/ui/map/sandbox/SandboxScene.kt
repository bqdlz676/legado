package io.legado.app.ui.map.sandbox

/**
 * 沙盘场景聚合（纯 JVM，切片-06 §一~§四 + 性能硬上限表）。
 *
 * 持有势力 / 城池 / 河流 / 遗址 / 关隘 / 尾迹六类图层，按当前年代过滤，并把切片-06
 * 的性能配额（势力 ≤12、都城光柱 ≤8、光柱粒子 ≤96、河流 ≤8、标签 1 张 atlas、
 * draw call ≤20）在模型层就核算清楚；渲染层只取核算结果，不在绘制时再临时砍对象。
 *
 * 性能口径（2026-12-20 全量优化）：年代过滤结果、城池渲染表、光柱表、粒子预算、可见
 * 河流、势力贴地采样、河流贴地几何全部按 [year] 懒缓存。`year` 变化时一次性失效；
 * 渲染层每帧只读缓存，不再在 draw 里反复 filter/map/groupBy/associateWith。
 * 缓存列表/映射一律只读契约，调用方不得修改（修改请新建 scene 实例）。
 *
 * 边界兜底：任一图层为空都不抛异常，对应渲染 pass 跳过；年代未锚定时全部保留。
 */
class SandboxScene(
    val powers: PowerLayer,
    val cities: List<CityNode>,
    val rivers: List<RiverLine>,
    val sites: List<SitePin>,
    val chokes: List<ChokePoint>,
    val trails: List<MarchTrail>,
    /** 地形高度采样器；由壳层注入 DEM 实现，解码失败时注入 [TerrainElevation.Flat]。 */
    val elevation: TerrainElevation,
) {

    /** 当前锚定年代（公元前为负）；null 表示未锚定，图层不做年代过滤。 */
    var year: Int? = null
        set(value) {
            if (field != value) {
                field = value
                invalidateCaches()
            }
        }

    // ── 按年代失效的缓存（全部由 year 决定 + 固定 elevation 派生） ──
    private var cachedCityRender: List<CityRender>? = null
    private var cachedPillarCities: List<CityNode>? = null
    private var cachedCityIds: List<String>? = null
    private var cachedParticleBudget: Map<CityNode, Int>? = null
    private var cachedCityHeights: Map<CityNode, Double>? = null
    private var cachedPowers: List<PowerPolygon>? = null
    private var cachedPowerSurfaces: List<PowerSurfaceGeometry>? = null
    private var cachedRivers: List<RiverLine>? = null
    private var cachedRiverGeometry: List<RiverGeometry>? = null

    private fun invalidateCaches() {
        cachedCityRender = null
        cachedPillarCities = null
        cachedCityIds = null
        cachedParticleBudget = null
        cachedCityHeights = null
        cachedPowers = null
        cachedPowerSurfaces = null
        cachedRivers = null
        cachedRiverGeometry = null
    }

    // ── 势力图层 ──

    fun visiblePowers(): List<PowerPolygon> =
        cachedPowers ?: powers.visible(year).also { cachedPowers = it }

    /** 势力交界渐变配对（shader 2fps 流动的输入）。 */
    fun blendZones(): List<Pair<PowerPolygon, PowerPolygon>> = powers.blendZones(year)

    /** 势力贴地采样几何：每年代只按 elevation 采一次，绘制 pass 不再每帧逐顶点 heightAt。 */
    internal fun powerSurfaces(): List<PowerSurfaceGeometry> =
        cachedPowerSurfaces ?: visiblePowers().map { power ->
            PowerSurfaceGeometry(power, power.sampleSurface(elevation))
        }.also { cachedPowerSurfaces = it }

    // ── 城池图层 ──

    /** 城池渲染条目：[pillar] = true 竖立光柱；false 降级为地面亮点（关隘圆点 / 超额都城）。 */
    data class CityRender(val city: CityNode, val pillar: Boolean)

    fun cityRender(): List<CityRender> = cachedCityRender ?: run {
        val active = cities.filter { it.eraActive(year) }
        val capitals = active.filter { it.tier == CityTier.CAPITAL }
        val others = active.filter { it.tier != CityTier.CAPITAL }
        // 切片-06：同一时刻最多 8 根都城光柱，其余降级为亮点；郡邑 / 关隘本就不占都城配额。
        val withPillar = capitals.take(SandboxConfig.MAX_CAPITAL_PILLARS)
        val downgraded = capitals.drop(SandboxConfig.MAX_CAPITAL_PILLARS)
        val out = ArrayList<CityRender>(active.size)
        withPillar.forEach { out.add(CityRender(it, true)) }
        others.forEach { out.add(CityRender(it, false)) }
        downgraded.forEach { out.add(CityRender(it, false)) }
        out.also { cachedCityRender = it }
    }

    /** 全部可见城池 id（标签全集口径）：缓存一份，未压档绘制与 Fader 共用，不每帧 map。 */
    internal fun cityIds(): List<String> =
        cachedCityIds ?: cityRender().map { it.city.id }.also { cachedCityIds = it }

    /** 有光柱的城池（渲染光柱 mesh 用）。 */
    fun pillarCities(): List<CityNode> =
        cachedPillarCities ?: cityRender().filter { it.pillar }.map { it.city }
            .also { cachedPillarCities = it }

    /**
     * 单根光柱在 96 粒总预算内可分配的粒子数。
     * 先按原始 8-12 粒统计总量；超预算时按比例削减，优先保证每柱不下限 1 粒，
     * 避免极端数据下粒子总数冲破切片-06 上限。
     * 预算表按年代缓存：原实现每个都城每帧都调 pillarCities()+associateWith+sum。
     * 非光柱城池直接 0，不落进 coerceIn(1,..) 的兜底下限（旧实现超预算时会误发 1 粒）。
     */
    fun budgetedParticles(city: CityNode): Int {
        val budget = cachedParticleBudget ?: run {
            val raw = pillarCities().associateWith { it.particleCount() }
            val total = raw.values.sum()
            val map = HashMap<CityNode, Int>(raw.size * 2)
            if (total <= SandboxConfig.MAX_PILLAR_PARTICLES) {
                map.putAll(raw)
            } else {
                val scale = SandboxConfig.MAX_PILLAR_PARTICLES.toDouble() / total
                raw.forEach { (c, rawCount) ->
                    map[c] = (rawCount * scale).toInt()
                        .coerceIn(1, SandboxConfig.PILLAR_PARTICLES_MAX)
                }
            }
            map.also { cachedParticleBudget = it }
        }
        return budget[city] ?: 0
    }

    /**
     * 城池所在地的贴地高度（只取一次缓存）：绘制与点按命中共用，不再每帧/每点位 heightAt。
     * 采样异常 / 非有限 / 负值按 0 处理，与绘制层原兜底口径一致。
     */
    internal fun citySafeHeight(city: CityNode): Double {
        val map = cachedCityHeights ?: HashMap<CityNode, Double>(cities.size * 2).also {
            cities.forEach { c ->
                val h = try {
                    elevation.heightAt(c.lat, c.lng)
                } catch (_: Throwable) {
                    0.0
                }
                it[c] = if (h.isFinite()) h.coerceAtLeast(0.0) else 0.0
            }
            cachedCityHeights = it
        }
        return map[city] ?: 0.0
    }

    /** 标签 atlas 条目：全部城池竖排小字合进同一张纹理，行序即渲染排布顺序。 */
    fun labelAtlas(): List<LabelAtlasEntry> =
        cityRender().mapIndexed { index, render -> LabelAtlasEntry(render.city, index) }

    // ── 河流图层 ──

    fun visibleRivers(): List<RiverLine> = cachedRivers ?: run {
        val active = rivers.filter { it.eraActive(year) && it.isValid() }
        // 同名河（黄河三版改道）每代只选一条；选版规则见 [RiverLine.selectVersion]。
        val selected = active.groupBy { it.name }.values.mapNotNull {
            RiverLine.selectVersion(it, year)
        }
        selected.take(SandboxConfig.MAX_RIVERS).also { cachedRivers = it }
    }

    /** 河流贴地几何（样条点 + 流向箭头）：按年代只算一次，绘制 pass 不再每帧采样高程。 */
    internal fun riverGeometry(): List<RiverGeometry> = cachedRiverGeometry ?: run {
        val out = ArrayList<RiverGeometry>(visibleRivers().size)
        visibleRivers().forEach { river ->
            val (ground, flow) = RiverGrounding.groundAndAnchors(river, elevation)
            if (ground.size >= 2) out.add(RiverGeometry(river, ground, flow))
        }
        out.also { cachedRiverGeometry = it }
    }

    // ── 叠加图层 ──

    fun visibleSites(): List<SitePin> = sites

    fun visibleChokes(): List<ChokePoint> = chokes

    fun visibleTrails(): List<MarchTrail> = trails

    // ── 性能核算 ──

    /**
     * draw call 估算：势力色块 / 光柱 / 河流各占 1 次；遗址方钉、关隘暗红短线同为
     * 同色同宽小图元，各自整批合批 1 次；标签 atlas 合批 1 次；尾迹逐条计。
     * 关隘短线若逐条计会把种子场景顶破 ≤20 红线，故与方钉走同一合批口径。
     * 超出 [SandboxConfig.MAX_DRAW_CALLS] 时渲染层按势力 → 河流 → 尾迹顺序降配合批；
     * 模型层只如实上报，不偷偷改数据。
     */
    fun estimateDrawCalls(): Int {
        var calls = 0
        calls += visiblePowers().size
        calls += pillarCities().size
        calls += visibleRivers().size
        calls += visibleTrails().size
        if (visibleChokes().isNotEmpty()) calls += 1 // 关隘短线合批
        calls += 1 // 遗址方钉合批
        calls += SandboxConfig.LABEL_ATLAS_COUNT // 标签 atlas 合批
        return calls
    }

    /** 是否超出 draw call 红线（供单测 / 渲染层降级判断）。 */
    fun overDrawCallBudget(): Boolean = estimateDrawCalls() > SandboxConfig.MAX_DRAW_CALLS

    /** 雾气起始距离（世界单位）：地形边缘 260 单位处开始起雾。 */
    val fogStartUnits: Double get() = SandboxConfig.FOG_START_UNITS
}

/** 势力贴地几何缓存条目：power 与原可见顺序一致，surface 已含逐顶点高度。 */
internal class PowerSurfaceGeometry(
    val power: PowerPolygon,
    val surface: List<SurfacePoint>,
)

/** 河流贴地几何缓存条目：ground 与 flow 一次性从同一 elevation 采样，绘制只做投影。 */
internal class RiverGeometry(
    val river: RiverLine,
    val ground: List<GroundSample>,
    val flow: List<FlowAnchor>,
)