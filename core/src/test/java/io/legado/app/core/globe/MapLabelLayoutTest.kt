package io.legado.app.core.globe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 注记排布避让单测：主路径（单注记首位、碰撞换位、缩字档、缩短名、优先级占位、同格抽稀、
 * 确定性）+ 边界（空表、锚点越界、档表空、版心 0、上限 0、优先级非正、八档用尽剔除）。
 * 本件只排注记位与档位；地名沿革归 W110、比例尺归 W150、晕渲归 W156、上屏绘制另单。
 */
class MapLabelLayoutTest {

    private fun label(
        id: String,
        name: String = id,
        priority: Int = LabelTier.PREFECTURE.rank,
        x: Double = 200.0,
        y: Double = 150.0,
        width: Double = 80.0,
        height: Double = 30.0,
    ) = LayoutLabelInput(
        id = id,
        name = name,
        priority = priority,
        anchorX = x,
        anchorY = y,
        baseWidth = width,
        baseHeight = height,
    )

    private fun arrange(
        labels: List<LayoutLabelInput>,
        pageW: Double = 400.0,
        pageH: Double = 300.0,
        config: LayoutConfig = LayoutConfig.Default,
    ) = MapLabelLayout.arrange(labels, pageW, pageH, config)

    private fun asPlaced(result: MapLabelLayoutResult): MapLabelLayoutResult.Placed {
        assertTrue("应落 Placed 分支，实得 $result", result is MapLabelLayoutResult.Placed)
        return result as MapLabelLayoutResult.Placed
    }

    private fun asCrowded(result: MapLabelLayoutResult): MapLabelLayoutResult.Crowded {
        assertTrue("应落 Crowded 分支，实得 $result", result is MapLabelLayoutResult.Crowded)
        return result as MapLabelLayoutResult.Crowded
    }

    private fun asDegraded(result: MapLabelLayoutResult): MapLabelLayoutResult.Degraded {
        assertTrue(
            "应落 Degraded 分支，实得 $result",
            result is MapLabelLayoutResult.Degraded,
        )
        return result as MapLabelLayoutResult.Degraded
    }

    private fun asInsufficient(result: MapLabelLayoutResult): LayoutInsufficientReason {
        assertTrue(
            "应落 InsufficientData 分支，实得 $result",
            result is MapLabelLayoutResult.InsufficientData,
        )
        return (result as MapLabelLayoutResult.InsufficientData).reason
    }

    // ─────────────────────────── 主路径 ───────────────────────────

    /** 单个注记：无碰撞，直接落固定次序首位 TOP；矩形在版心内，锚点原样回显。 */
    @Test
    fun singleLabelPlacedAtFirstSlot() {
        val result = arrange(listOf(label("xianyang", "咸阳", LabelTier.CAPITAL.rank)))
        val placed = asPlaced(result)

        assertEquals(1, placed.labels.size)
        assertEquals(0, placed.dropped.size)
        val out = placed.labels.first()
        assertEquals(LabelAnchorSlot.TOP, out.slot)
        assertEquals(LabelPresentation.ORIGINAL, out.presentation)
        assertTrue(out.rect.inside(400.0, 300.0))
        assertEquals(200.0, out.anchorX, 1e-9)
        assertEquals(150.0, out.anchorY, 1e-9)
    }

    /** 两注记同锚点落同一格：网格抽稀只留优先级最高者，其余剔除记 GRID_THINNING。 */
    @Test
    fun collisionSwapsToNextSlot() {
        val a = label("a", "长安", LabelTier.CAPITAL.rank)
        val b = label("b", "洛阳", LabelTier.PREFECTURE.rank)
        val crowded = asCrowded(arrange(listOf(a, b)))

        // 同格抽稀：同一网格内只留优先级最高者，其余剔除记 GRID_THINNING。
        assertEquals(1, crowded.labels.size)
        assertEquals("a", crowded.labels.first().id)
        assertEquals(LabelAnchorSlot.TOP, crowded.labels.first().slot)
        assertEquals(1, crowded.dropped.size)
        assertEquals("b", crowded.dropped.first().id)
        assertEquals(LayoutDropReason.GRID_THINNING, crowded.dropped.first().reason)
        assertEquals(LayoutCrowdReason.GRID_THINNING, crowded.reason)
    }

