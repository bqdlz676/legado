package io.legado.app.ui.map.build

import io.legado.app.core.world.Season
import io.legado.app.ui.map.build.kit.BuildingKit
import io.legado.app.ui.map.build.kit.BuildingStateVariant
import io.legado.app.ui.map.build.kit.ComponentKind
import io.legado.app.ui.map.build.kit.FeatureInstance
import io.legado.app.ui.map.build.kit.FeatureKind
import io.legado.app.ui.map.build.kit.FeaturePlacer
import io.legado.app.ui.map.build.kit.FeatureRuleSet
import io.legado.app.ui.map.build.kit.Footprint
import io.legado.app.ui.map.build.kit.VariantRules

/**
 * 单座落地建筑实例（MAP-BUILD-01 单 C）：组件目录项 + 季节解析出的状态变体 + 块内格坐标。
 *
 * 全 val 不可变；variant 可为 null（规则表无适用变体时），由宿主侧兜底完好态，本件不强解。
 */
data class BuildingInstance(
    val componentId: String,
    val kind: ComponentKind,
    val footprint: Footprint,
    val variant: BuildingStateVariant?,
    val x: Int,
    val z: Int,
    val slot: Int,
)

/**
 * 特征与结构阶段产物：特征实例表 + 建筑实例表 + 规则集健康度留痕。
 *
 * 两表均按固定序排列（特征由放置器稳定排序；建筑按格坐标、组件 id、序号排序），
 * 同种子同坐标同季节两次产物逐元素一致，可直接比较摘要。
 */
data class FeatureBuildingResult(
    val features: List<FeatureInstance>,
    val buildings: List<BuildingInstance>,
    val degraded: Boolean,
    val warnings: List<String>,
) {

    /** 跨运行稳定的结果摘要键：特征与建筑逐件拼接，遍历序不参与哈希。 */
    fun summaryKey(): String {
        val f = features.joinToString(",") { "${it.id}@${it.x}:${it.z}" }
        val b = buildings.joinToString(",") {
            "${it.componentId}@${it.x}:${it.z}:${it.variant?.wire ?: "none"}"
        }
        return "f[$f];b[$b]"
    }
}

/**
 * 特征与结构阶段（纯函数，MAP-BUILD-01 单 C）。
 *
 * 衔接单 B 的 kit：[FeaturePlacer] 放特征；[BuildingKit] 取组件目录，[VariantRules] 按季节
 * 解析落地变体。本阶段不复制 kit 语义、不另造放置器；规则集缺省回落 [FeatureRuleSet.defaults]，
 * 解析健康度（degraded / warnings）原样透出。空规则、空块、未知 id、越界坐标全部安全收口，不抛穿透。
 */
object FeatureBuildingStage {

    /** 区块网格边长（格），与放置器口径一致；建筑坐标落在此区间内。 */
    private const val CHUNK_SIZE = 16

    /**
     * 阶段入口：主种子 + 块坐标 + 季节 + 规则集。
     *
     * @param rules 规则集；为 null 时回落内置默认集。解析失败的规则集已由 [FeatureRuleSet.parse]
     * 置 degraded 并带 warnings，本阶段原样透出，不再二次兜底。
     */
    fun build(seed: Long, coord: ChunkCoord, season: Season, rules: FeatureRuleSet?): FeatureBuildingResult {
        val safeRules = rules ?: FeatureRuleSet.defaults()
        val features = FeaturePlacer.place(coord.x, coord.z, seed, season, safeRules)

        val prng = DeterministicRng(
            seed xor coord.x.toLong() xor (coord.z.toLong() shl 16) xor season.ordinal.toLong(),
        )
        val buildings = placeBuildings(prng, season, safeRules)

        return FeatureBuildingResult(
            features = features,
            buildings = buildings,
            degraded = safeRules.degraded,
            warnings = safeRules.warnings,
        )
    }

    /**
     * 建筑布置：数量取建筑密度规则的单块上限；目录为空或无密度规则时不落建筑。
     * 组件按目录稳定序轮转选取，变体按季节加组件类型经规则表解析，坐标钳入块内网格。
     */
    private fun placeBuildings(
        prng: DeterministicRng,
        season: Season,
        rules: FeatureRuleSet,
    ): List<BuildingInstance> {
        val catalog = BuildingKit.components
        val densityCap = rules.rules
            .firstOrNull { it.kind == FeatureKind.BUILDING_DENSITY }
            ?.maxPerChunk ?: 0
        val count = densityCap.coerceIn(0, catalog.size * 2)
        if (catalog.isEmpty() || count == 0) return emptyList()

        val out = mutableListOf<BuildingInstance>()
        repeat(count) { slot ->
            val component = catalog[slot % catalog.size]
            val variant = VariantRules.resolve(season, component.kind)
            out.add(
                BuildingInstance(
                    componentId = component.id,
                    kind = component.kind,
                    footprint = component.footprint,
                    variant = variant,
                    x = clampCell(prng.nextInt(CHUNK_SIZE)),
                    z = clampCell(prng.nextInt(CHUNK_SIZE)),
                    slot = slot,
                ),
            )
        }
        out.sortWith(compareBy({ it.x }, { it.z }, { it.componentId }, { it.slot }))
        return out
    }

    /** 格坐标钳入 [0, CHUNK_SIZE - 1]；越界输入不抛、不落块外。 */
    private fun clampCell(value: Int): Int = value.coerceIn(0, CHUNK_SIZE - 1)

    /**
     * 装配为管线阶段条目：捕获季节与规则集，条目签名与既有 [StageEntry] 一致；
     * 种子从管线块级 RNG 派生，同块同序，确定性不依赖跨块状态。
     */
    fun entry(season: Season, rules: FeatureRuleSet): StageEntry =
        { _: StageArtifact?, coord: ChunkCoord, rng: DeterministicRng ->
            val result = build(rng.nextLong(), coord, season, rules)
            toArtifact(result, coord)
        }

    /** 结果转阶段产物：计数令牌稳定可哈希；令牌表非空以通过管线合法性校验。 */
    internal fun toArtifact(result: FeatureBuildingResult, coord: ChunkCoord): StageArtifact {
        val tokens = linkedMapOf<String, Long>()
        tokens["features"] = result.features.size.toLong()
        tokens["buildings"] = result.buildings.size.toLong()
        FeatureKind.entries.forEach { kind ->
            tokens[kind.wire] = result.features.count { it.kind == kind }.toLong()
        }
        tokens["variantSnow"] = result.buildings
            .count { it.variant == BuildingStateVariant.SNOW_COVERED }.toLong()
        tokens["variantIntact"] = result.buildings
            .count { it.variant == BuildingStateVariant.INTACT }.toLong()
        tokens["degraded"] = if (result.degraded) 1L else 0L
        val note = "features=${result.features.size}, buildings=${result.buildings.size}@${coord.summaryKey}"
        return StageArtifact(Stage.FEATURES_STRUCTURES, tokens, note)
    }
}
