package io.legado.app.core.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [InkBrushSelector] 裁决入口同口径与残余拒绝分支回归 pin 测试（纯 JVM，只用 org.junit，
 * 不引 Android / androidx / io.legado.app.ui.* 类型）。
 *
 * 〔定位〕既有 [InkBrushSelectorTest] 与 WB206 [InkPinBrushWidthContractTest] 已钉住选档 /
 * 夹取 / 各原因码主路径与常量字面值；本件只钉既有测试未显式覆盖的残余口径：选档与切档
 * 事件等价、事件入口与便捷入口等价、±Infinity 非有限拒绝、上限贴边拒绝、负序号档未知、
 * 各拒绝分支明细非空回显、覆盖宽缺省取档位默认宽。沿用既有实现，不新增口径；不引入新语义，
 * 只钉既有行为（W22）。每条断言注释回源源码行号。
 *
 * 被 pin 源码：
 *  - core/src/main/java/io/legado/app/core/ink/InkBrushSelector.kt
 *  - core/src/main/java/io/legado/app/core/ink/InkBrushState.kt
 *
 * 单测只写不跑，留 B 段云端 CI 执行。
 */
class InkPin2BrushSelectContractTest {

    /** 线宽 Double 比对容差。 */
    private val delta = 1e-6

    private val defaultTable: List<InkBrushTier> = InkBrushDefaults.DEFAULT_TABLE

    private fun requireRejected(state: InkBrushState): InkBrushState.Rejected {
        assertTrue(state is InkBrushState.Rejected)
        return state as InkBrushState.Rejected
    }

    // ---- 入口等价口径 ----

    /**
     * 同一序号 + 同一覆盖宽，Select 与 SwitchTier 事件裁决结论逐条相等；事件类型不改变分支。
     * 改坏事件分流（切档沿用旧档或另走一套裁决）会让两结论比对红。
     */
    @Test
    fun `选档与切档事件同输入结论相等`() {
        // 被 pin：InkBrushSelector.kt:29-37 两事件同取 tierIndex / requestedWidth 后走同一 resolve；
        // :11-13 选档与切档共用同一裁决口径。
        val select = InkBrushSelector.select(InkBrushEvent.Select(2, 5.5), defaultTable)
        val switch = InkBrushSelector.select(InkBrushEvent.SwitchTier(2, 5.5), defaultTable)
        assertEquals(select, switch)
    }

    /**
     * 事件入口与便捷入口对同输入给出同一结论；两条入口只是封装差，裁决口径一致。
     * 改坏便捷入口转发（漏传表或覆盖宽）会让两结论比对红。
     */
    @Test
    fun `事件入口与便捷入口同输入结论相等`() {
        // 被 pin：InkBrushSelector.kt:25-38 select(event, table)；:48-52
        // select(tierIndex, requestedWidth, table) 同归 resolve。
        val viaEvent = InkBrushSelector.select(InkBrushEvent.Select(4, 6.0), defaultTable)
        val viaArg = InkBrushSelector.select(4, requestedWidth = 6.0, table = defaultTable)
        assertEquals(viaEvent, viaArg)
    }

    // ---- 残余拒绝分支 ----

    /**
     * 正无穷 / 负无穷线宽落 NON_FINITE_INPUT；非有限闸先于正宽与区间闸。
     * 改坏有限闸（让 Inf 进入区间比较）会让原因码断言红。
     */
    @Test
    fun `正负无穷线宽落非有限拒绝`() {
        // 被 pin：InkBrushSelector.kt:94-100 NON_FINITE_INPUT，NaN / ±Infinity 一律拒收。
        val positiveInf = requireRejected(
            InkBrushSelector.select(0, requestedWidth = Double.POSITIVE_INFINITY, table = defaultTable),
        )
        val negativeInf = requireRejected(
            InkBrushSelector.select(0, requestedWidth = Double.NEGATIVE_INFINITY, table = defaultTable),
        )
        assertEquals(BrushFailureReason.NON_FINITE_INPUT, positiveInf.reason)
        assertEquals(BrushFailureReason.NON_FINITE_INPUT, negativeInf.reason)
    }

