package io.legado.app.ui.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字幕样式预设状态机单测（纯 JVM，只用 org.junit，不引 Android / androidx / 播放器类型）。
 *
 * 覆盖口径：初始空白态、合法样式应用、字号越界（低于下限 / 高于上限）拒绝、字号边界值接受、
 * 字号边界内四舍五入取整、位置越界拒绝、位置取整、行数越界拒绝、非法底色档拒绝、保存预设、
 * 重名拒绝、预设名空拒绝（null / 空串 / 纯空白）、超长拒绝、删除存在条目、删除不存在条目拒绝且幂等、
 * 保存幂等拒绝、插入序稳定、选中既有预设套用快照、选中不存在拒绝、大样本抽样、拒绝态保留前组合、
 * 删除当前选中预设回落手动态、无生效样式保存拒绝。断言全部针对真实裁决结果。
 */
class SubtitlePresetMachineTest {

    private val machine = SubtitlePresetMachine

    private fun applied(state: SubtitlePresetState) = state as SubtitlePresetState.Applied

    private fun saved(state: SubtitlePresetState) = state as SubtitlePresetState.SavedApplied

    private fun rejected(state: SubtitlePresetState) = state as SubtitlePresetState.Rejected

    private fun empty(state: SubtitlePresetState) = state as SubtitlePresetState.Empty

    /** 构造一份合法默认原始样式；可调单项做越界 / 取整夹具。 */
    private fun raw(
        font: Double = 18.0,
        backdrop: String = "dim",
        position: Double = 60.0,
        lines: Int = 2,
        outline: Boolean = true,
    ) = RawPresetStyle(
        fontSp = font,
        backdropName = backdrop,
        positionPercent = position,
        maxLines = lines,
        outline = outline,
    )

    @Test
    fun `initial state is empty with no presets`() {
        val state = machine.initial()
        val emptyState = empty(state)
        assertTrue(emptyState.presets.isEmpty())
    }

    @Test
    fun `apply valid style yields applied state with normalized fields`() {
        val state = machine.reduce(machine.initial(), SubtitlePresetEvent.AdjustApply(raw()))
        val appliedState = applied(state)
        assertEquals(18, appliedState.style.fontSp)
        assertEquals(PresetBackdropKey.DIM, appliedState.style.backdrop)
        assertEquals(60, appliedState.style.positionPercent)
        assertEquals(2, appliedState.style.maxLines)
        assertTrue(appliedState.style.outline)
        assertNull(appliedState.selectedName)
    }

    @Test
    fun `font below minimum rejected`() {
        val state = machine.reduce(machine.initial(), SubtitlePresetEvent.AdjustApply(raw(font = 11.0)))
        val reason = rejected(state).reason as PresetRejectReason.FontOutOfBounds
        assertEquals(11.0, reason.attempted, 0.0)
    }

    @Test
    fun `font above maximum rejected`() {
        val state = machine.reduce(machine.initial(), SubtitlePresetEvent.AdjustApply(raw(font = 33.0)))
        val reason = rejected(state).reason as PresetRejectReason.FontOutOfBounds
        assertEquals(33.0, reason.attempted, 0.0)
    }

    @Test
    fun `font boundary values accepted`() {
        val low = machine.resolve(raw(font = 12.0))
        val high = machine.resolve(raw(font = 32.0))
        assertEquals(12, (low as PresetResolve.Valid).style.fontSp)
        assertEquals(32, (high as PresetResolve.Valid).style.fontSp)
    }

    @Test
    fun `font within bounds rounds to nearest integer`() {
        val up = machine.resolve(raw(font = 18.6)) as PresetResolve.Valid
        val down = machine.resolve(raw(font = 18.4)) as PresetResolve.Valid
        assertEquals(19, up.style.fontSp)
        assertEquals(18, down.style.fontSp)
    }

    @Test
    fun `position below minimum rejected`() {
        val state = machine.reduce(machine.initial(), SubtitlePresetEvent.AdjustApply(raw(position = -1.0)))
        val reason = rejected(state).reason as PresetRejectReason.PositionOutOfBounds
        assertEquals(-1.0, reason.attempted, 0.0)
    }

    @Test
    fun `position above maximum rejected`() {
        val state = machine.reduce(machine.initial(), SubtitlePresetEvent.AdjustApply(raw(position = 101.0)))
        val reason = rejected(state).reason as PresetRejectReason.PositionOutOfBounds
        assertEquals(101.0, reason.attempted, 0.0)
    }

    @Test
    fun `position within bounds rounds to nearest integer`() {
        val up = machine.resolve(raw(position = 50.6)) as PresetResolve.Valid
        val down = machine.resolve(raw(position = 50.4)) as PresetResolve.Valid
        assertEquals(51, up.style.positionPercent)
        assertEquals(50, down.style.positionPercent)
    }

