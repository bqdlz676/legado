package io.legado.app.core.sheet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 半屏卡片三档高度吸附器单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 屏高固定 1000px：低档 350 / 中档 550 / 高档 800 / 全屏 1000（比例见 [SheetTier]）。
 * 断言全部针对真实档位与数值：落点档位、吸附后高度、档位目标高、贴合标记、可否上拖；
 * 不写恒真断言，高度断言一律带 delta。
 */
class SheetHeightSnapperTest {

    private companion object {
        const val SCREEN = 1000.0
        const val EPS = 1e-6
        const val LOW_TARGET = 350.0
        const val MID_TARGET = 550.0
        const val HIGH_TARGET = 800.0
        const val FULL_TARGET = 1000.0
    }

    /** 构造默认请求：内容最小可行高 600px（两行各 300），处于中/高档之间，不触发贴合与超屏。 */
    private fun request(
        screen: Double = SCREEN,
        current: Double = MID_TARGET,
        delta: Double = 0.0,
        velocity: Double = 0.0,
        lines: List<Double> = listOf(300.0, 300.0),
    ) = SnapRequest(
        screenHeight = screen,
        currentHeight = current,
        dragDelta = delta,
        velocityPxPerSec = velocity,
        contentLineHeights = lines,
    )

    private fun snapped(outcome: SnapOutcome): SnapOutcome.Snapped =
        outcome as SnapOutcome.Snapped

    @Test
    fun `snap near low tier rests at low`() {
        // ① 当前高贴近低档、静止松手 → 落低档，可继续上拖。
        val outcome = SheetHeightSnapper.snap(request(current = LOW_TARGET))
        val result = snapped(outcome)

        assertEquals("落点档位为 LOW", SheetTier.LOW, result.tier)
        assertEquals("吸附后高度等于低档目标高", LOW_TARGET, result.snappedHeight, EPS)
        assertEquals("档位目标高等于低档比例值", LOW_TARGET, result.targetHeight, EPS)
        assertFalse("低档未贴合内容", result.contentFitted)
        assertTrue("低档仍可上拖", result.canDragUp)
    }

    @Test
    fun `snap near mid tier rests at mid`() {
        // ② 当前高贴近中档、静止松手 → 落中档。
        val outcome = SheetHeightSnapper.snap(request(current = MID_TARGET))
        val result = snapped(outcome)

        assertEquals("落点档位为 MID", SheetTier.MID, result.tier)
        assertEquals("吸附后高度等于中档目标高", MID_TARGET, result.snappedHeight, EPS)
        assertEquals("档位目标高等于中档比例值", MID_TARGET, result.targetHeight, EPS)
        assertTrue("中档仍可上拖", result.canDragUp)
    }

    @Test
    fun `snap near high tier rests at high`() {
        // ③ 当前高贴近高档、静止松手 → 落高档，尚未全屏仍可上拖。
        // 内容行高合计 ≥ 高档目标高，不触发贴合下沉；高档贴合下沉由「content shorter than high tier」用例覆盖。
        val outcome = SheetHeightSnapper.snap(request(current = HIGH_TARGET, lines = listOf(400.0, 400.0)))
        val result = snapped(outcome)

        assertEquals("落点档位为 HIGH", SheetTier.HIGH, result.tier)
        assertEquals("吸附后高度等于高档目标高", HIGH_TARGET, result.snappedHeight, EPS)
        assertEquals("档位目标高等于高档比例值", HIGH_TARGET, result.targetHeight, EPS)
        assertTrue("高档仍可上拖", result.canDragUp)
    }

    @Test
    fun `snap at fullscreen rests at full tier`() {
        // ④ 当前高贴整屏、静止松手 → 落全屏档，不可再上拖。
        val outcome = SheetHeightSnapper.snap(request(current = FULL_TARGET))
        val result = snapped(outcome)

        assertEquals("落点档位为 FULL", SheetTier.FULL, result.tier)
        assertEquals("吸附后高度等于整屏", FULL_TARGET, result.snappedHeight, EPS)
        assertEquals("全屏目标高等于屏高", FULL_TARGET, result.targetHeight, EPS)
        assertFalse("全屏档不可再上拖", result.canDragUp)
    }

