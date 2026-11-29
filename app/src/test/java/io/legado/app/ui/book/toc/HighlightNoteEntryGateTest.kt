package io.legado.app.ui.book.toc

import io.legado.app.ui.book.read.NoteDialogExitGate
import io.legado.app.ui.book.read.ink.ReaderSheetExitPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * B30-R1 目录域批注弹窗宿主闸单测（纯 JVM，不依赖 Compose / Android 运行时）。
 *
 * 被测接缝：`TocActivity.openHighlightNoteDialog` 的两道判闸顺序——第一道
 * [NoteDialogExitGate.canOpen] 挡离场动画段（EXITING）二次打开；第二道
 * [NoteDialogExitGate.tryOpen] 挡在场段（OPEN）叠第二个 Fragment 节点；两道都过才 show。
 * 闸本体复用 B26 [NoteDialogExitGate] / B30 基类 [io.legado.app.ui.book.read.ink.SheetExitPhaseGate]，
 * 本测试不另造阶段定义。
 *
 * 另以文本回源断言锁定 toc 接线：Fragment 长按收口到宿主入口，宿主持有唯一闸实例，
 * Fragment 侧不再直接实例化弹窗（口径同阅读页 `ReadBookActivity.openHighlightNoteDialog`）。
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

        assertTrue(gate.tryOpen())
        assertEquals(ReaderSheetExitPhase.OPEN, gate.phase)

        // 第二道：节点已在场，重复打开不叠第二个 Fragment；第一道 canOpen 在场段为 true。
        assertTrue(gate.canOpen)
        val second = gate.tryOpen()

        assertFalse(second)
        assertEquals(ReaderSheetExitPhase.OPEN, gate.phase)
        assertTrue(gate.isComposed)
        // 拒收可观测：计数 +1，留存拒收时阶段。
        assertEquals(1, gate.rejectedTransitionCount)
        assertEquals(ReaderSheetExitPhase.OPEN, gate.lastRejectedPhase)
    }

    @Test
    fun `REMOVED 段首次打开两道放行一次 再次打开被挡`() {
        val gate = NoteDialogExitGate()

        assertEquals(ReaderSheetExitPhase.REMOVED, gate.phase)
        assertTrue(gate.canOpen)

        val first = gate.tryOpen()

        assertTrue(first)
        assertEquals(ReaderSheetExitPhase.OPEN, gate.phase)
        // 放行只登记一次：在场段第二次打开不再放行。
        assertFalse(gate.tryOpen())
        assertEquals(ReaderSheetExitPhase.OPEN, gate.phase)
    }

    @Test
    fun `收束回 REMOVED 后可再次打开 闸复位到放行态`() {
        val gate = NoteDialogExitGate()

        // 首次放行到在场段。
        assertTrue(gate.tryOpen())
        assertEquals(ReaderSheetExitPhase.OPEN, gate.phase)

        // 离场段 → 收束复位回 REMOVED：子树摘除、可见性翻回 false、可开恢复。
        gate.beginExit()
        gate.finishExit()

        assertEquals(ReaderSheetExitPhase.REMOVED, gate.phase)
        assertFalse(gate.isComposed)
        assertFalse(gate.visible)
        assertTrue(gate.canOpen)

        // 收束后重开：第二道再次放行，回到在场可见态。
        assertTrue(gate.tryOpen())
        assertEquals(ReaderSheetExitPhase.OPEN, gate.phase)
        assertTrue(gate.isComposed)
        assertTrue(gate.visible)
    }

    @Test
    fun `toc 接线收口到宿主闸 Fragment 不直接实例化弹窗`() {
        val fragment = projectFile(
            "src/main/java/io/legado/app/ui/book/toc/HighlightFragment.kt"
        ).readText()
        val activity = projectFile(
            "src/main/java/io/legado/app/ui/book/toc/TocActivity.kt"
        ).readText()

        // Fragment 长按委托宿主入口，不在自身侧持有闸实例。
        assertTrue(fragment.contains("(activity as? TocActivity)?.openHighlightNoteDialog(highlight)"))
        assertFalse(fragment.contains("showDialogFragment(HighlightNoteDialog"))
        assertFalse(fragment.contains("NoteDialogExitGate()"))

        // 宿主持有唯一闸实例，入口按 canOpen → tryOpen 双闸顺序判过才 show。
        assertTrue(activity.contains("private val noteEntryGate = NoteDialogExitGate()"))
        assertTrue(activity.contains("if (!noteEntryGate.canOpen) return"))
        assertTrue(activity.contains("if (!noteEntryGate.tryOpen()) return"))
        assertTrue(activity.contains("showDialogFragment(HighlightNoteDialog(highlight))"))
        // 阶段镜像随宿主注册：恢复在场回 OPEN，摘除进离场段后延时收束。
        assertTrue(activity.contains("registerNoteEntryGateMirror()"))
        assertTrue(activity.contains("noteEntryGate.beginExit()"))
        assertTrue(activity.contains("noteEntryGate.finishExit()"))
    }

    private fun projectFile(pathInApp: String): File =
        listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")
}
