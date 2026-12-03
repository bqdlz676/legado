package io.legado.app.core.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [InkBrushState] 封闭档模型与事件契约回归 pin 测试（纯 JVM，只用 org.junit，
 * 不引 Android / androidx / io.legado.app.ui.* 类型）。
 *
 * 〔定位〕既有 [InkBrushSelectorTest] 与 WB206 [InkPinBrushWidthContractTest] 已钉住选择器
 * 各裁决分支的行为；本件只钉既有测试未显式断言的模型口径：档位条目字段回带、三态结论字段
 * 不变量、拒绝原因码封闭集、事件字段语义与拒绝态定位说明非空。沿用既有实现，不新增口径；
 * 不引入新语义，只钉既有行为（W22）。每条断言注释回源源码行号。
 *
 * 被 pin 源码：core/src/main/java/io/legado/app/core/ink/InkBrushState.kt
 *
 * 单测只写不跑，留 B 段云端 CI 执行。
 */
class InkPin2BrushStateContractTest {

    /** 线宽 Double 比对容差。 */
    private val delta = 1e-6

    /** 默认夹具：规格六色档表。 */
    private val defaultTable: List<InkBrushTier> = InkBrushDefaults.DEFAULT_TABLE

    // ---- 档位条目模型 ----

    /**
     * 档位条目三字段逐项回带，同字段条目数据类相等。
     * 改坏条目不可变性或字段映射（序号 / 宽 / 色键串位）会让字段断言红。
     */
    @Test
    fun `档位条目序号线宽色键逐项回带`() {
        // 被 pin：InkBrushState.kt:29-33 InkBrushTier(index, width, colorKey) 三字段绑定。
        val first = InkBrushTier(index = 0, width = InkBrushDefaults.MIN_WIDTH, colorKey = "朱砂")
        val second = InkBrushTier(index = 0, width = InkBrushDefaults.MIN_WIDTH, colorKey = "朱砂")
        assertEquals(0, first.index)
        assertEquals(InkBrushDefaults.MIN_WIDTH, first.width, delta)
        assertEquals("朱砂", first.colorKey)
        assertEquals(first, second)
    }

    // ---- 三态结论字段不变量 ----

    /**
     * Selected 态携带命中档位与生效宽，生效宽落在 [MIN_WIDTH, MAX_WIDTH] 闭区间内。
     * 改坏生效宽选取（误用档位默认宽或覆盖宽丢字段）会让宽值 / 区间断言红。
     */
    @Test
    fun `Selected 态档位与生效宽回带且宽在闭区间内`() {
        // 被 pin：InkBrushState.kt:136-139 Selected(tier, width)；:131-135 宽值在闭区间内。
        val state = InkBrushSelector.select(2, requestedWidth = 5.0, table = defaultTable)
        assertTrue(state is InkBrushState.Selected)
        val selected = state as InkBrushState.Selected
        assertEquals(2, selected.tier.index)
        assertEquals("花青", selected.tier.colorKey)
        assertEquals(5.0, selected.width, delta)
        assertTrue("生效宽不应低于下限", selected.width >= InkBrushDefaults.MIN_WIDTH - delta)
        assertTrue("生效宽不应高于上限", selected.width <= InkBrushDefaults.MAX_WIDTH + delta)
    }

    /**
     * Clamped 态回带夹取前原值，生效宽等于下限，档位条目不变。
     * 改坏夹取留痕（丢原值或把生效宽写成请求宽）会让原值 / 生效宽断言红。
     */
    @Test
    fun `Clamped 态回带原值且生效宽为下限`() {
        // 被 pin：InkBrushState.kt:149-153 Clamped(tier, originalWidth, effectiveWidth)；
        // :121-127 低于下限显式夹到下限并回带原值。
        val state = InkBrushSelector.select(1, requestedWidth = 1.0, table = defaultTable)
        assertTrue(state is InkBrushState.Clamped)
        val clamped = state as InkBrushState.Clamped
        assertEquals(1, clamped.tier.index)
        assertEquals(1.0, clamped.originalWidth, delta)
        assertEquals(InkBrushDefaults.MIN_WIDTH, clamped.effectiveWidth, delta)
        assertTrue("原值应低于下限", clamped.originalWidth < InkBrushDefaults.MIN_WIDTH)
    }

