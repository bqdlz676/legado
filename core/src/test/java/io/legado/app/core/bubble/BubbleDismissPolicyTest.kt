package io.legado.app.core.bubble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BubbleDismissPolicy] 关闭动作收尾与位置还原校验单测（纯 JVM，只用 org.junit，不引
 * Android / ui 类型）。
 *
 * 断言回源切片-02:21（关闭不留残余 / 关闭后滚动位置与文字一字不差）、:27（返回后位置不丢
 * 不重排）、:26（原文永远在场）。每条用例标注「改坏哪条规则会让它红」。七种关闭触发、迟到
 * 结果丢弃、三次连开合偏移不累积、漂移两级降级、切书清理各成组覆盖。
 */
class BubbleDismissPolicyTest {

    // ---- 构造助手 ----

    private fun snapshot(
        token: String = "snap-1",
        anchorKey: AnchorKey? = AnchorKey(paragraphId = "p1", offset = 3, token = "晋"),
        anchor: BubbleAnchorRect = BubbleAnchorRect(500f, 600f, 80f, 40f),
        compensation: ScrollCompensation = ScrollCompensation(0f, 12f),
    ): BubbleOpenSnapshot {
        val request = BubblePlacementRequest(
            anchor = anchor,
            panel = BubblePanelSize(320f, 200f),
            viewport = BubbleViewport(0f, 0f, 1080f, 1920f),
            insets = BubbleSafeInsets(0f, 0f, 0f, 0f),
            flow = ReadingFlow.HORIZONTAL,
            mode = PlacementMode.INLINE_BUBBLE,
            scrollOffset = ScrollCompensation(0f, 0f),
        )
        return BubbleOpenSnapshot(request, anchor, compensation, anchorKey, token)
    }

    private fun req(
        trigger: DismissTrigger,
        snapshot: BubbleOpenSnapshot? = snapshot(),
        current: SheetState = SheetState.INLINE_BUBBLE,
        currentAnchor: BubbleAnchorRect? = snapshot()?.openAnchor,
        asyncInFlight: Boolean = false,
        contentReady: Boolean = true,
        currentScroll: ScrollCompensation? = null,
    ) = DismissRequest(
        snapshot = snapshot,
        trigger = trigger,
        current = current,
        currentAnchor = currentAnchor,
        currentScroll = currentScroll,
        asyncInFlight = asyncInFlight,
        contentReady = contentReady,
    )

    private fun asDismissed(o: DismissOutcome): DismissOutcome.Dismissed {
        assertTrue("应落 Dismissed，实得 $o", o is DismissOutcome.Dismissed)
        return o as DismissOutcome.Dismissed
    }

    private fun asInvalid(o: DismissOutcome): DismissOutcome.Invalid {
        assertTrue("应落 Invalid，实得 $o", o is DismissOutcome.Invalid)
        return o as DismissOutcome.Invalid
    }

    // ---- 七种关闭触发各一 ----

    @Test
    fun `点空白关闭并回滚补偿`() {
        val out = asDismissed(BubbleDismissPolicy.arbitrate(req(DismissTrigger.TAP_SCRIM)))
        assertEquals(DismissKind.RESTORE_POSITION, out.kind)
        assertNotNull(out.restore)
        // 逆补偿与首算补偿逐位抵消：首算 dy=12，回滚 dy=-12。
        assertEquals(0f, out.restore!!.rollback.dx, 1e-6f)
        assertEquals(-12f, out.restore!!.rollback.dy, 1e-6f)
        assertTrue(out.reuse.allow)
        assertTrue(out.teardown.dropLateReply)
        assertTrue(out.check is RestoreCheck.AnchorAligned)
    }

    @Test
    fun `返回键关闭并还原`() {
        val out = asDismissed(BubbleDismissPolicy.arbitrate(req(DismissTrigger.BACK_PRESSED)))
        assertEquals(DismissKind.RESTORE_POSITION, out.kind)
        assertNotNull(out.restore)
        assertTrue(out.reuse.allow)
        assertTrue(out.check is RestoreCheck.AnchorAligned)
    }