    @Test
    fun `strong upward fling jumps one tier above nearest`() {
        // ⑤ 抛掷语义：低档附近快速上抛 → 跳过就近档，落到上一档（中档）。
        val outcome = SheetHeightSnapper.snap(
            request(current = LOW_TARGET, delta = 20.0, velocity = 600.0),
        )
        val result = snapped(outcome)

        assertEquals("上抛跳档落到 MID", SheetTier.MID, result.tier)
        assertEquals("吸附高度为中档目标高", MID_TARGET, result.snappedHeight, EPS)
    }

    @Test
    fun `strong downward fling jumps one tier below nearest`() {
        // ⑥ 抛掷语义：中档附近快速下甩 → 落到下一档（低档）。
        val outcome = SheetHeightSnapper.snap(
            request(current = MID_TARGET, delta = -20.0, velocity = -600.0),
        )
        val result = snapped(outcome)

        assertEquals("下甩跳档落到 LOW", SheetTier.LOW, result.tier)
        assertEquals("吸附高度为低档目标高", LOW_TARGET, result.snappedHeight, EPS)
    }

    @Test
    fun `content shorter than mid tier fits to content height`() {
        // ⑦ 内容最小可行高 450px 小于中档 550 → 降到内容高并标贴合内容，目标高仍记中档原值。
        val outcome = SheetHeightSnapper.snap(
            request(current = MID_TARGET, lines = listOf(450.0)),
        )
        val result = snapped(outcome)

        assertEquals("落点档位仍为 MID", SheetTier.MID, result.tier)
        assertEquals("贴合后高度等于内容高", 450.0, result.snappedHeight, EPS)
        assertEquals("档位目标高未被贴合改写", MID_TARGET, result.targetHeight, EPS)
        assertTrue("标记为贴合内容", result.contentFitted)
    }

    @Test
    fun `content shorter than low tier floors at low target`() {
        // ⑧ 内容最小可行高 200px 低于低档 350 → 托底低档，不得低于低档高。
        val outcome = SheetHeightSnapper.snap(
            request(current = 500.0, lines = listOf(200.0)),
        )
        val result = snapped(outcome)

        assertEquals("落点档位为 LOW", SheetTier.LOW, result.tier)
        assertTrue("贴合高度不得低于低档目标高", result.snappedHeight >= LOW_TARGET - EPS)
        assertEquals("托底后高度等于低档目标高", LOW_TARGET, result.snappedHeight, EPS)
        assertFalse("未触发内容贴合标记", result.contentFitted)
    }

    @Test
    fun `non positive screen height is screen invalid`() {
        // ⑨ 屏高为 0 → 屏高非法态，不出档位。
        val outcome = SheetHeightSnapper.snap(request(screen = 0.0))

        assertTrue("屏高 0 判为 ScreenHeightInvalid", outcome is SnapOutcome.ScreenHeightInvalid)
    }

    @Test
    fun `nan drag delta is input invalid`() {
        // ⑩ 拖动增量为 NaN → 增量非法态，记录字段名与原值。
        val outcome = SheetHeightSnapper.snap(request(delta = Double.NaN))

        assertTrue("NaN 增量判为 InputInvalid", outcome is SnapOutcome.InputInvalid)
        val invalid = outcome as SnapOutcome.InputInvalid
        assertEquals("非法字段名为 dragDelta", "dragDelta", invalid.field)
        assertTrue("原值保留 NaN", invalid.rawValue.isNaN())
    }

    @Test
    fun `content taller than screen reports over screen with excess`() {
        // ⑪ 内容最小可行高 1200px 超过屏高 1000 → 内容超屏态并给超出量 200。
        val outcome = SheetHeightSnapper.snap(request(lines = listOf(600.0, 600.0)))

        assertTrue("超屏判为 ContentOverScreen", outcome is SnapOutcome.ContentOverScreen)
        val over = outcome as SnapOutcome.ContentOverScreen
        assertEquals("内容最小高为两行之和", 1200.0, over.contentMinHeight, EPS)
        assertEquals("屏高保留原值", SCREEN, over.screenHeight, EPS)
        assertEquals("超出量为 200px", 200.0, over.excess, EPS)
    }

    @Test
    fun `current height above screen is tier missing`() {
        // ⑫ 当前高 1200 超出屏高 → 档位缺失态，回传当前高。
        val outcome = SheetHeightSnapper.snap(request(current = 1200.0))

        assertTrue("越界高判为 TierMissing", outcome is SnapOutcome.TierMissing)
        val missing = outcome as SnapOutcome.TierMissing
        assertEquals("缺失态回传当前高", 1200.0, missing.currentHeight, EPS)
    }