    @Test
    fun `lines below minimum rejected`() {
        val state = machine.reduce(machine.initial(), SubtitlePresetEvent.AdjustApply(raw(lines = 0)))
        val reason = rejected(state).reason as PresetRejectReason.LinesOutOfBounds
        assertEquals(0, reason.attempted)
    }

    @Test
    fun `lines above maximum rejected`() {
        val state = machine.reduce(machine.initial(), SubtitlePresetEvent.AdjustApply(raw(lines = 9)))
        val reason = rejected(state).reason as PresetRejectReason.LinesOutOfBounds
        assertEquals(9, reason.attempted)
    }

    @Test
    fun `unknown backdrop key rejected`() {
        val state = machine.reduce(
            machine.initial(),
            SubtitlePresetEvent.AdjustApply(raw(backdrop = "GLOSSY")),
        )
        val reason = rejected(state).reason as PresetRejectReason.UnknownBackdrop
        assertEquals("GLOSSY", reason.requested)
    }

    @Test
    fun `save preset yields saved applied and listed`() {
        val applied = machine.reduce(machine.initial(), SubtitlePresetEvent.AdjustApply(raw()))
        val savedState = machine.reduce(applied, SubtitlePresetEvent.SaveAs("晚间"))
        val savedApplied = saved(savedState)
        assertEquals("晚间", savedApplied.presetName)
        assertEquals(1, savedApplied.presets.size)
        assertEquals("晚间", savedApplied.presets.first().name)
    }

    @Test
    fun `duplicate name rejected and list unchanged`() {
        val applied = machine.reduce(machine.initial(), SubtitlePresetEvent.AdjustApply(raw()))
        val first = machine.reduce(applied, SubtitlePresetEvent.SaveAs("白天"))
        val second = machine.reduce(first, SubtitlePresetEvent.SaveAs("白天"))
        val reason = rejected(second).reason as PresetRejectReason.DuplicateName
        assertEquals("白天", reason.name)
        assertEquals(1, saved(first).presets.size)
    }

    @Test
    fun `blank name rejected for null empty and whitespace`() {
        val applied = machine.reduce(machine.initial(), SubtitlePresetEvent.AdjustApply(raw()))
        val nullState = machine.reduce(applied, SubtitlePresetEvent.SaveAs(null))
        val emptyState = machine.reduce(applied, SubtitlePresetEvent.SaveAs(""))
        val blankState = machine.reduce(applied, SubtitlePresetEvent.SaveAs("   "))
        assertTrue(rejected(nullState).reason is PresetRejectReason.PresetNameBlank)
        assertTrue(rejected(emptyState).reason is PresetRejectReason.PresetNameBlank)
        assertTrue(rejected(blankState).reason is PresetRejectReason.PresetNameBlank)
    }

    @Test
    fun `too long name rejected`() {
        val applied = machine.reduce(machine.initial(), SubtitlePresetEvent.AdjustApply(raw()))
        val longName = "一二三四五六七八九十一二三"
        assertEquals(13, longName.length)
        val state = machine.reduce(applied, SubtitlePresetEvent.SaveAs(longName))
        val reason = rejected(state).reason as PresetRejectReason.PresetNameTooLong
        assertEquals(longName, reason.attempted)
    }

    @Test
    fun `delete existing preset removes it and second delete rejected`() {
        val applied = machine.reduce(machine.initial(), SubtitlePresetEvent.AdjustApply(raw()))
        val first = machine.reduce(applied, SubtitlePresetEvent.SaveAs("甲"))
        val second = machine.reduce(first, SubtitlePresetEvent.SaveAs("乙"))
        val removed = machine.reduce(second, SubtitlePresetEvent.Delete("甲"))
        assertEquals(listOf("乙"), removed.presets.map { it.name })
        val again = machine.reduce(removed, SubtitlePresetEvent.Delete("甲"))
        assertTrue(rejected(again).reason is PresetRejectReason.PresetNotFound)
    }

    @Test
    fun `delete missing preset rejected idempotently`() {
        val applied = machine.reduce(machine.initial(), SubtitlePresetEvent.AdjustApply(raw()))
        val first = machine.reduce(applied, SubtitlePresetEvent.Delete("不存在"))
        val second = machine.reduce(first, SubtitlePresetEvent.Delete("不存在"))
        assertTrue(rejected(first).reason is PresetRejectReason.PresetNotFound)
        assertTrue(rejected(second).reason is PresetRejectReason.PresetNotFound)
        assertEquals(0, applied.presets.size)
    }

    @Test
    fun `save repeated same name stays rejected and collection stable`() {
        val applied = machine.reduce(machine.initial(), SubtitlePresetEvent.AdjustApply(raw()))
        val first = machine.reduce(applied, SubtitlePresetEvent.SaveAs("复读"))
        repeat(3) { machine.reduce(first, SubtitlePresetEvent.SaveAs("复读")) }
        assertEquals(1, saved(first).presets.size)
    }

