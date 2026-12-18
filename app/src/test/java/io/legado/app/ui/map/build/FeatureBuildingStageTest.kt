package io.legado.app.ui.map.build

import io.legado.app.core.world.Season
import io.legado.app.ui.map.build.kit.BuildingStateVariant
import io.legado.app.ui.map.build.kit.ComponentKind
import io.legado.app.ui.map.build.kit.FeatureKind
import io.legado.app.ui.map.build.kit.FeatureRule
import io.legado.app.ui.map.build.kit.FeatureRuleSet
import io.legado.app.ui.map.build.kit.VariantRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 特征与结构阶段单测（MAP-BUILD-01 单 C）：确定性、季节变体、数量上限、坏规则回落、
 * 空输入安全、管线端到端、摘要随种子季节变化、极端坐标安全、坏块隔离。纯 JVM，不引 Android / Compose。
 */
class FeatureBuildingStageTest {

    private val defaultRules: FeatureRuleSet get() = FeatureRuleSet.defaults()

    /** 每类特征上限统一为 [cap] 的保守规则集，四季通用。 */
    private fun cappedRules(cap: Int): FeatureRuleSet = FeatureRuleSet(
        rules = FeatureKind.entries.map {
            FeatureRule(kind = it, minSpacing = 0, maxPerChunk = cap, weight = 1, seasonMask = 0)
        },
        degraded = false,
        warnings = emptyList(),
    )

    @Test
    fun `same seed coord and season produce identical result`() {
        val a = FeatureBuildingStage.build(7L, ChunkCoord(2, 3), Season.SPRING, defaultRules)
        val b = FeatureBuildingStage.build(7L, ChunkCoord(2, 3), Season.SPRING, defaultRules)
        assertEquals(a.features, b.features)
        assertEquals(a.buildings, b.buildings)
        assertEquals(a.summaryKey(), b.summaryKey())
    }

    @Test
    fun `spring and winter resolve different variants`() {
        val spring = FeatureBuildingStage.build(2026L, ChunkCoord(0, 0), Season.SPRING, defaultRules)
        val winter = FeatureBuildingStage.build(2026L, ChunkCoord(0, 0), Season.WINTER, defaultRules)

        assertTrue(spring.buildings.isNotEmpty())
        assertTrue(winter.buildings.isNotEmpty())
        assertTrue(spring.buildings.all { it.variant == BuildingStateVariant.INTACT })
        assertTrue(winter.buildings.any { it.variant == BuildingStateVariant.SNOW_COVERED })

        // 规则表直查：屋顶春完好、冬雪覆，逐格锁定。
        assertEquals(BuildingStateVariant.INTACT, VariantRules.resolve(Season.SPRING, ComponentKind.ROOFT))
        assertEquals(BuildingStateVariant.SNOW_COVERED, VariantRules.resolve(Season.WINTER, ComponentKind.ROOFT))
    }

    @Test
    fun `feature count respects maxPerChunk`() {
        val rules = cappedRules(1)
        val result = FeatureBuildingStage.build(11L, ChunkCoord(1, 1), Season.SUMMER, rules)
        FeatureKind.entries.forEach { kind ->
            assertTrue(result.features.count { it.kind == kind } <= 1)
        }
    }

    @Test
    fun `broken rule json falls back to defaults with degraded surfaced`() {
        val rules = FeatureRuleSet.parse("{not json")
        assertTrue(rules.degraded)
        assertTrue(rules.warnings.isNotEmpty())

        val result = FeatureBuildingStage.build(4L, ChunkCoord(0, 0), Season.SPRING, rules)
        assertTrue(result.degraded)
        assertEquals(rules.warnings, result.warnings)
        assertTrue(result.features.isNotEmpty())
    }

    @Test
    fun `empty rules and null rules are safe`() {
        val emptyRules = FeatureRuleSet(rules = emptyList(), degraded = false, warnings = emptyList())
        val empty = FeatureBuildingStage.build(1L, ChunkCoord(0, 0), Season.SPRING, emptyRules)
        assertTrue(empty.features.isEmpty())
        assertTrue(empty.buildings.isEmpty())

        val nullRules = FeatureBuildingStage.build(1L, ChunkCoord(0, 0), Season.SPRING, null)
        assertFalse(nullRules.features.isEmpty())
        assertFalse(nullRules.buildings.isEmpty())
    }

    @Test
    fun `pipeline end to end contains features and buildings`() {
        val pipeline = SceneGenPipeline()
        val result = pipeline.generate(2026L, listOf(ChunkCoord(0, 0), ChunkCoord(1, 1))) as SceneResult.Generated
        result.okChunks.forEach { chunk ->
            val stage = chunk.stages.first { it.stage == Stage.FEATURES_STRUCTURES }
            assertTrue(stage.tokens.getValue("features") > 0)
            assertTrue(stage.tokens.getValue("buildings") > 0)
        }
    }

    @Test
    fun `summary changes with seed and season`() {
        val springA = FeatureBuildingStage.build(1L, ChunkCoord(0, 0), Season.SPRING, defaultRules).summaryKey()
        val springB = FeatureBuildingStage.build(99L, ChunkCoord(0, 0), Season.SPRING, defaultRules).summaryKey()
        val winter = FeatureBuildingStage.build(1L, ChunkCoord(0, 0), Season.WINTER, defaultRules).summaryKey()
        assertNotEquals(springA, springB)
        assertNotEquals(springA, winter)
    }

    @Test
    fun `extreme coordinates are safe and clamped`() {
        val result = FeatureBuildingStage.build(
            seed = Long.MAX_VALUE,
            coord = ChunkCoord(Int.MAX_VALUE, Int.MIN_VALUE),
            season = Season.WINTER,
            rules = defaultRules,
        )
        result.features.forEach {
            assertTrue(it.x in 0 until 16)
            assertTrue(it.z in 0 until 16)
        }
        result.buildings.forEach {
            assertTrue(it.x in 0 until 16)
            assertTrue(it.z in 0 until 16)
        }
    }

    @Test
    fun `faulty chunk isolated while others stay ok`() {
        val faulty = setOf(ChunkCoord(1, 0))
        val pipeline = SceneGenPipeline(chunkFault = { it in faulty })
        val result = pipeline.generate(8L, listOf(ChunkCoord(0, 0), ChunkCoord(1, 0))) as SceneResult.Generated
        val byKey = result.artifacts.associateBy { it.coord.summaryKey }
        assertEquals(ChunkState.Failed, byKey["1:0"]!!.state)
        assertEquals(ChunkState.Ok, byKey["0:0"]!!.state)
    }
}
