package io.legado.app.ui.map.build.kit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 规则集 JSON 解析单测（MAP-BUILD-01 单 B）：成功解析、坏 JSON / 缺字段 / 未知枚举回落。
 * 纯 JVM，不引 Android / Compose。
 */
class FeatureRulesTest {

    private val goodJson = """
        {
          "rules": [
            {"kind": "vegetation", "minSpacing": 3, "maxPerChunk": 5, "weight": 4, "seasonMask": 0},
            {"kind": "light", "minSpacing": 2, "maxPerChunk": 3, "weight": 3, "seasonMask": 8}
          ]
        }
    """.trimIndent()

    /** 合法 JSON 解析成功：规则数、字段、权重、掩码逐字保留，degraded 为假。 */
    @Test
    fun parseValidJsonSucceeds() {
        val set = FeatureRuleSet.parse(goodJson)
        assertFalse(set.degraded)
        assertEquals(2, set.rules.size)
        val veg = set.rules.first { it.kind == FeatureKind.VEGETATION }
        assertEquals(3, veg.minSpacing)
        assertEquals(5, veg.maxPerChunk)
        assertEquals(4, veg.weight)
        assertEquals(0, veg.seasonMask)
        val light = set.rules.first { it.kind == FeatureKind.LIGHT }
        assertEquals(8, light.seasonMask)
    }

    /** 坏 JSON 回落内置默认规则集，置 degraded，不抛异常。 */
    @Test
    fun brokenJsonFallsBackToDefaults() {
        val set = FeatureRuleSet.parse("{not a json")
        assertTrue(set.degraded)
        assertEquals(FeatureRuleSet.defaults().rules.size, set.rules.size)
        assertTrue(set.warnings.isNotEmpty())
    }

    /** 空 / 空白 JSON 同样回落默认规则集。 */
    @Test
    fun blankJsonFallsBackToDefaults() {
        assertTrue(FeatureRuleSet.parse("").degraded)
        assertTrue(FeatureRuleSet.parse(null).degraded)
        assertTrue(FeatureRuleSet.parse("   ").degraded)
    }

    /** 缺字段规则给保守默认值：间距 1、上限 4、权重 1、掩码 0。 */
    @Test
    fun missingFieldsUseConservativeDefaults() {
        val set = FeatureRuleSet.parse("""{"rules":[{"kind":"vegetation"}]}""")
        assertFalse(set.degraded)
        assertEquals(1, set.rules.size)
        val rule = set.rules.first()
        assertEquals(1, rule.minSpacing)
        assertEquals(4, rule.maxPerChunk)
        assertEquals(1, rule.weight)
        assertEquals(0, rule.seasonMask)
    }

    /** 未知种类枚举：该条剔除并留 warning，其余合法规则照常入库，不崩。 */
    @Test
    fun unknownEnumRuleIsExcludedWithWarning() {
        val set = FeatureRuleSet.parse(
            """{"rules":[{"kind":"dragon"},{"kind":"stone_bridge"}]}""",
        )
        assertEquals(1, set.rules.size)
        assertEquals(FeatureKind.STONE_BRIDGE, set.rules.first().kind)
        assertTrue(set.warnings.any { it.contains("dragon") })
    }

    /** 全规则失效（空数组 / 全未知）回落默认规则集并置 degraded。 */
    @Test
    fun allInvalidRulesFallBackToDefaults() {
        val set = FeatureRuleSet.parse("""{"rules":[{"kind":"ghost"}]}""")
        assertTrue(set.degraded)
        assertEquals(FeatureRuleSet.defaults().rules.size, set.rules.size)
    }

    /** 根节点不是对象（数组 / 标量）回落默认规则集。 */
    @Test
    fun nonObjectRootFallsBackToDefaults() {
        assertTrue(FeatureRuleSet.parse("[1, 2, 3]").degraded)
        assertTrue(FeatureRuleSet.parse("42").degraded)
    }
}
