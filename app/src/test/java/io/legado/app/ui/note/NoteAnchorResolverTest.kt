package io.legado.app.ui.note

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB307 · 笔记段落锚定与失效回退判定单测（纯 JVM，只用 org.junit，不触 Android / Compose 运行时）。
 *
 * 覆盖口径：空正文 / 纯空白正文拒绝、空白锚点拒绝、负窗口拒绝、负偏移拒绝、唯一原文命中、
 * 段落偏移回退成功、偏移越界孤立、空白目标段孤立、整段改写孤立、多处同指纹取首现、多处
 * 指纹可辨按最近偏移消歧、并列按起点升序取首现、零窗口指纹退化、同段重复首现、跨段段落
 * 序号反查、同输入确定性、正文起点命中、回退落点保留段落序号。断言全部针对真实裁决结果，
 * 不断言恒真。
 */
class NoteAnchorResolverTest {

    private fun resolve(
        body: String,
        anchor: String,
        window: Int = NoteAnchorResolver.DEFAULT_CONTEXT_WINDOW,
        offset: Int,
    ): NoteAnchorState = NoteAnchorResolver.resolve(body, anchor, window, offset)

    private fun anchoredOf(state: NoteAnchorState): NoteAnchorState.Anchored {
        assertTrue("应落锚定态，实际 $state", state is NoteAnchorState.Anchored)
        return state as NoteAnchorState.Anchored
    }

    private fun rejectedOf(state: NoteAnchorState): NoteAnchorState.Rejected {
        assertTrue("应落拒绝态，实际 $state", state is NoteAnchorState.Rejected)
        return state as NoteAnchorState.Rejected
    }

    private fun orphanedOf(state: NoteAnchorState): NoteAnchorState.Orphaned {
        assertTrue("应落孤立态，实际 $state", state is NoteAnchorState.Orphaned)
        return state as NoteAnchorState.Orphaned
    }

    private fun fallbackOf(state: NoteAnchorState): NoteAnchorState.FallbackParagraph {
        assertTrue("应落段落回退态，实际 $state", state is NoteAnchorState.FallbackParagraph)
        return state as NoteAnchorState.FallbackParagraph
    }

    // —— 输入拒绝边界 ——

    @Test
    fun `blank body is rejected empty body`() {
        val state = resolve(body = "", anchor = "山行", offset = 0)
        val rejected = rejectedOf(state)
        assertEquals(RejectReason.EMPTY_BODY, rejected.reason)
    }

    @Test
    fun `whitespace only body is rejected empty body`() {
        val state = resolve(body = "   \n\t ", anchor = "山行", offset = 0)
        val rejected = rejectedOf(state)
        assertEquals(RejectReason.EMPTY_BODY, rejected.reason)
    }

    @Test
    fun `blank anchor is rejected`() {
        val state = resolve(body = "山行海宿", anchor = "", offset = 0)
        val rejected = rejectedOf(state)
        assertEquals(RejectReason.BLANK_ANCHOR, rejected.reason)
    }

    @Test
    fun `anchor with only spaces is rejected`() {
        val state = resolve(body = "山行海宿", anchor = "   ", offset = 0)
        val rejected = rejectedOf(state)
        assertEquals(RejectReason.BLANK_ANCHOR, rejected.reason)
    }

    @Test
    fun `negative context window is rejected`() {
        val state = resolve(body = "山行海宿", anchor = "山行", window = -1, offset = 0)
        val rejected = rejectedOf(state)
        assertEquals(RejectReason.INVALID_WINDOW, rejected.reason)
    }

    @Test
    fun `negative old offset is rejected`() {
        val state = resolve(body = "山行海宿", anchor = "山行", offset = -3)
        val rejected = rejectedOf(state)
        assertEquals(RejectReason.INVALID_OFFSET, rejected.reason)
    }

    // —— 原文锚定命中 ——

    @Test
    fun `unique exact match anchors to paragraph and range`() {
        val state = resolve(body = "山行海宿\n水注林泉", anchor = "山行", offset = 0)
        val anchored = anchoredOf(state)
        assertEquals(0, anchored.paragraphIndex)
        assertEquals(0, anchored.charStart)
        assertEquals(2, anchored.charEnd)
        assertEquals(AnchorStrategy.EXACT_UNIQUE, anchored.strategy)
    }

    @Test
    fun `anchor at body start anchors correctly`() {
        val state = resolve(body = "山行海宿", anchor = "山行", offset = 0)
        val anchored = anchoredOf(state)
        assertEquals(0, anchored.paragraphIndex)
        assertEquals(0, anchored.charStart)
        assertEquals(2, anchored.charEnd)
    }

