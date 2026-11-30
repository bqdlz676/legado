package io.legado.app.core.host

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 交互状态迁移单测：证明「交互归功能侧」这条口径落到代码里——
 * 状态迁移由 [ReadingHostReducer] 这个纯函数收口，视觉侧只发动作、不改状态。
 */
class ReadingHostReducerTest {

    private fun state(
        interaction: ReadingHost.HostState.Interaction = ReadingHost.HostState.Interaction.Idle,
        canPrev: Boolean = true,
        canNext: Boolean = true
    ) = ReadingHost.HostState(
        chapterTitle = "第一章",
        progress = 0.25f,
        interaction = interaction,
        canPrev = canPrev,
        canNext = canNext
    )

    @Test
    fun `press from idle moves state to pressing`() {
        val next = ReadingHostReducer.reduce(
            state(),
            ReadingHost.HostAction.Press
        )
        assertEquals(ReadingHost.HostState.Interaction.Pressing, next.interaction)
    }

    @Test
    fun `release from pressing moves state to loading`() {
        val next = ReadingHostReducer.reduce(
            state(ReadingHost.HostState.Interaction.Pressing),
            ReadingHost.HostAction.Release
        )
        assertEquals(ReadingHost.HostState.Interaction.Loading, next.interaction)
    }

    @Test
    fun `disabled state ignores press and stays disabled`() {
        // 降级终态：按压不得把 Disabled 带出（禁用路径）。
        val disabled = state(ReadingHost.HostState.Interaction.Disabled)
        val next = ReadingHostReducer.reduce(disabled, ReadingHost.HostAction.Press)
        assertEquals(ReadingHost.HostState.Interaction.Disabled, next.interaction)
    }

    @Test
    fun `prev chapter blocked when canPrev is false keeps original state`() {
        val blocked = state(canPrev = false)
        val next = ReadingHostReducer.reduce(blocked, ReadingHost.HostAction.PrevChapter)
        assertEquals(ReadingHost.HostState.Interaction.Idle, next.interaction)
        assertEquals(false, next.canPrev)
    }
}
