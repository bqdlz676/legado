package io.legado.app.ui.map.build.kit

import io.legado.app.core.world.Season
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 变体规则表单测（MAP-BUILD-01 单 B）：季节→变体映射逐格、变体适用性表、回退确定性。
 * 纯 JVM，不引 Android / Compose。
 */
class VariantRulesTest {

    /** 季节→默认变体映射逐格锁定：春完好 / 夏苔痕 / 秋完好 / 冬雪覆。 */
    @Test
    fun seasonToVariantMappingEachCell() {
        assertEquals(BuildingStateVariant.INTACT, VariantRules.defaultFor(Season.SPRING))
        assertEquals(BuildingStateVariant.MOSSY, VariantRules.defaultFor(Season.SUMMER))
        assertEquals(BuildingStateVariant.INTACT, VariantRules.defaultFor(Season.AUTUMN))
        assertEquals(BuildingStateVariant.SNOW_COVERED, VariantRules.defaultFor(Season.WINTER))
    }

    /** 适用性表：屋顶 / 墙角 / 墙面四态齐全；走廊与入口连接件不适用雪覆。 */
    @Test
    fun variantApplicabilityTable() {
        ComponentKind.entries.filter {
            it == ComponentKind.ROOFT || it == ComponentKind.CORNER || it == ComponentKind.WALL
        }.forEach { kind ->
            BuildingStateVariant.entries.forEach { variant ->
                assertTrue("$kind 应适用 $variant", VariantRules.appliesTo(kind, variant))
            }
        }
        assertFalse(VariantRules.appliesTo(ComponentKind.CORRIDOR, BuildingStateVariant.SNOW_COVERED))
        assertFalse(VariantRules.appliesTo(ComponentKind.ENTRANCE_LINK, BuildingStateVariant.SNOW_COVERED))
        assertTrue(VariantRules.appliesTo(ComponentKind.CORRIDOR, BuildingStateVariant.INTACT))
        assertTrue(VariantRules.appliesTo(ComponentKind.CORRIDOR, BuildingStateVariant.DAMAGED))
        assertTrue(VariantRules.appliesTo(ComponentKind.CORRIDOR, BuildingStateVariant.MOSSY))
    }

    /** 回退确定性：冬默认雪覆不适用于走廊时，回退枚举序第一个适用态（完好）。 */
    @Test
    fun resolveFallsBackToApplicableVariant() {
        assertEquals(
            BuildingStateVariant.INTACT,
            VariantRules.resolve(Season.WINTER, ComponentKind.CORRIDOR),
        )
        assertEquals(
            BuildingStateVariant.SNOW_COVERED,
            VariantRules.resolve(Season.WINTER, ComponentKind.ROOFT),
        )
        assertEquals(
            BuildingStateVariant.MOSSY,
            VariantRules.resolve(Season.SUMMER, ComponentKind.ENTRANCE_LINK),
        )
    }

    /** 变体 wire 回解析：未知串回落 null，不穿透。 */
    @Test
    fun variantWireParseUnknownIsNull() {
        assertEquals(BuildingStateVariant.DAMAGED, BuildingStateVariant.fromWire("damaged"))
        assertNull(BuildingStateVariant.fromWire("rotted"))
        assertNull(BuildingStateVariant.fromWire(null))
    }
}
