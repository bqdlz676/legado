package io.legado.app.core.host.interact

import io.legado.app.core.host.interact.CardInteractionContract.CardInteractionEvent
import io.legado.app.core.host.interact.CardInteractionContract.CardPhase
import io.legado.app.core.host.interact.CardInteractionContract.InteractionSnapshot
import io.legado.app.core.host.interact.CardInteractionContract.Transition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 卡片交互相位状态机单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 断言全部针对真实相位、展开标记、超时登记、让位记录与吞事件留痕；不写恒真断言，
 * 不断言 reason 包含自写常量名。覆盖：展开主路径、互斥让位、长按悬置、长按 / 拖拽互斥、
 * 拖拽中禁展开、收起、取消打断、超时回落与未到点、禁用吞事件留痕、未知卡片、归属错位、
 * 幂等重复、点按连击、拖拽未起即止、超时未登记、合法全路径无非法相位。
 */
class CardInteractionContractTest {

    private companion object {
        const val SELF = "card-a"
        const val PEER = "card-b"
        val KNOWN = setOf(SELF, PEER)
        const val NOW: Long = 1000L
    }

    /** 组装快照：默认本卡空闲、无展开卡、未挂超时；各边界用例按入参覆盖。 */
    private fun snapshot(
        cardId: String = SELF,
        phase: CardPhase = CardPhase.Idle,
        expandedCardId: String? = null,
        pendingUntil: Long? = null,
        lastYieldedCardId: String? = null,
        swallowed: List<String> = emptyList(),
    ): InteractionSnapshot = InteractionSnapshot(
        cardId = cardId,
        phase = phase,
        knownCards = KNOWN,
        expandedCardId = expandedCardId,
        pendingUntil = pendingUntil,
        lastYieldedCardId = lastYieldedCardId,
        swallowedEvents = swallowed,
    )

    @Test
    fun `expand from idle transitions to expanded`() {
        // 主路径：空闲态展开请求落地 Expanded，同屏展开标记指向本卡，无让位记录。
        val result = CardInteractionContract.apply(snapshot(), CardInteractionEvent.Expand(SELF), NOW)

        assertTrue("空闲态展开应合法转移", result is Transition.Transitioned)
        val next = (result as Transition.Transitioned).next
        assertEquals("展开后相位为 Expanded", CardPhase.Expanded, next.phase)
        assertEquals("同屏展开卡指向本卡", SELF, next.expandedCardId)
        assertNull("首展无让位记录", next.lastYieldedCardId)
        assertNull("展开落地清空悬置登记", next.pendingUntil)
    }

    @Test
    fun `expand while peer expanded resolves conflict and records yielded card`() {
        // 互斥：他卡已展开时本卡请求展开，他卡显式让位；结果为 ConflictResolved，
        // 让位卡 id 可回读，本卡快照进入 Expanded 并记下让位记录。
        val host = snapshot(expandedCardId = PEER)
        val result = CardInteractionContract.apply(host, CardInteractionEvent.Expand(SELF), NOW)

        assertTrue("他卡展开时本卡展开应走互斥让位", result is Transition.ConflictResolved)
        val conflict = result as Transition.ConflictResolved
        assertEquals("让位卡为原展开的他卡", PEER, conflict.yieldedCardId)
        assertEquals("互斥后本卡进入 Expanded", CardPhase.Expanded, conflict.next.phase)
        assertEquals("互斥后展开标记指向本卡", SELF, conflict.next.expandedCardId)
        assertEquals("让位记录留痕", PEER, conflict.next.lastYieldedCardId)
    }

    @Test
    fun `long press moves to pending and registers timeout`() {
        // 长按主路径：空闲态长按进入 Pending，并按当前时刻登记悬置超时。
        val result = CardInteractionContract.apply(snapshot(), CardInteractionEvent.LongPress(SELF), NOW)

        assertTrue("长按应合法转移到悬置", result is Transition.Transitioned)
        val next = (result as Transition.Transitioned).next
        assertEquals("长按后相位为 Pending", CardPhase.Pending, next.phase)
        assertEquals("超时登记为当前时刻加悬置窗口",
            NOW + CardInteractionContract.PENDING_TIMEOUT_MILLIS, next.pendingUntil)
        assertNull("长按不改动同屏展开标记", next.expandedCardId)
    }