    @Test
    fun `paragraph index computed across multi paragraph body`() {
        val state = resolve(body = "AAAA\nBBBB\nCCCC", anchor = "CCCC", offset = 0)
        val anchored = anchoredOf(state)
        assertEquals(2, anchored.paragraphIndex)
        assertEquals(10, anchored.charStart)
        assertEquals(14, anchored.charEnd)
    }

    // —— 多处命中消歧 ——

    @Test
    fun `multiple identical fingerprint occurrences take first occurrence`() {
        val state = resolve(body = "林泉山行\n林泉山行", anchor = "林泉", offset = 1)
        val anchored = anchoredOf(state)
        assertEquals(0, anchored.paragraphIndex)
        assertEquals(0, anchored.charStart)
        assertEquals(2, anchored.charEnd)
        assertEquals(AnchorStrategy.FIRST_OCCURRENCE, anchored.strategy)
    }

    @Test
    fun `zero context window yields identical fingerprint and first occurrence`() {
        val state = resolve(body = "林泉山行\n林泉山行", anchor = "林泉", window = 0, offset = 1)
        val anchored = anchoredOf(state)
        assertEquals(0, anchored.paragraphIndex)
        assertEquals(0, anchored.charStart)
        assertEquals(AnchorStrategy.FIRST_OCCURRENCE, anchored.strategy)
    }

    @Test
    fun `multiple distinguishable occurrences disambiguate by nearest offset`() {
        val state = resolve(body = "前路山行\n后山云归", anchor = "山", offset = 1)
        val anchored = anchoredOf(state)
        assertEquals(1, anchored.paragraphIndex)
        assertEquals(6, anchored.charStart)
        assertEquals(AnchorStrategy.CONTEXT_DISAMBIGUATED, anchored.strategy)
    }

    @Test
    fun `multiple occurrences tie distance break by first start`() {
        val state = resolve(body = "山行山行", anchor = "山", offset = 0)
        val anchored = anchoredOf(state)
        assertEquals(0, anchored.paragraphIndex)
        assertEquals(0, anchored.charStart)
    }

    @Test
    fun `anchor twice in same paragraph keeps first start`() {
        val state = resolve(body = "山行山行", anchor = "山行", offset = 0)
        val anchored = anchoredOf(state)
        assertEquals(0, anchored.charStart)
        assertEquals(2, anchored.charEnd)
    }

    // —— 段落偏移回退与孤立态 ——

    @Test
    fun `anchor missing falls back to valid paragraph`() {
        val state = resolve(body = "山行海宿\n水注林泉", anchor = "海风", offset = 0)
        val fallback = fallbackOf(state)
        assertEquals(0, fallback.paragraphIndex)
        assertEquals(AnchorStrategy.PARAGRAPH_FALLBACK, fallback.strategy)
    }

    @Test
    fun `fallback outcome keeps target paragraph index`() {
        val state = resolve(body = "山行海宿\n水注林泉", anchor = "海风", offset = 0)
        val fallback = fallbackOf(state)
        assertEquals(0, fallback.paragraphIndex)
    }

    @Test
    fun `anchor missing offset beyond end is orphaned out of range`() {
        val state = resolve(body = "山行海宿\n水注林泉", anchor = "云归", offset = 5)
        val orphaned = orphanedOf(state)
        assertEquals(OrphanReason.OFFSET_OUT_OF_RANGE, orphaned.reason)
    }

    @Test
    fun `fallback to blank paragraph is orphaned blank target`() {
        val state = resolve(body = "山行海宿\n\n水注林泉", anchor = "云归", offset = 1)
        val orphaned = orphanedOf(state)
        assertEquals(OrphanReason.BLANK_TARGET_PARAGRAPH, orphaned.reason)
    }

    @Test
    fun `whole replaced paragraph is orphaned body replaced`() {
        val state = resolve(body = "山行海宿\n水注林泉", anchor = "云归", offset = 1)
        val orphaned = orphanedOf(state)
        assertEquals(OrphanReason.BODY_REPLACED, orphaned.reason)
    }

    // —— 确定性 ——

    @Test
    fun `same input resolves deterministically`() {
        val first = resolve(body = "前路山行\n后山云归", anchor = "山", offset = 1)
        val second = resolve(body = "前路山行\n后山云归", anchor = "山", offset = 1)
        assertEquals(first, second)
    }
}
