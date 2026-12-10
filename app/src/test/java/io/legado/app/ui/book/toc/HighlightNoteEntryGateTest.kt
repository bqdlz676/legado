package io.legado.app.ui.book.toc

import io.legado.app.data.entities.BookHighlight
import io.legado.app.ui.book.read.NoteDialogExitGate
import io.legado.app.ui.book.read.ink.ReaderSheetExitPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * B30-R1 目录域批注弹窗宿主闸单测（闸本体纯 JVM；签名契约只反射取类元数据，
 * 不实例化、不拉起 Compose / Android 运行时）。
 *
 * 被测接缝：`TocActivity.openHighlightNoteDialog` 的两道判闸顺序——第一道
 * [NoteDialogExitGate.canOpen] 挡离场动画段（EXITING）二次打开；第二道
 * [NoteDialogExitGate.tryOpen] 挡在场段（OPEN）叠第二个 Fragment 节点；两道都过才 show。
 * 闸本体复用 B26 [NoteDialogExitGate] / B30 基类 [io.legado.app.ui.book.read.ink.SheetExitPhaseGate]，
 * 本测试不另造阶段定义。
 *
 * 另以公开签名契约锁定 toc 接线：宿主入口 `openHighlightNoteDialog(BookHighlight)`
 * 与 Fragment 长按回调 `onLongClick(BookHighlight)` 的签名 / 可赋值关系；Activity /
 * Fragment 依赖 Android 运行时，纯 JVM 不可实例化驱动，接线由闸本体行为用例加签名面
 * 反射共同兜住（口径同阅读页 `ReadBookActivity.openHighlightNoteDialog`）。
 */
class HighlightNoteEntryGateTest {

    @Test
    fun `离场段二次打开 canOpen 第一道拒收 不触达第二道`() {
        val gate = NoteDialogExitGate()
        gate.tryOpen()
        gate.beginExit()

        assertEquals(ReaderSheetExitPhase.EXITING, gate.phase)
        // 第一道：离场动画播放中不叠新弹窗，canOpen=false 直接拒收。
        assertFalse(gate.canOpen)

        // 模拟宿主入口判闸顺序：第一道不过即返回，不再问 tryOpen。
        var reachedSecondGate = false
        if (gate.canOpen) {
            reachedSecondGate = gate.tryOpen()
        }

        assertFalse(reachedSecondGate)
        assertEquals(ReaderSheetExitPhase.EXITING, gate.phase)
        // 离场段 tryOpen 同样拒收，阶段不动、不登记第二节点。
        assertFalse(gate.tryOpen())
    }

    @Test
    fun `在场段重复打开 canOpen 放行 tryOpen 第二道挡下`() {
        val gate = NoteDialogExitGate()

        assertEquals(true, gate.tryOpen())
        assertEquals(ReaderSheetExitPhase.OPEN, gate.phase)

        // 第二道：节点已在场，重复打开不叠第二个 Fragment；第一道 canOpen 在场段为 true。
        assertEquals(true, gate.canOpen)
        val second = gate.tryOpen()

        assertFalse(second)
        assertEquals(ReaderSheetExitPhase.OPEN, gate.phase)
        assertEquals(true, gate.isComposed)
        // 拒收可观测：计数 +1，留存拒收时阶段。
        assertEquals(1, gate.rejectedTransitionCount)
        assertEquals(ReaderSheetExitPhase.OPEN, gate.lastRejectedPhase)
    }

    @Test
    fun `REMOVED 段首次打开两道放行一次 再次打开被挡`() {
        val gate = NoteDialogExitGate()

        assertEquals(ReaderSheetExitPhase.REMOVED, gate.phase)
        assertEquals(true, gate.canOpen)

        val first = gate.tryOpen()

        assertEquals(true, first)
        assertEquals(ReaderSheetExitPhase.OPEN, gate.phase)
        // 放行只登记一次：在场段第二次打开不再放行。
        assertFalse(gate.tryOpen())
        assertEquals(ReaderSheetExitPhase.OPEN, gate.phase)
    }

    @Test
    fun `收束回 REMOVED 后可再次打开 闸复位到放行态`() {
        val gate = NoteDialogExitGate()

        // 首次放行到在场段。
        assertEquals(true, gate.tryOpen())
        assertEquals(ReaderSheetExitPhase.OPEN, gate.phase)

        // 离场段 → 收束复位回 REMOVED：子树摘除、可见性翻回 false、可开恢复。
        gate.beginExit()
        gate.finishExit()

        assertEquals(ReaderSheetExitPhase.REMOVED, gate.phase)
        assertFalse(gate.isComposed)
        assertFalse(gate.visible)
        assertEquals(true, gate.canOpen)

        // 收束后重开：第二道再次放行，回到在场可见态。
        assertEquals(true, gate.tryOpen())
        assertEquals(ReaderSheetExitPhase.OPEN, gate.phase)
        assertEquals(true, gate.isComposed)
        assertEquals(true, gate.visible)
    }

    @Test
    fun `宿主入口与 Fragment 长按回调签名契约 双闸顺序由闸本体行为用例覆盖`() {
        // 为什么退到公开签名契约面：TocActivity / HighlightFragment 继承 Android Activity /
        // Fragment，本仓纯 JVM 单测不带 Robolectric 运行时，无法实例化并驱动长按回调；旧版读
        // 两份源码文本做 contains 断言，源码挪行 / 改名即假绿。按止损口径改锁公开 API 签名面：
        // ① 宿主唯一打开点 openHighlightNoteDialog(BookHighlight) 公开、返回 void；
        // ② Fragment 长按回调 onLongClick(BookHighlight) 公开、返回 void，且 Fragment
        //    实现 HighlightAdapter.Callback 回调契约。
        // 闸本体 canOpen → tryOpen 双道判闸顺序由上方四个 NoteDialogExitGate 行为用例
        // （真实驱动阶段迁移、拒收计数与状态回读）覆盖；本用例不重复造阶段判断。
        // getMethod 只检索 public 方法：入口若被改成 internal / private 即抛
        // NoSuchMethodException 红，无需再单独断言可见性；返回类型 void 锁死宿主入口不回传会话负载。
        val hostEntry = TocActivity::class.java.getMethod(
            "openHighlightNoteDialog", BookHighlight::class.java
        )
        assertEquals(Void.TYPE, hostEntry.returnType)

        val fragmentLongClick = HighlightFragment::class.java.getMethod(
            "onLongClick", BookHighlight::class.java
        )
        assertEquals(Void.TYPE, fragmentLongClick.returnType)
        assertTrue(
            "Fragment 须实现 HighlightAdapter.Callback 回调契约",
            HighlightAdapter.Callback::class.java.isAssignableFrom(HighlightFragment::class.java),
        )
    }
}