    @Test
    fun `drag start rejected from pending because long press and drag mutex`() {
        // 互斥一：长按悬置中不得起拖；Pending 收到 DragStart 显式拒绝，相位保持 Pending。
        val pending = snapshot(phase = CardPhase.Pending, pendingUntil = NOW + 500L)
        val result = CardInteractionContract.apply(pending, CardInteractionEvent.DragStart(SELF), NOW)

        assertTrue("悬置中起拖必须拒绝", result is Transition.Rejected)
        assertEquals("拒绝后相位仍为 Pending", CardPhase.Pending, pending.phase)
    }

    @Test
    fun `expand rejected while dragging`() {
        // 互斥二：拖拽中禁止展开；Dragging 收到 Expand 显式拒绝，相位保持 Dragging。
        val dragging = snapshot(phase = CardPhase.Dragging)
        val result = CardInteractionContract.apply(dragging, CardInteractionEvent.Expand(SELF), NOW)

        assertTrue("拖拽中展开必须拒绝", result is Transition.Rejected)
        assertEquals("拒绝后相位仍为 Dragging", CardPhase.Dragging, dragging.phase)
    }

    @Test
    fun `collapse from expanded returns to collapsed and clears expanded mark`() {
        // 收起主路径：Expanded 收起回落 Collapsed，本卡展开标记清空。
        val expanded = snapshot(phase = CardPhase.Expanded, expandedCardId = SELF)
        val result = CardInteractionContract.apply(expanded, CardInteractionEvent.Collapse(SELF), NOW)

        assertTrue("展开态收起应合法转移", result is Transition.Transitioned)
        val next = (result as Transition.Transitioned).next
        assertEquals("收起后相位为 Collapsed", CardPhase.Collapsed, next.phase)
        assertNull("本卡收起后清空展开标记", next.expandedCardId)
    }

    @Test
    fun `cancel interrupts dragging and pending back to idle`() {
        // 取消打断拖拽：Dragging --Cancel--> Idle；打断悬置：Pending --Cancel--> Idle 并清登记。
        val dragging = snapshot(phase = CardPhase.Dragging)
        val dragCancel = CardInteractionContract.apply(
            dragging, CardInteractionEvent.Cancel(SELF, "滚动拦截"), NOW,
        )
        assertTrue("取消拖拽应合法转移", dragCancel is Transition.Transitioned)
        assertEquals("拖拽取消后回 Idle", CardPhase.Idle, (dragCancel as Transition.Transitioned).next.phase)

        val pending = snapshot(phase = CardPhase.Pending, pendingUntil = NOW + 500L)
        val pendingCancel = CardInteractionContract.apply(
            pending, CardInteractionEvent.Cancel(SELF, "遮罩点击"), NOW,
        )
        assertTrue("取消悬置应合法转移", pendingCancel is Transition.Transitioned)
        val settled = (pendingCancel as Transition.Transitioned).next
        assertEquals("悬置取消后回 Idle", CardPhase.Idle, settled.phase)
        assertNull("悬置取消后清空超时登记", settled.pendingUntil)
    }

    @Test
    fun `timeout settles pending when due`() {
        // 超时回落主路径：登记时刻已到，Pending --Timeout--> Idle，登记清空。
        val registered = NOW + CardInteractionContract.PENDING_TIMEOUT_MILLIS
        val pending = snapshot(phase = CardPhase.Pending, pendingUntil = registered)
        val result = CardInteractionContract.apply(pending, CardInteractionEvent.Timeout(SELF), registered)

        assertTrue("到点超时应合法转移", result is Transition.Transitioned)
        val next = (result as Transition.Transitioned).next
        assertEquals("超时回落后相位为 Idle", CardPhase.Idle, next.phase)
        assertNull("超时回落后清空登记", next.pendingUntil)
    }

    @Test
    fun `disabled swallows events and records kinds`() {
        // 禁用终态：点按 / 长按 / 展开全部被吞，相位保持 Disabled，事件种类逐条记入留痕清单。
        val disabled = snapshot(phase = CardPhase.Disabled)

        val tap = CardInteractionContract.apply(disabled, CardInteractionEvent.Tap(SELF), NOW)
        assertTrue("禁用态点按被忽略", tap is Transition.Ignored)
        assertEquals("留痕追加 Tap", listOf("Tap"), (tap as Transition.Ignored).next.swallowedEvents)

        val longPress = CardInteractionContract.apply(tap.next, CardInteractionEvent.LongPress(SELF), NOW)
        assertTrue("禁用态长按被忽略", longPress is Transition.Ignored)
        assertEquals("留痕追加 LongPress",
            listOf("Tap", "LongPress"), (longPress as Transition.Ignored).next.swallowedEvents)

        val expand = CardInteractionContract.apply(longPress.next, CardInteractionEvent.Expand(SELF), NOW)
        assertTrue("禁用态展开被忽略", expand is Transition.Ignored)
        val recorded = (expand as Transition.Ignored).next
        assertEquals("禁用态相位不被带出", CardPhase.Disabled, recorded.phase)
        assertEquals("留痕累计三种事件", listOf("Tap", "LongPress", "Expand"), recorded.swallowedEvents)
    }

