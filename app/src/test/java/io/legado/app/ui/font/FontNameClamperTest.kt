package io.legado.app.ui.font

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字体名显示宽度裁剪状态机单测（WB254）。
 *
 * 覆盖：主路径整名适配 / 前缀裁剪 / 省略位落位 / 计数与宽度对账、零宽字符不占宽、
 * 全角探针宽、reduce 迁移与幂等、常量锚点，以及五类拒绝分支（可用宽非正、可见字宽非正、
 * 名称为空、省略号宽超可用宽、名称超上限）的结构化原因与入参快照回传。
 * 纯 JVM 驱动 [FontNameClamper]，不依赖 Robolectric 与 Android 框架。
 */
class FontNameClamperTest {

    private companion object {
        const val DELTA = 1e-4f
    }

    private fun clip(
        name: String,
        availableWidth: Float,
        ellipsisWidth: Float = FontNameClipSpec.DEFAULT_ELLIPSIS_UNITS,
        charWidths: List<Float>,
    ): FontNameClipState = FontNameClamper.clip(name, availableWidth, ellipsisWidth, charWidths)

    private fun fitted(state: FontNameClipState): FontNameFit {
        assertTrue("应落放得下态，实际：$state", state is FontNameClipState.Fitted)
        return (state as FontNameClipState.Fitted).fit
    }

    private fun clipped(state: FontNameClipState): FontNameClip {
        assertTrue("应落已裁剪态，实际：$state", state is FontNameClipState.Clipped)
        return (state as FontNameClipState.Clipped).clip
    }

    private fun rejected(
        state: FontNameClipState,
        reason: ClipRejectReason,
    ): FontNameClipState.Rejected {
        assertTrue("应落拒绝态，实际：$state", state is FontNameClipState.Rejected)
        val rejected = state as FontNameClipState.Rejected
        assertEquals(reason, rejected.reason)
        assertTrue("拒绝说明不应为空", rejected.detail.isNotEmpty())
        return rejected
    }

    // ---------- 主路径：整名适配 ----------

    @Test
    fun `full name fits without ellipsis`() {
        val fit = fitted(clip(name = "AB", availableWidth = 5f, charWidths = listOf(1f, 1f)))

        assertEquals(2f, fit.usedWidth, DELTA)
        assertEquals(2, fit.visibleCharCount)
    }

    @Test
    fun `fitted name keeps original spelling`() {
        val original = "Source Han"
        val fit = fitted(
            clip(
                name = original,
                availableWidth = 12f,
                charWidths = List(original.length) { 1f },
            ),
        )

        assertEquals(original, fit.name)
    }

    // ---------- 主路径：前缀裁剪与省略位 ----------

    @Test
    fun `overwide name clips with ellipsis suffix`() {
        val clipResult = clipped(
            clip(name = "ABCDE", availableWidth = 3f, charWidths = List(5) { 1f }),
        )

        assertTrue(clipResult.clippedName.endsWith(FontNameClipSpec.ELLIPSIS))
        assertEquals("AB…", clipResult.clippedName)
    }

    @Test
    fun `kept prefix is original left prefix`() {
        val original = "ABCDE"
        val clipResult = clipped(
            clip(name = original, availableWidth = 3f, charWidths = List(5) { 1f }),
        )

        assertEquals(original.take(clipResult.keptCount), clipResult.clippedName.removeSuffix(FontNameClipSpec.ELLIPSIS))
    }

    @Test
    fun `dropped count equals original minus kept`() {
        val original = "ABCDE"
        val clipResult = clipped(
            clip(name = original, availableWidth = 3f, charWidths = List(5) { 1f }),
        )

        assertEquals(original.length - clipResult.keptCount, clipResult.droppedCount)
        assertEquals(3, clipResult.droppedCount)
    }

    @Test
    fun `cut index equals kept count right open`() {
        val clipResult = clipped(
            clip(name = "ABCDE", availableWidth = 3f, charWidths = List(5) { 1f }),
        )

        assertEquals(clipResult.keptCount, clipResult.cutIndex)
        assertEquals(2, clipResult.cutIndex)
    }

    @Test
    fun `used width includes ellipsis width`() {
        val clipResult = clipped(
            clip(name = "ABCDE", availableWidth = 3f, charWidths = List(5) { 1f }),
        )

        assertEquals(
            clipResult.keptVisibleWidth + clipResult.ellipsisWidth,
            clipResult.usedWidth,
            DELTA,
        )
        assertEquals(3f, clipResult.usedWidth, DELTA)
    }

    @Test
    fun `clip stops before char that would not fit with ellipsis`() {
        val clipResult = clipped(
            clip(name = "ABC", availableWidth = 2f, charWidths = listOf(1f, 1f, 1f)),
        )

        assertEquals(1, clipResult.keptCount)
        assertEquals("A…", clipResult.clippedName)
    }