    /**
     * 略超上限 8.0001 落 WIDTH_ABOVE_MAX，不静默夹到 8.0；等于上限已由既有件钉住。
     * 改坏上界比较（贴边放行或夹取）会让分支 / 宽值断言红。
     */
    @Test
    fun `略超上限拒绝不夹到上限`() {
        // 被 pin：InkBrushSelector.kt:112-118 超上限（>MAX_WIDTH）拒绝而非静默夹到上限。
        val state = requireRejected(
            InkBrushSelector.select(3, requestedWidth = 8.0001, table = defaultTable),
        )
        assertEquals(BrushFailureReason.WIDTH_ABOVE_MAX, state.reason)
        assertEquals(3, state.requestedIndex)
    }

    /**
     * 负序号落 UNKNOWN_TIER，不就近替选相邻档，回显负请求序号。
     * 改坏定位闸（把负号当 0 或替选首档）会让原因码 / 序号断言红。
     */
    @Test
    fun `负序号落档未知拒绝并回显序号`() {
        // 被 pin：InkBrushSelector.kt:74-79 序号不在封闭集内，回显请求序号。
        val state = requireRejected(InkBrushSelector.select(-1, table = defaultTable))
        assertEquals(BrushFailureReason.UNKNOWN_TIER, state.reason)
        assertEquals(-1, state.requestedIndex)
    }

    /**
     * 各拒绝分支定位说明均非空白，且回显被拒序号；明细随拒绝态留痕可复核。
     * 改坏拒绝留痕（吞 detail 或丢 requestedIndex）会让明细 / 序号断言红。
     */
    @Test
    fun `各拒绝分支明细非空且回显请求序号`() {
        // 被 pin：InkBrushSelector.kt:75-118 各闸未过即落对应拒绝分支；
        // InkBrushState.kt:162-166 detail 非空、requestedIndex 回显。
        data class Case(val index: Int, val width: Double?, val reason: BrushFailureReason)
        val cases = listOf(
            Case(-1, null, BrushFailureReason.UNKNOWN_TIER),
            Case(0, 0.0, BrushFailureReason.WIDTH_NON_POSITIVE),
            Case(0, 9.0, BrushFailureReason.WIDTH_ABOVE_MAX),
            Case(0, Double.NaN, BrushFailureReason.NON_FINITE_INPUT),
        )
        cases.forEach { case ->
            val rejected = requireRejected(
                InkBrushSelector.select(case.index, requestedWidth = case.width, table = defaultTable),
            )
            assertEquals(case.reason, rejected.reason)
            assertTrue("定位说明不应为空", rejected.detail.isNotBlank())
            assertEquals(case.index, rejected.requestedIndex)
        }
    }

    /**
     * 覆盖宽缺省（null）时取档位默认线宽；档位色键与默认宽一并回带。
     * 改坏覆盖优先（null 被当成 0 宽拒入）会让宽值断言红。
     */
    @Test
    fun `覆盖宽缺省取档位默认线宽`() {
        // 被 pin：InkBrushSelector.kt:91 requestedWidth ?: tier.width；
        // InkBrushState.kt:62-69 第六档默认宽等于 MAX_WIDTH。
        val state = InkBrushSelector.select(5, table = defaultTable)
        assertTrue(state is InkBrushState.Selected)
        val selected = state as InkBrushState.Selected
        assertEquals(InkBrushDefaults.MAX_WIDTH, selected.width, delta)
        assertEquals("石青", selected.tier.colorKey)
    }

    /**
     * 切档到未知序号与选档到未知序号同口径拒绝；切档事件不享受定位豁免。
     */
    @Test
    fun `切档未知序号与选档同口径拒绝`() {
        // 被 pin：InkBrushSelector.kt:31 SwitchTier 同取 tierIndex；:74-79 档未知拒绝。
        val state = requireRejected(
            InkBrushSelector.select(InkBrushEvent.SwitchTier(99), defaultTable),
        )
        assertEquals(BrushFailureReason.UNKNOWN_TIER, state.reason)
        assertEquals(99, state.requestedIndex)
    }
}
