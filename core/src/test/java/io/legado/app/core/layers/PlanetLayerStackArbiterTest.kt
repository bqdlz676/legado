package io.legado.app.core.layers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * [PlanetLayerStackArbiter] 图层栈叠放与 draw call 预算裁决单测（纯 JVM，只用 org.junit）。
 * 锁定切片-20:64 势力三档透明度、:65 渐变上邻、:67–69 光柱/光针/atlas、:71–73 标签
 * 密度、:75–76 河流、:78–81 路线、:110–111 LOD 预算、:43 暗半球单次合成；覆盖全关 /
 * 全开 / LOD 缺失 / 距离 0 / 单价缺层 / 预算 0 / 透明度越界 / 选中保护 / 遮挡消费 /
 * 阶梯次序 / 确定性稳定序。每条用例标注「改坏哪条生产规则会让它红」。
 */
class PlanetLayerStackArbiterTest {

    private fun toggles(enabled: Boolean = true) =
        PlanetLayerId.entries.associateWith { LayerToggle(enabled) }

    private fun costs(vararg extra: Pair<PlanetLayerId, Int>) =
        PlanetLayerId.entries.associateWith { 1 }.toMutableMap().apply { putAll(extra.toMap()) }

    private fun input(
        toggles: Map<PlanetLayerId, LayerToggle> = toggles(),
        faction: TerritoryFaction? = TerritoryFaction.OWN,
        borderSegments: Int = 3,
        lod: ArbiterLod? = ArbiterLod.LOD3,
        cameraDistance: Double = 0.5,
        backlit: Boolean = false,
        selection: Selection? = null,
        occlusion: Map<PlanetLayerId, Boolean> = emptyMap(),
        unitCost: Map<PlanetLayerId, Int> = costs(),
        budget: Int? = null,
    ): ArbiterInput = ArbiterInput(
        toggles, faction, borderSegments, lod, cameraDistance, backlit,
        selection, occlusion, unitCost, budget,
    )

    private fun adjudicate(arg: ArbiterInput) = PlanetLayerStackArbiter.adjudicate(arg)

    private fun asInsufficient(v: StackVerdict): String {
        assertTrue("应 InsufficientData，实得 $v", v is StackVerdict.InsufficientData)
        return (v as StackVerdict.InsufficientData).reason
    }

    private fun asUnacceptable(v: StackVerdict): String {
        assertTrue("应 Unacceptable，实得 $v", v is StackVerdict.Unacceptable)
        return (v as StackVerdict.Unacceptable).reason
    }

    private fun asInfeasible(v: StackVerdict): String {
        assertTrue("应 Infeasible，实得 $v", v is StackVerdict.Infeasible)
        return (v as StackVerdict.Infeasible).reason
    }

    private fun asDegraded(v: StackVerdict): List<DegradationStep> {
        assertTrue("应 Degraded，实得 $v", v is StackVerdict.Degraded)
        return (v as StackVerdict.Degraded).steps
    }

    /** 全关：结论正常、合计 0、十二层全部剔除。 */
    @Test
    fun allOff_normal_zeroCalls() {
        val d = adjudicate(input(toggles = toggles(enabled = false)))
        assertTrue(d.verdict is StackVerdict.Normal)
        assertEquals(0, d.totalDrawCalls)
        assertEquals(12, d.layers.size)
        assertTrue(d.layers.all { it.dropped && it.drawCallCost == 0 && it.opacity == 0.0 })
    }

    /** 全开 LOD3：输出层序与固定 zOrder 枚举一一对应。 */
    @Test
    fun allOnLod3_orderMatchesFixedEnum() {
        assertEquals(PlanetLayerId.entries.toList(), adjudicate(input()).layers.map { it.id })
    }

    /** 十二层 zOrder 严格递增，杜绝连续同序。 */
    @Test
    fun zOrdersStrictlyIncreasing() {
        val orders = adjudicate(input()).layers.map { it.zOrder }
        for (i in 1 until orders.size) assertEquals(orders[i - 1] + 1, orders[i])
    }

    /** 入参 Map 遍历次序打乱，输出层序不变（层序是唯一事实源）。 */
    @Test
    fun shuffledInputOrder_sameLayerSequence() {
        val shuffled = toggles().toList().reversed().toMap()
        assertEquals(
            adjudicate(input()).layers.map { it.id },
            adjudicate(input(toggles = shuffled)).layers.map { it.id },
        )
    }

    /** LOD 档缺失：数据不足，不兜底成默认档。 */
    @Test
    fun missingLod_insufficientData() {
        assertTrue(asInsufficient(adjudicate(input(lod = null)).verdict).contains("LOD"))
    }

    /** 相机距离为 0：数据不足。 */
    @Test
    fun cameraDistanceZero_insufficientData() {
        assertTrue(asInsufficient(adjudicate(input(cameraDistance = 0.0)).verdict).contains("相机距离"))
    }

    /** 开启层缺单价：数据不足，不臆造单价。 */
    @Test
    fun missingUnitCost_insufficientData() {
        val cost = costs().toMutableMap().apply { remove(PlanetLayerId.RIVER) }
        assertTrue(asInsufficient(adjudicate(input(unitCost = cost)).verdict).contains("单价表缺层"))
    }