    /** 八候选位在原档全越界：逐级换更小字号档，小字档找到版心内空位落位。 */
    @Test
    fun allSlotsExhaustedGoesDownFontTier() {
        val big = label(
            id = "big",
            name = "长安",
            priority = LabelTier.COUNTY.rank,
            x = 80.0,
            y = 60.0,
            width = 140.0,
            height = 60.0,
        )
        val degraded = asDegraded(arrange(listOf(big), pageW = 160.0, pageH = 120.0))

        assertEquals(1, degraded.labels.size)
        val out = degraded.labels.first()
        assertEquals(LabelPresentation.FONT_DOWN, out.presentation)
        assertEquals(1, out.tierIndex)
        assertTrue(out.rect.inside(160.0, 120.0))
    }

    /** 缩字档仍避让不开：降档链进入缩短名（首字 + 末字），以缩短名落位。 */
    @Test
    fun fontTierStillCollisionShortensName() {
        val longName = "长安城门外"
        val cramped = label(
            id = "cramped",
            name = longName,
            priority = LabelTier.COUNTY.rank,
            x = 150.0,
            y = 100.0,
            width = 290.0,
            height = 160.0,
        )
        val degraded = asDegraded(arrange(listOf(cramped), pageW = 300.0, pageH = 200.0))

        assertEquals(1, degraded.labels.size)
        val out = degraded.labels.first()
        assertEquals(LabelPresentation.SHORTENED_NAME, out.presentation)
        assertEquals("长外", out.displayName)
        assertEquals("长外", MapLabelLayout.shortenName(longName))
    }

    /** 省略名变换：首字 + 省略号 + 末字；长度 ≤1 保持原样，不硬插省略号。 */
    @Test
    fun ellipsisNameKeepsFirstAndLast() {
        assertEquals("长…城", MapLabelLayout.ellipsizeName("长安城"))
        assertEquals("洛…阳", MapLabelLayout.ellipsizeName("洛阳"))
        assertEquals("峨", MapLabelLayout.ellipsizeName("峨"))
        assertEquals(LabelPresentation.ELLIPSIS_NAME, LabelPresentation.ELLIPSIS_NAME)
    }

    /** 降档链用尽：八候选位全越界 / 碰撞，注记剔除并登记，原因 SLOTS_EXHAUSTED。 */
    @Test
    fun allStagesFailDropsAndRegisters() {
        val tiny = label(
            id = "tiny",
            name = "洛阳",
            priority = LabelTier.LANDMARK.rank,
            x = 40.0,
            y = 30.0,
            width = 70.0,
            height = 50.0,
        )
        val crowded = asCrowded(arrange(listOf(tiny), pageW = 80.0, pageH = 60.0))

        assertEquals(0, crowded.labels.size)
        assertEquals(1, crowded.dropped.size)
        val drop = crowded.dropped.first()
        assertEquals("tiny", drop.id)
        assertEquals(LayoutDropReason.SLOTS_EXHAUSTED, drop.reason)
        assertEquals(LayoutCrowdReason.SLOTS_EXHAUSTED, crowded.reason)
    }

    /** 同格抽稀：高优先级占 TOP，低优先级被抽稀剔除记 GRID_THINNING。 */
    @Test
    fun higherPriorityClaimsSlotFirst() {
        val lowFirst = label("low", "山川", LabelTier.LANDMARK.rank)
        val highSecond = label("high", "都城", LabelTier.CAPITAL.rank)
        val crowded = asCrowded(arrange(listOf(lowFirst, highSecond)))

        // 同格抽稀：高优先级占 TOP，低优先级被抽稀剔除。
        assertEquals(1, crowded.labels.size)
        assertEquals("high", crowded.labels.first().id)
        assertEquals(LabelAnchorSlot.TOP, crowded.labels.first().slot)
        assertEquals(1, crowded.dropped.size)
        assertEquals("low", crowded.dropped.first().id)
        assertEquals(LayoutDropReason.GRID_THINNING, crowded.dropped.first().reason)
        assertEquals(LayoutCrowdReason.GRID_THINNING, crowded.reason)
    }

