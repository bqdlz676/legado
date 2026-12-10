package io.legado.app.ui.main

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架滚动锚点状态机回归 pin 契约测试（决策表钉既有行为；纯 JVM，只用 org.junit，不引 Android / Compose 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义，只把 [ScrollAnchorState] / [ScrollAnchorKeeper] 既有公开入口
 * 尚未被 [ScrollAnchorKeeperTest] 按行号钉死的分支逐条补钉：每条断言注释标注被 pin 的源码文件与
 * 行号；阈值沿用既有实现，不新增口径。
 *
 * 〔与既有测试分工〕存锚覆盖、同位置幂等、恢复命中、两类钳回、回顶清锚、五条保存 / 恢复拒绝分支、
 * 落地确认收口等主路径已由 [ScrollAnchorKeeperTest] 覆盖；本件只补：常量钉值、偏移零值等值放行、
 * 末位索引等值放行、非持锚态确认 / 回顶幂等、比例换算零索引兜底、拒绝态 stateBefore 留痕、空序列边界。
 */
class MainPinScrollAnchorContractTest {

    private fun accepted(result: AnchorKeeperResult): ScrollAnchorState {
        assertTrue("事件应被接受：$result", result is AnchorKeeperResult.Accepted)
        return (result as AnchorKeeperResult.Accepted).state
    }

    private fun rejected(
        result: AnchorKeeperResult,
        reason: AnchorRejectReason,
    ): ScrollAnchorState {
        assertTrue("事件应被拒绝：$result", result is AnchorKeeperResult.Rejected)
        val rejected = result as AnchorKeeperResult.Rejected
        assertEquals(reason, rejected.reason)
        return rejected.state
    }

    private fun save(
        state: ScrollAnchorState,
        index: Int,
        offset: Int,
        count: Int,
        now: Long = 1000L,
    ): ScrollAnchorState = accepted(
        ScrollAnchorKeeper.reduce(
            state,
            ScrollAnchorEvent.Save(index, offset, count, now),
        ),
    )

    // ---- 常量钉值 ----

    /** 锚点叠加上限 1 条、偏移下限 0、初始态无锚点；均沿用既有实现，不新增口径。 */
    @Test
    fun pin_constantsSlotLimitOffsetMinAndInitial() {
        // ScrollAnchorState.kt:140 ANCHOR_SLOT_LIMIT = 1（兜底取值，规格切片-10 未给缓存条数）
        assertEquals(1, ScrollAnchorState.ANCHOR_SLOT_LIMIT)
        // ScrollAnchorState.kt:143 OFFSET_MIN_PIXELS = 0
        assertEquals(0, ScrollAnchorState.OFFSET_MIN_PIXELS)
        // ScrollAnchorState.kt:146 Initial = NoAnchor
        assertTrue(ScrollAnchorState.Initial is ScrollAnchorState.NoAnchor)
    }

    // ---- 偏移零值等值放行 ----

    /** 偏移等于下限 0 属合法保存；判定为严格小于下限才拒绝，等值不拦。 */
    @Test
    fun pin_saveAtOffsetZeroAccepted() {
        // ScrollAnchorKeeper.kt:73-74 offsetPixels < OFFSET_MIN_PIXELS 才拒（等值放行）
        val state = save(ScrollAnchorState.Initial, index = 2, offset = 0, count = 8)
        assertTrue(state is ScrollAnchorState.Saved)
        assertEquals(0, (state as ScrollAnchorState.Saved).anchor.offsetPixels)
    }

    // ---- 末位索引等值放行 / 越界拒绝 ----

    /** 索引 = 条目数 - 1 落在在册区间内放行；索引 = 条目数即越界，保存拒绝。 */
    @Test
    fun pin_saveLastValidIndexAcceptedAndOutOfEndRejected() {
        // ScrollAnchorKeeper.kt:79-80 firstVisibleIndex >= itemCount 落 INDEX_AFTER_END_ON_SAVE
        val last = save(ScrollAnchorState.Initial, index = 7, offset = 4, count = 8)
        assertTrue(last is ScrollAnchorState.Saved)
        assertEquals(7, (last as ScrollAnchorState.Saved).anchor.firstVisibleIndex)

        val result = ScrollAnchorKeeper.reduce(
            ScrollAnchorState.Initial,
            ScrollAnchorEvent.Save(firstVisibleIndex = 8, offsetPixels = 0, itemCount = 8, savedAtMillis = 1L),
        )
        rejected(result, AnchorRejectReason.INDEX_AFTER_END_ON_SAVE)
    }

    // ---- 非持锚态确认幂等 ----

    /** 无锚点态下发落地确认属幂等放行，快照原样返回，不凭空造锚点。 */
    @Test
    fun pin_confirmOnNoAnchorIsIdempotentNoOp() {
        // ScrollAnchorKeeper.kt:163 else -> Accepted(state)（Restoring / Clamped 之外幂等）
        val state: ScrollAnchorState = ScrollAnchorState.NoAnchor
        val result = ScrollAnchorKeeper.reduce(state, ScrollAnchorEvent.RestoreConfirmed)
        val next = accepted(result)
        assertSame(state, next)
        assertTrue(next is ScrollAnchorState.NoAnchor)
    }