    /** 预算为 0 且有层开启：超预算不可解。 */
    @Test
    fun budgetZero_withAnyOn_infeasible() {
        assertTrue(asInfeasible(adjudicate(input(budget = 0)).verdict).contains("超预算"))
    }

    /** 势力面透明度 1.2：不可受理，不静默夹取到 1.0。 */
    @Test
    fun territoryOpacityOverOne_unacceptable() {
        val t = toggles() + (PlanetLayerId.TERRITORY to LayerToggle(true, 1.2))
        assertTrue(asUnacceptable(adjudicate(input(toggles = t)).verdict).contains("0,1"))
    }

    /** 势力面透明度 -0.1：不可受理。 */
    @Test
    fun territoryOpacityNegative_unacceptable() {
        val t = toggles() + (PlanetLayerId.TERRITORY to LayerToggle(true, -0.1))
        assertTrue(asUnacceptable(adjudicate(input(toggles = t)).verdict).contains("0,1"))
    }

    /** 己方势力面不透明度 0.12（切片-20:64）。 */
    @Test
    fun factionOwnOpacity_is012() {
        val layer = adjudicate(input(faction = TerritoryFaction.OWN)).layers
            .first { it.id == PlanetLayerId.TERRITORY }
        assertEquals(0.12, layer.opacity, 1e-9)
    }

    /** 敌方势力面不透明度 0.10（切片-20:64）。 */
    @Test
    fun factionEnemyOpacity_is010() {
        val layer = adjudicate(input(faction = TerritoryFaction.ENEMY)).layers
            .first { it.id == PlanetLayerId.TERRITORY }
        assertEquals(0.10, layer.opacity, 1e-9)
    }

    /** 盟友势力面不透明度 0.08（切片-20:64）。 */
    @Test
    fun factionAllyOpacity_is008() {
        val layer = adjudicate(input(faction = TerritoryFaction.ALLY)).layers
            .first { it.id == PlanetLayerId.TERRITORY }
        assertEquals(0.08, layer.opacity, 1e-9)
    }

    /** 势力面开启且有交界边段：渐变存在。 */
    @Test
    fun gradientPresent_whenTerritoryOnWithBorder() {
        assertTrue(adjudicate(input()).gradientPresent)
    }

    /** 势力面关闭：渐变不叠加。 */
    @Test
    fun gradientAbsent_whenTerritoryOff() {
        val t = toggles() + (PlanetLayerId.TERRITORY to LayerToggle(false))
        assertFalse(adjudicate(input(toggles = t)).gradientPresent)
    }

    /** 渐变紧邻势力面之上：zOrder 6 = 势力面 5 + 1。 */
    @Test
    fun gradientAdjacentAboveTerritory() {
        val d = adjudicate(input())
        val territory = d.layers.first { it.id == PlanetLayerId.TERRITORY }
        val gradient = d.layers.first { it.id == PlanetLayerId.TERRITORY_GRADIENT }
        assertEquals(territory.zOrder + 1, gradient.zOrder)
    }

    /** 标签 atlas 位于河流 / 势力面 / 光柱 / 光针全部世界几何之上。 */
    @Test
    fun atlasAboveAllWorldGeometry() {
        val d = adjudicate(input())
        val atlas = d.layers.first { it.id == PlanetLayerId.LABEL_ATLAS }
        listOf(
            PlanetLayerId.RIVER, PlanetLayerId.TERRITORY,
            PlanetLayerId.CITY_PILLAR, PlanetLayerId.PLACE_NEEDLE,
        ).forEach { below -> assertTrue(atlas.zOrder > d.layers.first { it.id == below }.zOrder) }
    }

    /** 背向太阳：暗半球单次合成标识置位。 */
    @Test
    fun backlit_nightCompositeOnceTrue() {
        assertTrue(adjudicate(input(backlit = true)).nightCompositeOnce)
    }

    /** 朝向太阳：夜间合成分支未启用。 */
    @Test
    fun frontlit_nightCompositeOnceFalse() {
        assertFalse(adjudicate(input(backlit = false)).nightCompositeOnce)
    }

    /** 远距（>3R）：标签密度仅都城恒显。 */
    @Test
    fun farDistance_labelDensityCapitalConstant() {
        assertEquals(LabelDensity.CAPITAL_CONSTANT, adjudicate(input(cameraDistance = 5.0)).labelDensity)
    }

    /** 近距（≤1R）：标签全量档。 */
    @Test
    fun nearDistance_labelDensityFullDense() {
        assertEquals(LabelDensity.FULL_DENSE, adjudicate(input(cameraDistance = 0.5)).labelDensity)
    }

    /** 中距（1R–3R）：一般地名浮出档。 */
    @Test
    fun midDistance_labelDensityOrdinaryFloat() {
        assertEquals(LabelDensity.ORDINARY_FLOAT, adjudicate(input(cameraDistance = 2.0)).labelDensity)
    }