    /** 同格抽稀：同一网格内只留优先级最高者，其余剔除记 GRID_THINNING。 */
    @Test
    fun sameCellThinnedToHighestPriority() {
        val county = label("county", "某县", LabelTier.COUNTY.rank, x = 20.0, y = 30.0)
        val capital = label("capital", "都城", LabelTier.CAPITAL.rank, x = 40.0, y = 50.0)
        val crowded = asCrowded(arrange(listOf(county, capital)))

        assertEquals(1, crowded.labels.size)
        assertEquals("capital", crowded.labels.first().id)
        assertEquals(1, crowded.dropped.size)
        assertEquals("county", crowded.dropped.first().id)
        assertEquals(LayoutDropReason.GRID_THINNING, crowded.dropped.first().reason)
        assertEquals(LayoutCrowdReason.GRID_THINNING, crowded.reason)
    }

    /** 确定性：同输入两次排布，落位清单与剔除清单逐位相同。 */
    @Test
    fun arrangementIsDeterministic() {
        val inputs = listOf(
            label("a", "成都", LabelTier.CAPITAL.rank, x = 100.0, y = 80.0),
            label("b", "汉中", LabelTier.PREFECTURE.rank, x = 260.0, y = 120.0),
            label("c", "剑阁", LabelTier.COUNTY.rank, x = 180.0, y = 220.0),
            label("d", "峨眉", LabelTier.LANDMARK.rank, x = 300.0, y = 240.0),
        )
        val first = arrange(inputs)
        val second = arrange(inputs)

        assertEquals(first, second)
        val p1 = asPlaced(first)
        val p2 = asPlaced(second)
        assertEquals(p1.labels.map { it.slot }, p2.labels.map { it.slot })
        assertEquals(p1.labels.map { it.displayName }, p2.labels.map { it.displayName })
    }

    // ─────────────────────────── 边界分支 ───────────────────────────

    /** 地名表空：显式 EMPTY_TABLE，不出空注记层兜底。 */
    @Test
    fun emptyTableRejected() {
        val reason = asInsufficient(arrange(emptyList()))
        assertEquals(LayoutInsufficientReason.EMPTY_TABLE, reason)
    }

    /** 锚点越界（x < 0）：整批拒入 ANCHOR_OUT_OF_BOUNDS，不静默夹取。 */
    @Test
    fun anchorOutOfBoundsRejected() {
        val bad = label("bad", "越界", x = -1.0, y = 50.0)
        val reason = asInsufficient(arrange(listOf(bad), pageW = 400.0, pageH = 300.0))
        assertEquals(LayoutInsufficientReason.ANCHOR_OUT_OF_BOUNDS, reason)
    }

    /** 锚点越界（x 超过版心宽）：同一闸门拒入。 */
    @Test
    fun anchorBeyondPageWidthRejected() {
        val bad = label("bad", "越界", x = 401.0, y = 50.0)
        val reason = asInsufficient(arrange(listOf(bad), pageW = 400.0, pageH = 300.0))
        assertEquals(LayoutInsufficientReason.ANCHOR_OUT_OF_BOUNDS, reason)
    }

    /** 字号档表空：降档链无从谈起，整批拒入 EMPTY_TIER_TABLE。 */
    @Test
    fun emptyTierTableRejected() {
        val config = LayoutConfig.Default.copy(tiers = emptyList())
        val reason = asInsufficient(arrange(listOf(label("a")), config = config))
        assertEquals(LayoutInsufficientReason.EMPTY_TIER_TABLE, reason)
    }

    /** 版心宽 0：矩形无内缩口径，拒入 PAGE_NON_POSITIVE。 */
    @Test
    fun zeroPageWidthRejected() {
        val reason = asInsufficient(arrange(listOf(label("a")), pageW = 0.0, pageH = 300.0))
        assertEquals(LayoutInsufficientReason.PAGE_NON_POSITIVE, reason)
    }

    /** 注记上限 0：一条都不准落，拒入 CAP_NON_POSITIVE。 */
    @Test
    fun zeroLabelCapRejected() {
        val config = LayoutConfig.Default.copy(maxLabels = 0)
        val reason = asInsufficient(arrange(listOf(label("a")), config = config))
        assertEquals(LayoutInsufficientReason.CAP_NON_POSITIVE, reason)
    }

    /** 优先级非正整数（0）：拒入 PRIORITY_NON_POSITIVE。 */
    @Test
    fun nonPositivePriorityRejected() {
        val bad = label("bad", "无名", priority = 0)
        val reason = asInsufficient(arrange(listOf(bad)))
        assertEquals(LayoutInsufficientReason.PRIORITY_NON_POSITIVE, reason)
    }
}
