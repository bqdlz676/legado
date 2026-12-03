package io.legado.app.ui.dict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SenseExpandMachine] 决策表回归 pin 件（WB214）：只钉既有行为，不引入新语义（W22）。
 *
 * 被 pin 生产件：app/src/main/java/io/legado/app/ui/dict/SenseExpandMachine.kt
 * 既有等价测试：SenseExpandMachineTest.kt（默认首义项 / 展开折叠 / 全展开 / 全折叠 /
 * 越界拒绝 / 软截断 / 幂等 / 例句联动 / 失败回包已覆盖）；本件只补未钉分支与边界钉点。
 * 纯 JVM，只用公开签名，不反射私有成员。
 */
class DictPinSenseExpandContractTest {

    private fun blocks(n: Int): List<SenseBlock> =
        List(n) { SenseBlock(senseIndex = it, exampleCount = 2, sourceCount = 1, hasImage = it == 0) }

    private fun load(word: String, n: Int): SenseExpandState =
        SenseExpandMachine.reduce(
            SenseExpandState.Idle,
            SenseExpandEvent.LoadWord(word, blocks(n)),
        )

    @Test
    fun `expand sense rejected on idle state and idle preserved`() {
        // 被 pin：SenseExpandMachine.kt:67（非展示态拒绝）、:145-149（isDisplayable 仅三态为真）
        val state = SenseExpandMachine.reduce(SenseExpandState.Idle, SenseExpandEvent.ExpandSense(0))

        assertTrue(state is SenseExpandState.Idle)
        assertEquals("", state.headword)
    }

    @Test
    fun `expand sense rejected on empty sense state`() {
        // 被 pin：SenseExpandMachine.kt:67（空义项态非展示态，事件丢弃、保留原态）
        val empty = SenseExpandMachine.reduce(
            SenseExpandState.Idle,
            SenseExpandEvent.LoadWord("抽", emptyList()),
        )

        val state = SenseExpandMachine.reduce(empty, SenseExpandEvent.ExpandSense(0))

        assertTrue(state is SenseExpandState.Empty)
        assertEquals("抽", state.headword)
    }

    @Test
    fun `expand all rejected on failed state and failed preserved`() {
        // 被 pin：SenseExpandMachine.kt:95（非展示态拒绝）、:116-124（失败态保留词面与块）
        val failed = SenseExpandMachine.reduce(
            load("晋", 2),
            SenseExpandEvent.LoadFailed(SenseExpandFailureCode.CONTENT_ERROR, "装配失败"),
        )

        val state = SenseExpandMachine.reduce(failed, SenseExpandEvent.ExpandAll)

        assertTrue(state is SenseExpandState.Failed)
        assertEquals("晋", state.headword)
        assertEquals(2, state.blocks.size)
    }

    @Test
    fun `load word at hard sense limit is accepted`() {
        // 被 pin：SenseExpandMachine.kt:53（仅 > MAX_SENSE_COUNT 拒绝；等长边界放行）
        // 阈值沿用既有实现，不新增口径：MAX_SENSE_COUNT = 20（兜底取值，见 SenseExpandState KDoc）
        val state = load("晋", SenseExpandLimits.MAX_SENSE_COUNT)

        assertTrue(state is SenseExpandState.PartiallyExpanded)
        assertEquals(setOf(0), state.expanded)
    }

    @Test
    fun `expand all at soft cap boundary yields fully expanded without capped`() {
        // 被 pin：SenseExpandMachine.kt:97（义项数 <= EXPAND_ALL_CAP 落 FullyExpanded，不标截断）
        val state = SenseExpandMachine.reduce(
            load("晋", SenseExpandLimits.EXPAND_ALL_CAP),
            SenseExpandEvent.ExpandAll,
        )

        assertTrue(state is SenseExpandState.FullyExpanded)
        assertEquals(SenseExpandLimits.EXPAND_ALL_CAP, state.expanded.size)
    }

    @Test
    fun `toggle rejected on idle state`() {
        // 被 pin：SenseExpandMachine.kt:81（非展示态 / 越界拒绝，原样返回当前态）
        val state = SenseExpandMachine.reduce(SenseExpandState.Idle, SenseExpandEvent.ToggleSense(0))

        assertTrue(state is SenseExpandState.Idle)
        assertEquals(0, state.expanded.size)
    }

    @Test
    fun `load failed from idle yields failed with empty headword and blocks`() {
        // 被 pin：SenseExpandMachine.kt:119-123（失败态词面 / 块取自当前态；空闲态为空）
        val state = SenseExpandMachine.reduce(
            SenseExpandState.Idle,
            SenseExpandEvent.LoadFailed(SenseExpandFailureCode.OTHER, "其余未归类失败"),
        )

        assertTrue(state is SenseExpandState.Failed)
        val failed = state as SenseExpandState.Failed
        assertEquals("", failed.headword)
        assertTrue(failed.blocks.isEmpty())
        assertEquals(SenseExpandFailureCode.OTHER, failed.failureCode)
    }

    @Test
    fun `collapse all rejected on failed state`() {
        // 被 pin：SenseExpandMachine.kt:111（非展示态拒绝，保留原态）
        val failed = SenseExpandMachine.reduce(
            load("晋", 2),
            SenseExpandEvent.LoadFailed(SenseExpandFailureCode.OTHER, "装配失败"),
        )

        val state = SenseExpandMachine.reduce(failed, SenseExpandEvent.CollapseAll)

        assertTrue(state is SenseExpandState.Failed)
        assertEquals(2, state.blocks.size)
    }
}