    /** 超预算降级：阶梯第一步恒为远距标签淡出。 */
    @Test
    fun overBudget_firstStepIsFarLabelFade() {
        val steps = asDegraded(adjudicate(input(unitCost = costs(PlanetLayerId.RIVER to 8), budget = 10)).verdict)
        assertEquals(DegradationStep.FAR_LABEL_FADE, steps.first())
    }

    /** 降级阶梯次序固定：标签淡出 → 粒子收束 → 河流关闭。 */
    @Test
    fun ladderOrderIsFixed() {
        val steps = asDegraded(adjudicate(input(unitCost = costs(PlanetLayerId.RIVER to 8), budget = 10)).verdict)
        assertEquals(
            listOf(DegradationStep.FAR_LABEL_FADE, DegradationStep.PARTICLE_TRIM, DegradationStep.RIVER_DROP),
            steps,
        )
    }

    /** 河流被阶梯剔除时，剔除原因落「超预算降级」。 */
    @Test
    fun riverDroppedReason_recordedAfterDegradation() {
        val d = adjudicate(input(unitCost = costs(PlanetLayerId.RIVER to 8), budget = 10))
        val river = d.layers.first { it.id == PlanetLayerId.RIVER }
        assertTrue(river.dropped)
        assertEquals("超预算降级：河流层关闭", river.dropReason)
    }

    /** 阶梯用尽仍超预算：不可解。 */
    @Test
    fun ladderExhausted_stillOver_infeasible() {
        assertTrue(asInfeasible(adjudicate(input(budget = 0)).verdict).isNotEmpty())
    }

    /** 选中势力面：降级阶梯不得剔除选中层。 */
    @Test
    fun selectedLayerProtectedFromDrop() {
        val d = adjudicate(input(budget = 0, selection = Selection(SelectionKind.TERRITORY, "qin")))
        assertFalse(d.layers.first { it.id == PlanetLayerId.TERRITORY }.dropped)
    }

    /** 选中光针：其标签不受地形遮挡布尔压制，强制可见。 */
    @Test
    fun selectedLabelOverridesOcclusion() {
        val d = adjudicate(
            input(
                occlusion = mapOf(PlanetLayerId.LABEL_ATLAS to true),
                selection = Selection(SelectionKind.PLACE_NEEDLE, "luoyang"),
            ),
        )
        assertFalse(d.layers.first { it.id == PlanetLayerId.LABEL_ATLAS }.occluded)
    }

    /** 遮挡布尔由上层输入，本件只消费：河流遮挡位如实回显。 */
    @Test
    fun occlusionFlagConsumedFromInput() {
        val d = adjudicate(input(occlusion = mapOf(PlanetLayerId.RIVER to true)))
        assertTrue(d.layers.first { it.id == PlanetLayerId.RIVER }.occluded)
    }

    /** 势力面开启但阵营缺失：数据不足。 */
    @Test
    fun territoryMissingFaction_insufficientData() {
        assertTrue(asInsufficient(adjudicate(input(faction = null)).verdict).contains("阵营"))
    }

    /** 合计 draw call = 保留层单价之和。 */
    @Test
    fun totalDrawCallsEqualsSumOfKeptCosts() {
        val cost = costs(PlanetLayerId.RIVER to 4, PlanetLayerId.MARCH_ROUTE to 3)
        val d = adjudicate(input(unitCost = cost))
        assertEquals(d.layers.filter { !it.dropped }.sumOf { it.drawCallCost }, d.totalDrawCalls)
    }

    /** 所有输出层不透明度落在 [0,1]，无静默夹取痕迹。 */
    @Test
    fun outputOpacitiesAllWithinZeroOne() {
        adjudicate(input()).layers.forEach { assertTrue(it.opacity in 0.0..1.0) }
    }

    /** LOD0 默认预算上限 10（切片-20:110）。 */
    @Test
    fun lod0DefaultBudget_isTen() {
        assertEquals(10, adjudicate(input(lod = ArbiterLod.LOD0)).budget)
    }

    /** LOD3 默认预算上限 18（切片-20:111）。 */
    @Test
    fun lod3DefaultBudget_isEighteen() {
        assertEquals(18, adjudicate(input(lod = ArbiterLod.LOD3)).budget)
    }

    /** 预算为负：不可受理。 */
    @Test
    fun negativeBudget_unacceptable() {
        asUnacceptable(adjudicate(input(budget = -1)).verdict)
    }

    /** 渐变开关显式关闭：即使势力面与边段在，渐变也不叠加。 */
    @Test
    fun gradientOff_whenToggleDisabled() {
        val t = toggles() + (PlanetLayerId.TERRITORY_GRADIENT to LayerToggle(false))
        assertFalse(adjudicate(input(toggles = t)).gradientPresent)
    }

    /** 未超预算：结论正常，无已应用降级步。 */
    @Test
    fun withinBudget_noAppliedSteps() {
        val d = adjudicate(input())
        assertTrue(d.verdict is StackVerdict.Normal)
        assertTrue(d.appliedSteps.isEmpty())
        assertFalse(d.overBudget)
    }
}