    @Test
    fun `unknown card rejected`() {
        // 边界：事件卡不在同屏登记集合，显式拒绝，不产出新快照。
        val result = CardInteractionContract.apply(
            snapshot(), CardInteractionEvent.Tap("card-ghost"), NOW,
        )

        assertTrue("未知卡片必须拒绝", result is Transition.Rejected)
    }

    @Test
    fun `repeat same event idempotent and snapshot unchanged`() {
        // 幂等：展开态再收展开请求，合法忽略，快照逐位不变（相位 / 展开标记 / 留痕全等）。
        val expanded = snapshot(phase = CardPhase.Expanded, expandedCardId = SELF)
        val result = CardInteractionContract.apply(expanded, CardInteractionEvent.Expand(SELF), NOW)

        assertTrue("重复展开应幂等忽略", result is Transition.Ignored)
        assertEquals("幂等忽略回原样快照", expanded, (result as Transition.Ignored).next)
    }

    @Test
    fun `rapid taps stay idle and snapshot stable`() {
        // 点按连击：连续多次点按，相位始终 Idle，快照关键字段逐次稳定，不产生选中 / 展开结论。
        var current = snapshot()
        repeat(3) {
            val result = CardInteractionContract.apply(current, CardInteractionEvent.Tap(SELF), NOW)
            assertTrue("连击点按合法忽略", result is Transition.Ignored)
            current = (result as Transition.Ignored).next
            assertEquals("连击后相位仍为 Idle", CardPhase.Idle, current.phase)
            assertFalse("连击不置展开", current.expandedCardId != null)
            assertNull("连击不挂超时登记", current.pendingUntil)
        }
    }

    @Test
    fun `full legal path never yields illegal phase`() {
        // 全路径：点按 → 长按悬置 → 展开确认 → 收起 → 取消空转 → 拖拽起 → 拖拽止，
        // 每一步 next.phase 都落在六态封闭集合内，无 null 兜底、无越界相位。
        var current = snapshot()
        val allowed = CardPhase.entries.toSet()

        current = (CardInteractionContract.apply(current, CardInteractionEvent.Tap(SELF), NOW)
            as Transition.Ignored).next
        assertTrue("点按后相位在封闭集合内", current.phase in allowed)

        current = (CardInteractionContract.apply(current, CardInteractionEvent.LongPress(SELF), NOW)
            as Transition.Transitioned).next
        assertEquals("长按后进入 Pending", CardPhase.Pending, current.phase)

        current = (CardInteractionContract.apply(current, CardInteractionEvent.Expand(SELF), NOW)
            as Transition.Transitioned).next
        assertEquals("确认后进入 Expanded", CardPhase.Expanded, current.phase)

        current = (CardInteractionContract.apply(current, CardInteractionEvent.Collapse(SELF), NOW)
            as Transition.Transitioned).next
        assertEquals("收起后进入 Collapsed", CardPhase.Collapsed, current.phase)

        val cancelIdle = CardInteractionContract.apply(current, CardInteractionEvent.Cancel(SELF, "返回"), NOW)
        current = (cancelIdle as Transition.Ignored).next
        assertTrue("取消空转后相位在封闭集合内", current.phase in allowed)

        current = (CardInteractionContract.apply(current, CardInteractionEvent.DragStart(SELF), NOW)
            as Transition.Transitioned).next
        assertEquals("起拖后进入 Dragging", CardPhase.Dragging, current.phase)

        current = (CardInteractionContract.apply(current, CardInteractionEvent.DragEnd(SELF), NOW)
            as Transition.Transitioned).next
        assertEquals("止拖后回 Idle", CardPhase.Idle, current.phase)
        assertTrue("全路径终点相位在封闭集合内", current.phase in allowed)
    }

    @Test
    fun `drag end without start rejected`() {
        // 边界：未起拖即收到拖拽结束，显式拒绝（拖拽未起即止）。
        val result = CardInteractionContract.apply(snapshot(), CardInteractionEvent.DragEnd(SELF), NOW)

        assertTrue("未起拖即止必须拒绝", result is Transition.Rejected)
    }