    @Test
    fun `下滑手势关闭并还原`() {
        val out = asDismissed(BubbleDismissPolicy.arbitrate(req(DismissTrigger.SWIPE_DOWN)))
        assertEquals(DismissKind.RESTORE_POSITION, out.kind)
        assertNotNull(out.restore)
        assertTrue(out.reuse.allow)
        assertTrue(out.check is RestoreCheck.AnchorAligned)
    }

    @Test
    fun `切页释放旧快照不回滚旧位置`() {
        val out = asDismissed(BubbleDismissPolicy.arbitrate(req(DismissTrigger.PAGE_TURNED)))
        assertEquals(DismissKind.RELEASE_SNAPSHOT, out.kind)
        assertNull(out.restore)
        assertFalse(out.reuse.allow)
        assertTrue(out.check is RestoreCheck.AnchorLost)
        assertEquals(AnchorRetention.RELEASED, out.teardown.snapshotRetention)
        // 切页不清本条内容缓存：同词重查可走缓存比对，只位置失效。
        assertFalse(out.teardown.clearContentCache)
    }

    @Test
    fun `切书强制清理缓存并取消在途取数`() {
        val out = asDismissed(
            BubbleDismissPolicy.arbitrate(
                req(DismissTrigger.BOOK_CHANGED, asyncInFlight = true),
            ),
        )
        assertEquals(DismissKind.RELEASE_SNAPSHOT, out.kind)
        assertNull(out.restore)
        assertTrue(out.teardown.clearContentCache)
        assertTrue(out.teardown.cancelInFlight)
        assertFalse(out.reuse.allow)
        assertTrue(out.check is RestoreCheck.AnchorLost)
    }

    @Test
    fun `超时关闭位置回原位但禁止复用`() {
        val out = asDismissed(BubbleDismissPolicy.arbitrate(req(DismissTrigger.TIMEOUT)))
        assertEquals(DismissKind.TEARDOWN_CONTENT, out.kind)
        assertNotNull(out.restore)
        assertFalse(out.reuse.allow)
        assertFalse(out.teardown.clearContentCache)
        assertTrue(out.check is RestoreCheck.AnchorAligned)
    }

    @Test
    fun `内容加载失败作废本条内容`() {
        val out = asDismissed(
            BubbleDismissPolicy.arbitrate(req(DismissTrigger.CONTENT_LOAD_FAILED)),
        )
        assertEquals(DismissKind.TEARDOWN_CONTENT, out.kind)
        assertNotNull(out.restore)
        assertFalse(out.reuse.allow)
        assertTrue(out.teardown.clearContentCache)
        assertTrue(out.check is RestoreCheck.AnchorAligned)
    }

    // ---- 迟到结果丢弃 ----

    @Test
    fun `迟到回执令牌匹配已关闭快照判过期`() {
        assertTrue(BubbleDismissPolicy.isReplyStale("snap-1", "snap-1"))
    }

    @Test
    fun `回执或快照令牌缺失按保守口径丢弃`() {
        assertTrue(BubbleDismissPolicy.isReplyStale(null, "snap-1"))
        assertTrue(BubbleDismissPolicy.isReplyStale("snap-1", null))
        assertTrue(BubbleDismissPolicy.isReplyStale("", "snap-1"))
    }

    @Test
    fun `迟到回执令牌不同不判过期`() {
        assertFalse(BubbleDismissPolicy.isReplyStale("snap-2", "snap-1"))
    }

    @Test
    fun `关闭时在途取数取消且迟到结果一律丢弃`() {
        val out = asDismissed(
            BubbleDismissPolicy.arbitrate(req(DismissTrigger.TAP_SCRIM, asyncInFlight = true)),
        )
        assertTrue(out.teardown.cancelInFlight)
        assertTrue(out.teardown.dropLateReply)
    }

    // ---- 三次连开合滚动偏移不累积 ----

    @Test
    fun `同词连续开合三次滚动净值不累积`() {
        val openCompensation = ScrollCompensation(0f, 12f)
        var openDy = 0f
        var closeRollbackDy = 0f
        repeat(3) {
            val snap = snapshot(compensation = openCompensation)
            openDy += openCompensation.dy
            val restore = RestorePlan(
                openAnchor = snap.openAnchor,
                rollback = snap.openCompensation.inverse(),
                snapshotToken = snap.token,
            )
            closeRollbackDy += restore.rollback.dy
        }
        // 三次让位 + 三次回滚逐位抵消，净值必须为零，不得叠加出滚动偏移。
        assertEquals(0f, openDy + closeRollbackDy, 1e-6f)
    }

