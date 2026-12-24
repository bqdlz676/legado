package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落文 · 阅读页整页空态互斥闸单测（wip/zr-fb2）。
 *
 * 断言口径：只钉 [InkEmptySlotArbitrator.decide] 裁决出的唯一出口类型，不拉起 Compose /
 * Android 运行时、不测渲染。矩阵覆盖三条整页空态边界（离线无缓存 / 横排正文空 / 通用边界）
 * × 就绪态，外加 Retry / ReadingCache 两个横幅态不占用整页槽位。
 *
 * 优先级锚点：离线无缓存 > 横排正文空 > 通用空态 > 就绪；前序命中即压住后序，同屏只能出一路。
 */
class InkEmptySlotArbitratorTest {

    private val ready = InkTextPageState.Ready(pageIndex = 0, pageCount = 3)
    private val bodyHint = HorizontalEmptyStates.hintFor(HorizontalEmptyStates.Slot.BODY)

    // ─────────────────────── 边界一：离线无缓存（最高优先） ───────────────────────

    @Test
    fun offline_no_cache_beats_horizontal_body_and_generic() {
        // 离线无缓存同时叠上横排空提示与通用非就绪态：只许 NoCache 一路胜出，其余两路压住。
        val noCache = InkOfflinePolicy.decide(online = false, cachedPageCount = 0, failed = true)
        val slot = InkEmptySlotArbitrator.decide(
            offlineOutcome = noCache,
            bodyHint = bodyHint,
            pageState = InkTextPageState.NoChapter,
        )

        assertTrue(slot is InkEmptySlot.OfflineNoCache)
        val hint = (slot as InkEmptySlot.OfflineNoCache).hint
        assertEquals(InkOfflinePolicy.TITLE_NO_CACHE, hint.title)
        assertTrue(hint.retryable)
    }

    @Test
    fun offline_no_cache_suppresses_generic_layout_failed_too() {
        // 排版失败态与离线无缓存同时成立时，根因最具体的 NoCache 压住通用「排版未出页」。
        val noCache = InkOfflinePolicy.decide(online = false, cachedPageCount = 0, failed = true)
        val slot = InkEmptySlotArbitrator.decide(
            offlineOutcome = noCache,
            bodyHint = null,
            pageState = InkTextPageState.LayoutFailed,
        )
        assertTrue(slot is InkEmptySlot.OfflineNoCache)
        assertFalse("离线无缓存胜出时通用空态不得再出", slot is InkEmptySlot.Generic)
    }

    // ─────────────────────── 边界二：横排正文空（次优先） ───────────────────────

    @Test
    fun horizontal_body_beats_generic_empty_content() {
        // 在线失败横幅态（不占整页槽）+ 横排空提示 + 通用空章态：横排正文空胜出，通用文案压住。
        val retry = InkOfflinePolicy.decide(online = true, cachedPageCount = 0, failed = true)
        val slot = InkEmptySlotArbitrator.decide(
            offlineOutcome = retry,
            bodyHint = bodyHint,
            pageState = InkTextPageState.EmptyContent,
        )

        assertTrue(slot is InkEmptySlot.HorizontalBody)
        assertEquals(
            HorizontalEmptyStates.Slot.BODY,
            (slot as InkEmptySlot.HorizontalBody).hint.slot,
        )
        assertFalse("横排正文空胜出时通用空态不得再出", slot is InkEmptySlot.Generic)
    }

    // ─────────────────────── 边界三：通用空态（末位兜底） ───────────────────────

    @Test
    fun generic_falls_back_for_each_non_ready_state() {
        // 无书 / 无章 / 空章 / 排版失败四类边界，无离线整页出口、无横排空提示时，归通用出口。
        val none = InkOfflinePolicy.decide(online = false, cachedPageCount = 5, failed = false)
        val genericStates = listOf(
            InkTextPageState.NoBook,
            InkTextPageState.NoChapter,
            InkTextPageState.EmptyContent,
            InkTextPageState.LayoutFailed,
        )
        genericStates.forEach { state ->
            val slot = InkEmptySlotArbitrator.decide(
                offlineOutcome = none,
                bodyHint = null,
                pageState = state,
            )
            assertTrue("$state 应归通用出口", slot is InkEmptySlot.Generic)
            assertEquals(state, (slot as InkEmptySlot.Generic).state)
        }
    }

    // ─────────────────────── 就绪态：不出任何整页空态 ───────────────────────

    @Test
    fun ready_emits_no_empty_slot() {
        // 正常阅读：无失败信号、横排不判空、页就绪 → Ready，三层整页空态都不许闪。
        val none = InkOfflinePolicy.decide(online = false, cachedPageCount = 5, failed = false)
        val slot = InkEmptySlotArbitrator.decide(
            offlineOutcome = none,
            bodyHint = null,
            pageState = ready,
        )
        assertEquals(InkEmptySlot.Ready, slot)
    }

    // ─────────────────── 横幅态不占用整页居中槽位 ───────────────────

    @Test
    fun retry_banner_does_not_open_full_page_empty() {
        // 在线失败只出顶部横幅；整页槽位仍交给通用态 / 就绪，不许 NoCache 整页空态串过来。
        val retry = InkOfflinePolicy.decide(online = true, cachedPageCount = 0, failed = true)
        val slot = InkEmptySlotArbitrator.decide(
            offlineOutcome = retry,
            bodyHint = null,
            pageState = ready,
        )
        assertEquals(InkEmptySlot.Ready, slot)
        assertFalse(retry is InkOfflinePolicy.OfflineOutcome.NoCache)
    }

    @Test
    fun reading_cache_banner_does_not_open_full_page_empty() {
        // 离线读缓存只出顶部横幅；本章已在手，不出整页空态。
        val readingCache = InkOfflinePolicy.decide(online = false, cachedPageCount = 7, failed = true)
        val slot = InkEmptySlotArbitrator.decide(
            offlineOutcome = readingCache,
            bodyHint = null,
            pageState = ready,
        )
        assertEquals(InkEmptySlot.Ready, slot)
    }

    @Test
    fun arbitration_always_returns_exactly_one_slot() {
        // 互斥不变式：任意组合裁决结果都恰为四个出口之一，不存在「两路同时胜出」的复合结果。
        val outcomes = listOf(
            InkOfflinePolicy.decide(online = true, cachedPageCount = 0, failed = true),
            InkOfflinePolicy.decide(online = false, cachedPageCount = 7, failed = true),
            InkOfflinePolicy.decide(online = false, cachedPageCount = 0, failed = true),
            InkOfflinePolicy.decide(online = false, cachedPageCount = 5, failed = false),
        )
        val hints = listOf(null, bodyHint)
        val states = listOf<InkTextPageState>(
            InkTextPageState.NoBook,
            InkTextPageState.NoChapter,
            InkTextPageState.EmptyContent,
            InkTextPageState.LayoutFailed,
            ready,
        )
        outcomes.forEach { outcome ->
            hints.forEach { hint ->
                states.forEach { state ->
                    val slot = InkEmptySlotArbitrator.decide(outcome, hint, state)
                    assertTrue(
                        "裁决结果必须是四个出口之一",
                        slot is InkEmptySlot.Ready ||
                            slot is InkEmptySlot.Generic ||
                            slot is InkEmptySlot.HorizontalBody ||
                            slot is InkEmptySlot.OfflineNoCache,
                    )
                }
            }
        }
    }
}