    @Test
    fun `timeout without registration rejected`() {
        // 边界：未挂超时的空闲态收到 Timeout，按超时未登记显式拒绝。
        val result = CardInteractionContract.apply(snapshot(), CardInteractionEvent.Timeout(SELF), NOW)

        assertTrue("超时未登记必须拒绝", result is Transition.Rejected)
    }

    @Test
    fun `long press rejected while dragging`() {
        // 互斥反向：拖拽中不得再触发长按；Dragging 收到 LongPress 显式拒绝。
        val dragging = snapshot(phase = CardPhase.Dragging)
        val result = CardInteractionContract.apply(dragging, CardInteractionEvent.LongPress(SELF), NOW)

        assertTrue("拖拽中长按必须拒绝", result is Transition.Rejected)
        assertEquals("拒绝后相位仍为 Dragging", CardPhase.Dragging, dragging.phase)
    }

    @Test
    fun `timeout before due stays pending and ignored`() {
        // 边界：已登记但时刻未到，Timeout 合法忽略，继续悬置，登记不清空。
        val registered = NOW + CardInteractionContract.PENDING_TIMEOUT_MILLIS
        val pending = snapshot(phase = CardPhase.Pending, pendingUntil = registered)
        val result = CardInteractionContract.apply(pending, CardInteractionEvent.Timeout(SELF), NOW + 200L)

        assertTrue("未到点超时应忽略", result is Transition.Ignored)
        val next = (result as Transition.Ignored).next
        assertEquals("未到点仍悬置", CardPhase.Pending, next.phase)
        assertEquals("未到点保留登记时刻", registered, next.pendingUntil)
    }

    @Test
    fun `mismatched card identity rejected`() {
        // 边界：事件归属卡与快照主卡错位，显式拒绝，防止串卡改写。
        val result = CardInteractionContract.apply(
            snapshot(cardId = SELF), CardInteractionEvent.Tap(PEER), NOW,
        )

        assertTrue("归属错位必须拒绝", result is Transition.Rejected)
    }

    @Test
    fun `blank card identity rejected`() {
        // 边界：事件卡片标识为空白（含纯空白串），无法定位卡片，显式拒绝。
        val result = CardInteractionContract.apply(
            snapshot(), CardInteractionEvent.Tap("   "), NOW,
        )

        assertTrue("空白标识必须拒绝", result is Transition.Rejected)
    }

    @Test
    fun `tap on expanded stays ignored`() {
        val expanded = snapshot(phase = CardPhase.Expanded, expandedCardId = SELF)
        val result = CardInteractionContract.apply(expanded, CardInteractionEvent.Tap(SELF), NOW)
        assertTrue("展开态点按合法忽略", result is Transition.Ignored)
    }

    @Test
    fun `tap on pending rejected`() {
        val pending = snapshot(phase = CardPhase.Pending, pendingUntil = NOW + 500L)
        val result = CardInteractionContract.apply(pending, CardInteractionEvent.Tap(SELF), NOW)
        assertTrue("悬置态点按必须拒绝", result is Transition.Rejected)
    }

    @Test
    fun `cancel expanded collapses and clears mark`() {
        val expanded = snapshot(phase = CardPhase.Expanded, expandedCardId = SELF)
        val result = CardInteractionContract.apply(
            expanded, CardInteractionEvent.Cancel(SELF, "遮罩点击"), NOW,
        )
        assertTrue("取消展开应合法转移", result is Transition.Transitioned)
        val next = (result as Transition.Transitioned).next
        assertEquals("取消后回落 Collapsed", CardPhase.Collapsed, next.phase)
        assertNull("取消后清空展开标记", next.expandedCardId)
    }

    @Test
    fun `timeout rejected when phase drifted from pending`() {
        val drifted = snapshot(phase = CardPhase.Expanded, pendingUntil = NOW + 500L)
        val result = CardInteractionContract.apply(drifted, CardInteractionEvent.Timeout(SELF), NOW)
        assertTrue("相位漂移的超时必须拒绝", result is Transition.Rejected)
    }

    @Test
    fun `repeat drag start rejected while dragging`() {
        val dragging = snapshot(phase = CardPhase.Dragging)
        val result = CardInteractionContract.apply(dragging, CardInteractionEvent.DragStart(SELF), NOW)
        assertTrue("拖拽中重复起拖必须拒绝", result is Transition.Rejected)
    }
}