    @Test
    fun `preset list keeps insertion order`() {
        var state: SubtitlePresetState = machine.reduce(machine.initial(), SubtitlePresetEvent.AdjustApply(raw()))
        listOf("甲", "乙", "丙").forEach { name ->
            state = machine.reduce(state, SubtitlePresetEvent.SaveAs(name))
        }
        assertEquals(listOf("甲", "乙", "丙"), state.presets.map { it.name })
    }

    @Test
    fun `select existing preset applies its saved snapshot`() {
        val savedStyle = PresetStyle(
            fontSp = 16,
            backdrop = PresetBackdropKey.NONE,
            positionPercent = 30,
            maxLines = 1,
            outline = false,
        )
        val rawSaved = RawPresetStyle(16.0, "none", 30.0, 1, false)
        var state: SubtitlePresetState = machine.reduce(machine.initial(), SubtitlePresetEvent.AdjustApply(rawSaved))
        state = machine.reduce(state, SubtitlePresetEvent.SaveAs("夜间"))
        state = machine.reduce(state, SubtitlePresetEvent.AdjustApply(raw(font = 22.0, backdrop = "box", position = 80.0, lines = 3)))
        state = machine.reduce(state, SubtitlePresetEvent.Select("夜间"))
        val selected = saved(state)
        assertEquals("夜间", selected.presetName)
        assertEquals(savedStyle, selected.style)
    }

    @Test
    fun `select missing preset rejected`() {
        val applied = machine.reduce(machine.initial(), SubtitlePresetEvent.AdjustApply(raw()))
        val state = machine.reduce(applied, SubtitlePresetEvent.Select("缺这条"))
        assertTrue(rejected(state).reason is PresetRejectReason.PresetNotFound)
    }

    @Test
    fun `large sample preserves order and every preset resolvable`() {
        var state: SubtitlePresetState = machine.reduce(machine.initial(), SubtitlePresetEvent.AdjustApply(raw()))
        repeat(20) { index ->
            val name = "p$index"
            val sampleRaw = RawPresetStyle(
                fontSp = 12.0 + index,
                backdropName = if (index % 2 == 0) "dim" else "box",
                positionPercent = index.toDouble(),
                maxLines = 1 + (index % 5),
                outline = index % 2 == 1,
            )
            state = machine.reduce(state, SubtitlePresetEvent.AdjustApply(sampleRaw))
            state = machine.reduce(state, SubtitlePresetEvent.SaveAs(name))
        }
        val expectedNames = (0 until 20).map { "p$it" }
        assertEquals(expectedNames, state.presets.map { it.name })
        val first = machine.reduce(state, SubtitlePresetEvent.Select("p0"))
        val last = machine.reduce(state, SubtitlePresetEvent.Select("p19"))
        assertEquals(12, saved(first).style.fontSp)
        assertEquals(31, saved(last).style.fontSp)
    }

    @Test
    fun `reject retains previous applied state`() {
        val applied = machine.reduce(machine.initial(), SubtitlePresetEvent.AdjustApply(raw()))
        val rejectedState = machine.reduce(applied, SubtitlePresetEvent.AdjustApply(raw(font = 0.0)))
        val previous = rejected(rejectedState).previous as SubtitlePresetState.Applied
        assertEquals(18, previous.style.fontSp)
    }

    @Test
    fun `deleting selected preset falls back to applied with retained style`() {
        val applied = machine.reduce(machine.initial(), SubtitlePresetEvent.AdjustApply(raw()))
        val savedState = machine.reduce(applied, SubtitlePresetEvent.SaveAs("当前"))
        val removed = machine.reduce(savedState, SubtitlePresetEvent.Delete("当前"))
        val fallback = applied(removed)
        assertEquals(18, fallback.style.fontSp)
        assertNull(fallback.selectedName)
        assertTrue(fallback.presets.isEmpty())
    }

    @Test
    fun `save without active style rejected`() {
        val state = machine.reduce(machine.initial(), SubtitlePresetEvent.SaveAs("空存"))
        assertTrue(rejected(state).reason is PresetRejectReason.NoActiveStyle)
    }

    @Test
    fun `backdrop lookup ignores case`() {
        val upper = machine.resolve(raw(backdrop = "DIM")) as PresetResolve.Valid
        assertEquals(PresetBackdropKey.DIM, upper.style.backdrop)
    }

    @Test
    fun `outline flag round trip preserved`() {
        val on = machine.resolve(raw(outline = true)) as PresetResolve.Valid
        val off = machine.resolve(raw(outline = false)) as PresetResolve.Valid
        assertTrue(on.style.outline)
        assertFalse(off.style.outline)
    }
}