    @Test
    fun `ellipsis alone when first visible char cannot share row`() {
        val clipResult = clipped(
            clip(name = "AB", availableWidth = 2f, charWidths = listOf(3f, 3f)),
        )

        assertEquals(0, clipResult.keptCount)
        assertEquals(2, clipResult.droppedCount)
        assertEquals(FontNameClipSpec.ELLIPSIS, clipResult.clippedName)
    }

    // ---------- 字符口径：零宽 / 全角混排 ----------

    @Test
    fun `zero width format char contributes no width and ignores negative probe`() {
        val name = "A\u200BB"
        val fit = fitted(
            clip(name = name, availableWidth = 2f, charWidths = listOf(1f, -1f, 1f)),
        )

        assertEquals(2, fit.visibleCharCount)
        assertEquals(2f, fit.usedWidth, DELTA)
    }

    @Test
    fun `full width char counted at probe double unit`() {
        val fit = fitted(
            clip(name = "汉A", availableWidth = 3f, charWidths = listOf(2f, 1f)),
        )

        assertEquals(3f, fit.usedWidth, DELTA)
        assertEquals(2, fit.visibleCharCount)
    }

    // ---------- 状态迁移与幂等 ----------

    @Test
    fun `reduce from idle routes clip requested`() {
        val event = FontNameClipEvent.ClipRequested(
            name = "AB",
            availableWidth = 5f,
            charWidths = listOf(1f, 1f),
        )
        val state = FontNameClamper.reduce(FontNameClipState.Idle, event)

        assertTrue(state is FontNameClipState.Fitted)
    }

    @Test
    fun `same input yields identical result`() {
        val first = clip(name = "ABCDE", availableWidth = 3f, charWidths = List(5) { 1f })
        val second = clip(name = "ABCDE", availableWidth = 3f, charWidths = List(5) { 1f })

        assertEquals(first, second)
    }

    // ---------- 拒绝分支：五类非法入参 ----------

    @Test
    fun `non positive available width rejected`() {
        val state = clip(name = "AB", availableWidth = 0f, charWidths = listOf(1f, 1f))

        rejected(state, ClipRejectReason.NON_POSITIVE_AVAILABLE_WIDTH)
    }

    @Test
    fun `negative available width rejected`() {
        val state = clip(name = "AB", availableWidth = -2f, charWidths = listOf(1f, 1f))

        rejected(state, ClipRejectReason.NON_POSITIVE_AVAILABLE_WIDTH)
    }

    @Test
    fun `non positive visible char width rejected`() {
        val state = clip(name = "AB", availableWidth = 5f, charWidths = listOf(1f, 0f))

        rejected(state, ClipRejectReason.NON_POSITIVE_CHAR_WIDTH)
    }

    @Test
    fun `empty name rejected`() {
        val state = clip(name = "", availableWidth = 5f, charWidths = emptyList())

        rejected(state, ClipRejectReason.EMPTY_NAME)
    }

    @Test
    fun `ellipsis wider than available rejected`() {
        val state = clip(
            name = "A",
            availableWidth = 1f,
            ellipsisWidth = 2f,
            charWidths = listOf(1f),
        )

        rejected(state, ClipRejectReason.ELLIPSIS_WIDER_THAN_AVAILABLE)
    }

    @Test
    fun `name above upper bound rejected`() {
        val name = "A".repeat(FontNameClipSpec.MAX_NAME_CHARS + 1)
        val state = clip(
            name = name,
            availableWidth = 100f,
            charWidths = List(name.length) { 1f },
        )

        rejected(state, ClipRejectReason.NAME_ABOVE_UPPER_BOUND)
    }

    @Test
    fun `width list length mismatch rejected`() {
        val state = clip(name = "ABC", availableWidth = 5f, charWidths = listOf(1f, 1f))

        rejected(state, ClipRejectReason.NON_POSITIVE_CHAR_WIDTH)
    }

    @Test
    fun `rejected snapshot keeps original input`() {
        val name = "AB"
        val state = clip(name = name, availableWidth = -1f, charWidths = listOf(1f, 1f))
        val rejected = rejected(state, ClipRejectReason.NON_POSITIVE_AVAILABLE_WIDTH)

        assertEquals(name, rejected.snapshot.name)
        assertEquals(-1f, rejected.snapshot.availableWidth, DELTA)
        assertEquals(listOf(1f, 1f), rejected.snapshot.charWidths)
    }

    // ---------- 常量锚点 ----------

    @Test
    fun `ellipsis constant carries single U+2026`() {
        assertEquals("…", FontNameClipSpec.ELLIPSIS)
    }

    @Test
    fun `max name chars anchors domain precedent`() {
        assertEquals(20, FontNameClipSpec.MAX_NAME_CHARS)
    }
}
