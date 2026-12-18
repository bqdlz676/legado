package io.legado.app.ui.map.build.kit

import io.legado.app.core.world.Season
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 放置器确定性与约束单测（MAP-BUILD-01 单 B）：同种子一致、不同种子可不同、
 * 数量上限、间距满足、季节 mask 过滤、规则模型分离、空块 / 空规则安全。
 * 纯 JVM，不引 Android / Compose。
 */
class FeaturePlacerTest {

    /** 同种子同块同季节：两次放置结果逐元素一致（确定性断言）。 */
    @Test
    fun sameSeedProducesIdenticalPlacement() {
        val a = FeaturePlacer.place(0, 0, 42L, Season.SPRING, FeatureRuleSet.defaults())
        val b = FeaturePlacer.place(0, 0, 42L, Season.SPRING, FeatureRuleSet.defaults())
        assertEquals(a, b)
        assertEquals(a.size, b.size)
        a.zip(b).forEach { (x, y) -> assertEquals(x.id, y.id) }
    }

    /** 不同种子不保证完全相同：多份输出不应全部雷同（PRNG 确实参与取舍）。 */
    @Test
    fun differentSeedsMayProduceDifferentPlacement() {
        val outs = listOf(1L, 2L, 3L).map {
            FeaturePlacer.place(0, 0, it, Season.SPRING, FeatureRuleSet.defaults())
        }
        assertFalse(outs[0] == outs[1] && outs[1] == outs[2])
    }

    /** 数量上限：每类不超过规则 maxPerChunk。 */
    @Test
    fun placementRespectsMaxPerChunk() {
        val rules = FeatureRuleSet(
            rules = listOf(
                FeatureRule(FeatureKind.VEGETATION, minSpacing = 1, maxPerChunk = 2, weight = 4, seasonMask = 0),
                FeatureRule(FeatureKind.LIGHT, minSpacing = 1, maxPerChunk = 0, weight = 3, seasonMask = 0),
                FeatureRule(FeatureKind.STONE_BRIDGE, minSpacing = 1, maxPerChunk = 0, weight = 2, seasonMask = 0),
                FeatureRule(FeatureKind.BUILDING_DENSITY, minSpacing = 1, maxPerChunk = 0, weight = 1, seasonMask = 0),
            ),
            degraded = false,
            warnings = emptyList(),
        )
        val placed = FeaturePlacer.place(5, -3, 7L, Season.AUTUMN, rules)
        val veg = placed.filter { it.kind == FeatureKind.VEGETATION }
        assertTrue(veg.size <= 2)
        assertTrue(placed.none { it.kind == FeatureKind.LIGHT })
    }

    /** 间距满足：同种类任意两实例曼哈顿距离 ≥ 规则 minSpacing。 */
    @Test
    fun placementRespectsMinSpacing() {
        val rules = FeatureRuleSet.defaults()
        val placed = FeaturePlacer.place(2, 4, 99L, Season.SUMMER, rules)
        rules.rules.forEach { rule ->
            val group = placed.filter { it.kind == rule.kind }
            group.forEachIndexed { i, a ->
                group.drop(i + 1).forEach { b ->
                    val dist = kotlin.math.abs(a.x - b.x) + kotlin.math.abs(a.z - b.z)
                    assertTrue("${rule.kind} 间距 $dist 应 ≥ ${rule.minSpacing}", dist >= rule.minSpacing)
                }
            }
        }
    }

    /** 季节 mask 过滤：仅冬季生效的规则，夏季不出特征，冬季正常出现。 */
    @Test
    fun seasonMaskFiltersRules() {
        // 冬季 ordinal = 3，掩码位 1 << 3 = 8；0 掩码表示四季通用。
        val winterOnly = FeatureRuleSet(
            rules = listOf(FeatureRule(FeatureKind.VEGETATION, 1, 6, 4, 8)),
            degraded = false,
            warnings = emptyList(),
        )
        assertTrue(FeaturePlacer.place(0, 0, 5L, Season.SUMMER, winterOnly).isEmpty())
        assertTrue(FeaturePlacer.place(0, 0, 5L, Season.WINTER, winterOnly).isNotEmpty())
    }

    /** 规则与模型分离：放置器只读规则集，跑完后规则列表内容不被改写。 */
    @Test
    fun plannerDoesNotMutateRuleSet() {
        val rules = FeatureRuleSet.defaults()
        val before = rules.rules.map { it.kind.wire to it.maxPerChunk }
        FeaturePlacer.place(1, 1, 11L, Season.SPRING, rules)
        FeaturePlacer.place(2, 2, 12L, Season.WINTER, rules)
        val after = rules.rules.map { it.kind.wire to it.maxPerChunk }
        assertEquals(before, after)
        assertNotNull(FeaturePlacer.modelFor(FeatureKind.LIGHT))
    }

    /** 空规则集安全返回空列表；空块坐标不抛异常。 */
    @Test
    fun emptyRulesAndEmptyChunkAreSafe() {
        val empty = FeatureRuleSet(emptyList(), degraded = true, warnings = emptyList())
        assertTrue(FeaturePlacer.place(0, 0, 1L, Season.SPRING, empty).isEmpty())
        assertTrue(FeaturePlacer.place(-1, -1, 1L, Season.WINTER, empty).isEmpty())
        val placed = FeaturePlacer.place(0, 0, 1L, Season.SPRING, FeatureRuleSet.defaults())
        placed.forEach {
            assertTrue(it.x in 0 until 16)
            assertTrue(it.z in 0 until 16)
        }
    }

    /** 输出稳定排序：权重降序，同权重按 id 升序。 */
    @Test
    fun outputIsStablySortedByWeightThenId() {
        val placed = FeaturePlacer.place(3, 7, 31L, Season.AUTUMN, FeatureRuleSet.defaults())
        val sorted = placed.sortedWith(
            compareByDescending<FeatureInstance> { it.weight }.thenBy { it.id },
        )
        assertEquals(placed, sorted)
    }
}