    /**
     * Rejected 态携带原因码、非空定位说明与被拒序号；明细不允许空白占位。
     * 改坏拒绝留痕（吞掉 detail 或不回显序号）会让明细 / 序号断言红。
     */
    @Test
    fun `Rejected 态原因码明细非空并回显序号`() {
        // 被 pin：InkBrushState.kt:162-166 Rejected(reason, detail, requestedIndex)；
        // :75-79 UNKNOWN_TIER 未命中回显请求序号。
        val state = InkBrushSelector.select(99, table = defaultTable)
        assertTrue(state is InkBrushState.Rejected)
        val rejected = state as InkBrushState.Rejected
        assertEquals(BrushFailureReason.UNKNOWN_TIER, rejected.reason)
        assertTrue("定位说明不应为空", rejected.detail.isNotBlank())
        assertEquals(99, rejected.requestedIndex)
    }

    // ---- 原因码封闭集 ----

    /**
     * 拒绝原因码封闭集六条目互不相同；新增 / 删除原因码会让集合计数断言红。
     */
    @Test
    fun `六种拒绝原因码封闭集互不相同`() {
        // 被 pin：InkBrushState.kt:73-92 BrushFailureReason 六条原因码各对一条独立校验分支。
        val entries = BrushFailureReason.entries
        assertEquals(6, entries.size)
        assertEquals(entries.size, entries.distinct().size)
        assertTrue(entries.contains(BrushFailureReason.UNKNOWN_TIER))
        assertTrue(entries.contains(BrushFailureReason.WIDTH_NON_POSITIVE))
        assertTrue(entries.contains(BrushFailureReason.EMPTY_COLOR_KEY))
        assertTrue(entries.contains(BrushFailureReason.EMPTY_TABLE))
        assertTrue(entries.contains(BrushFailureReason.WIDTH_ABOVE_MAX))
        assertTrue(entries.contains(BrushFailureReason.NON_FINITE_INPUT))
    }

    // ---- 事件字段语义 ----

    /**
     * Select / SwitchTier 事件各自携带目标序号与可选覆盖宽；覆盖宽缺省为 null。
     * 改坏事件字段绑定（事件类型串字段）会让事件字段断言红。
     */
    @Test
    fun `选档与切档事件携带序号和覆盖宽`() {
        // 被 pin：InkBrushState.kt:106-109 Select(tierIndex, requestedWidth)；
        // :117-120 SwitchTier(tierIndex, requestedWidth)。
        val select = InkBrushEvent.Select(2, 5.5)
        val switch = InkBrushEvent.SwitchTier(0)
        assertEquals(2, select.tierIndex)
        assertEquals(5.5, select.requestedWidth!!, delta)
        assertEquals(0, switch.tierIndex)
        assertTrue("缺省覆盖宽应为 null", switch.requestedWidth == null)
    }

    /**
     * 空表拒绝态同样回显请求序号，定位说明非空；封闭集无条目时不臆造首档。
     */
    @Test
    fun `空表拒绝态回显序号且明细非空`() {
        // 被 pin：InkBrushState.kt:162-166 Rejected 三字段；InkBrushSelector.kt:65-71
        // EMPTY_TABLE 封闭集无条目可选，拒绝而非默认落第一档。
        val state = InkBrushSelector.select(4, table = emptyList())
        assertTrue(state is InkBrushState.Rejected)
        val rejected = state as InkBrushState.Rejected
        assertEquals(BrushFailureReason.EMPTY_TABLE, rejected.reason)
        assertTrue("定位说明不应为空", rejected.detail.isNotBlank())
        assertEquals(4, rejected.requestedIndex)
    }

    /**
     * 色键空白拒绝态：原因码 EMPTY_COLOR_KEY，明细非空并回显序号。
     */
    @Test
    fun `空色键拒绝态明细非空并回显序号`() {
        // 被 pin：InkBrushSelector.kt:82-88 EMPTY_COLOR_KEY；InkBrushState.kt:162-166 拒绝三字段。
        val table = listOf(InkBrushTier(index = 0, width = 4.0, colorKey = "   "))
        val state = InkBrushSelector.select(0, table = table)
        assertTrue(state is InkBrushState.Rejected)
        val rejected = state as InkBrushState.Rejected
        assertEquals(BrushFailureReason.EMPTY_COLOR_KEY, rejected.reason)
        assertTrue("定位说明不应为空", rejected.detail.isNotBlank())
        assertEquals(0, rejected.requestedIndex)
    }
}