    // ---- 还原校验：对齐 / 两级降级 / 锚点丢失 ----

    @Test
    fun `锚点无漂移判对齐`() {
        val snap = snapshot()
        val check = BubbleDismissPolicy.verifyRestore(snap, snap.openAnchor)
        assertTrue(check is RestoreCheck.AnchorAligned)
    }

    @Test
    fun `阈值内漂移降级为微调滚动`() {
        val snap = snapshot()
        val drifted = BubbleAnchorRect(502f, 603f, 80f, 40f)
        val check = BubbleDismissPolicy.verifyRestore(snap, drifted)
        assertTrue(check is RestoreCheck.Drifted)
        val d = check as RestoreCheck.Drifted
        assertEquals(DriftStrategy.FINE_TUNE_SCROLL, d.strategy)
        assertEquals(2f, d.dx, 1e-6f)
        assertEquals(3f, d.dy, 1e-6f)
    }

    @Test
    fun `超阈值漂移降级为重新定位`() {
        val snap = snapshot()
        val drifted = BubbleAnchorRect(520f, 603f, 80f, 40f)
        val check = BubbleDismissPolicy.verifyRestore(snap, drifted)
        assertTrue(check is RestoreCheck.Drifted)
        val d = check as RestoreCheck.Drifted
        assertEquals(DriftStrategy.REANCHOR, d.strategy)
    }

    @Test
    fun `当前锚点定位不到判锚点丢失`() {
        val check = BubbleDismissPolicy.verifyRestore(snapshot(), null)
        assertTrue(check is RestoreCheck.AnchorLost)
    }

    @Test
    fun `还原校验重复复算结论一致不依赖缓存`() {
        val snap = snapshot()
        val first = BubbleDismissPolicy.verifyRestore(snap, BubbleAnchorRect(502f, 603f, 80f, 40f))
        val second = BubbleDismissPolicy.verifyRestore(snap, BubbleAnchorRect(502f, 603f, 80f, 40f))
        assertEquals(first, second)
    }

    // ---- 复用 eligibility 边界 ----

    @Test
    fun `缺锚点身份键禁止连开复用`() {
        val out = asDismissed(
            BubbleDismissPolicy.arbitrate(
                req(DismissTrigger.TAP_SCRIM, snapshot = snapshot(anchorKey = null)),
            ),
        )
        assertFalse(out.reuse.allow)
    }

    @Test
    fun `内容未就绪禁止连开复用`() {
        val out = asDismissed(
            BubbleDismissPolicy.arbitrate(req(DismissTrigger.TAP_SCRIM, contentReady = false)),
        )
        assertFalse(out.reuse.allow)
    }

    // ---- 非法输入 ----

    @Test
    fun `已关闭态携带快照落非法分支`() {
        val out = BubbleDismissPolicy.arbitrate(
            req(DismissTrigger.TAP_SCRIM, current = SheetState.CLOSED),
        )
        assertTrue(out is DismissOutcome.Invalid)
        assertNull(out.restore)
        assertFalse(out.reuse.allow)
    }

    @Test
    fun `快照锚点非有限值落非法分支`() {
        val badAnchor = BubbleAnchorRect(Float.NaN, 600f, 80f, 40f)
        val out = BubbleDismissPolicy.arbitrate(
            req(DismissTrigger.TAP_SCRIM, snapshot = snapshot(anchor = badAnchor)),
        )
        assertTrue(out is DismissOutcome.Invalid)
    }

    @Test
    fun `正常关闭缺快照落非法分支`() {
        val out = BubbleDismissPolicy.arbitrate(
            req(DismissTrigger.TAP_SCRIM, snapshot = null),
        )
        assertTrue(out is DismissOutcome.Invalid)
    }

    // ---- 确定性 ----

    @Test
    fun `同一输入两次裁决结论逐字段相等`() {
        val request = req(DismissTrigger.SWIPE_DOWN, asyncInFlight = true)
        val first = BubbleDismissPolicy.arbitrate(request)
        val second = BubbleDismissPolicy.arbitrate(request)
        assertEquals(first, second)
    }

}