    // ---- 非回顶态回顶落地幂等 ----

    /** 已存锚点态下发回顶落地不改动状态；回顶收口只在 Topping 态发生。 */
    @Test
    fun pin_topReachedOnSavedStateIsIdempotentNoOp() {
        // ScrollAnchorKeeper.kt:171-173 TopReached：仅 Topping → NoAnchor，其余 else 原样放行
        val saved = save(ScrollAnchorState.Initial, index = 3, offset = 24, count = 10)
        val next = accepted(ScrollAnchorKeeper.reduce(saved, ScrollAnchorEvent.TopReached))
        assertSame(saved, next)
        assertTrue(next is ScrollAnchorState.Saved)
    }

    // ---- 比例换算零索引兜底 ----

    /** 保存索引为 0 时数据源变短，换算结果钉在 0，不出现负索引。 */
    @Test
    fun pin_shrinkProportionalZeroIndexStaysZero() {
        // ScrollAnchorKeeper.kt:196-198 proportionalIndex：oldIndex <= 0 直接返回 0
        val saved = save(ScrollAnchorState.Initial, index = 0, offset = 5, count = 10)
        val state = accepted(
            ScrollAnchorKeeper.reduce(saved, ScrollAnchorEvent.Restore(itemCount = 4)),
        )
        assertTrue(state is ScrollAnchorState.RestoredClamped)
        val clamped = state as ScrollAnchorState.RestoredClamped
        assertEquals(AnchorClampReason.ITEMS_SHRANK, clamped.reason)
        assertEquals(0, clamped.anchor.firstVisibleIndex)
        assertEquals(5, clamped.anchor.offsetPixels)
    }

    // ---- 恢复命中字段留痕 ----

    /** 区间内命中进 Restoring：锚点索引 / 偏移 / 保存时条数原样保留，不做换算。 */
    @Test
    fun pin_restoreHitKeepsAnchorAndSavedCount() {
        val saved = save(ScrollAnchorState.Initial, index = 4, offset = 18, count = 12)
        val state = accepted(
            ScrollAnchorKeeper.reduce(saved, ScrollAnchorEvent.Restore(itemCount = 12)),
        )
        // ScrollAnchorKeeper.kt:133-137 Restoring(anchor, itemCountAtSave = oldCount)
        assertTrue(state is ScrollAnchorState.Restoring)
        val restoring = state as ScrollAnchorState.Restoring
        assertEquals(4, restoring.anchor.firstVisibleIndex)
        assertEquals(18, restoring.anchor.offsetPixels)
        assertEquals(12, restoring.itemCountAtSave)
    }

    // ---- 拒绝态保留拒绝前快照 ----

    /** 保存越界被拒后，拒绝结果原样保留拒绝前快照（prior），便于改输入后重试。 */
    @Test
    fun pin_rejectedSaveKeepsStateBeforeAnchor() {
        val prior = save(ScrollAnchorState.Initial, index = 2, offset = 9, count = 8)
        val result = ScrollAnchorKeeper.reduce(
            prior,
            ScrollAnchorEvent.Save(firstVisibleIndex = 20, offsetPixels = 0, itemCount = 8, savedAtMillis = 4000L),
        )
        val state = rejected(result, AnchorRejectReason.INDEX_AFTER_END_ON_SAVE)
        // ScrollAnchorState.kt:126-129 Rejected(reason, stateBefore)；ScrollAnchorKeeper.kt:80 原样回 state
        // 【待规格】现行 keeper 把拒绝前快照挂在结果包装层 AnchorKeeperResult.Rejected.state，
        // 未包成 ScrollAnchorState.Rejected；本断言照钉既有状态级 Rejected 口径，当前会红，
        // 待生产件补齐 State.Rejected 包装层（或决策表改判为包装层留痕）后再收口。
        assertTrue(state is ScrollAnchorState.Rejected)
        val rejectedState = state as ScrollAnchorState.Rejected
        assertEquals(prior, rejectedState.stateBefore)
        assertEquals(2, (rejectedState.stateBefore as ScrollAnchorState.Saved).anchor.firstVisibleIndex)
    }

    // ---- 空序列边界 ----

    /** 空事件序列原样返回初始态，便于宿主回放事件日志。 */
    @Test
    fun pin_emptyEventSequenceReturnsInitial() {
        // ScrollAnchorKeeper.kt:52-60 reduceAll：空循环不改动 current
        val state = ScrollAnchorKeeper.reduceAll(ScrollAnchorState.Initial, emptyList())
        assertEquals(ScrollAnchorState.Initial, state)
        assertTrue(state is ScrollAnchorState.NoAnchor)
    }
}