    @Test
    fun `already at top still dragging up reports at top`() {
        // ⑬ 已贴全屏仍向上拖 + 上抛 → 已到顶态，不再上移。
        val outcome = SheetHeightSnapper.snap(
            request(current = FULL_TARGET, delta = 50.0, velocity = 120.0),
        )

        assertTrue("到顶仍上拖判为 AlreadyAtTop", outcome is SnapOutcome.AlreadyAtTop)
    }

    @Test
    fun `same input produces identical outcome twice`() {
        // ⑭ 确定性：纯函数同输入两次调用，结论逐字段相等。
        val req = request(current = HIGH_TARGET, delta = 10.0, velocity = 80.0)
        val first = SheetHeightSnapper.snap(req)
        val second = SheetHeightSnapper.snap(req)

        assertEquals("两次调用结论必须一致", first, second)
    }

    @Test
    fun `infinite drag delta is input invalid`() {
        // ⑮ 拖动增量为 +Inf → 增量非法态，不做夹持兜底。
        val outcome = SheetHeightSnapper.snap(request(delta = Double.POSITIVE_INFINITY))

        assertTrue("Inf 增量判为 InputInvalid", outcome is SnapOutcome.InputInvalid)
        val invalid = outcome as SnapOutcome.InputInvalid
        assertEquals("非法字段名为 dragDelta", "dragDelta", invalid.field)
        assertTrue("原值保留 Inf", invalid.rawValue.isInfinite())
    }

    @Test
    fun `velocity equal to threshold does not fling`() {
        // ⑯ 速度恰等于阈值（严格大于才抛掷）→ 不走跳档，就近吸附低档。
        val outcome = SheetHeightSnapper.snap(
            request(current = LOW_TARGET, velocity = SheetHeightSnapper.FLING_VELOCITY_PX_PER_SEC),
        )
        val result = snapped(outcome)

        assertEquals("阈值边界不抛掷，落点仍为 LOW", SheetTier.LOW, result.tier)
        assertEquals("吸附高度为低档目标高", LOW_TARGET, result.snappedHeight, EPS)
    }

    @Test
    fun `upward drag prefers candidate above current height`() {
        // ⑰ 上拖方向一致：当前 450 位于低/中之间，优先取不低于当前高的最近档（中档）。
        val outcome = SheetHeightSnapper.snap(request(current = 450.0, delta = 30.0))
        val result = snapped(outcome)

        assertEquals("上拖吸附到 MID", SheetTier.MID, result.tier)
        assertEquals("吸附高度为中档目标高", MID_TARGET, result.snappedHeight, EPS)
    }

    @Test
    fun `downward drag prefers candidate below current height`() {
        // ⑱ 下拖方向一致：当前 450 位于低/中之间，优先取不高于当前高的最近档（低档）。
        val outcome = SheetHeightSnapper.snap(request(current = 450.0, delta = -30.0))
        val result = snapped(outcome)

        assertEquals("下拖吸附到 LOW", SheetTier.LOW, result.tier)
        assertEquals("吸附高度为低档目标高", LOW_TARGET, result.snappedHeight, EPS)
    }

    @Test
    fun `content shorter than high tier fits but stays above low`() {
        // ⑲ 内容 700px 小于高档 800 → 高档贴合内容高 700，且仍不低于低档 350。
        val outcome = SheetHeightSnapper.snap(
            request(current = HIGH_TARGET, lines = listOf(700.0)),
        )
        val result = snapped(outcome)

        assertEquals("落点档位为 HIGH", SheetTier.HIGH, result.tier)
        assertEquals("贴合后高度等于内容高", 700.0, result.snappedHeight, EPS)
        assertTrue("贴合高度不低于低档", result.snappedHeight >= LOW_TARGET - EPS)
        assertTrue("标记为贴合内容", result.contentFitted)
    }

    @Test
    fun `nan velocity is input invalid`() {
        // ⑳ 抛掷速度为 NaN 同样属非法输入 → 增量非法态，不静默按 0 速度处理。
        val outcome = SheetHeightSnapper.snap(request(velocity = Double.NaN))

        assertTrue("NaN 速度判为 InputInvalid", outcome is SnapOutcome.InputInvalid)
        val invalid = outcome as SnapOutcome.InputInvalid
        assertEquals("非法字段名为 velocityPxPerSec", "velocityPxPerSec", invalid.field)
        assertTrue("原值保留 NaN", invalid.rawValue.isNaN())
    }
}
