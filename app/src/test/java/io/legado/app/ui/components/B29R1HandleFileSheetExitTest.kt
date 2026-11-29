package io.legado.app.ui.components

import io.legado.app.ui.book.read.NoteDialogExitGate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * B29-R1 文件分发动作面板两段式离场接线断言（纯 JVM，不依赖 Compose / Android 运行时）。
 *
 * 两层断言：
 *  - 静态回证：`HandleFileSheet.kt` 的 `InkHalfSheet` 可见性由复用的 B29 共享离场控制器
 *    派生，不再传常量 `true`；本文件未自写第二份阶段枚举 / 迁移规则（同 B18 静态闸先例）。
 *  - 守卫同款：复用 B26 [NoteDialogExitGate] 的阶段派生口径——在场段可见、离场段可见性
 *    翻 false 而子树保留、收束后摘除、收束后重开回到在场可见；迁移规则以 B30 纯 JVM 基类
 *    为唯一事实源，本测试不重复断言基类拒收计数等既有覆盖。
 */
class B29R1HandleFileSheetExitTest {

    private val sheetSource: String by lazy {
        File(sourceRoot, "io/legado/app/ui/components/HandleFileSheet.kt").readText()
    }

    @Test
    fun `可见性由离场控制器派生 不再传常量 true`() {
        val codeLines = sheetSource.lines()
            .filter { !isCommentLine(it) }
            .map { it.substringBefore("//") }
        assertFalse("InkHalfSheet 可见性形参不得再写常量 true",
            codeLines.any { it.contains("visible = true") })
        assertTrue("可见性必须接离场控制器派生值 exit.visible",
            sheetSource.contains("visible = exit.visible"))
    }

    @Test
    fun `复用共享离场控制器 不另造阶段定义`() {
        assertTrue("必须复用 B29 共享控制器工厂 rememberSheetExitController",
            sheetSource.contains("rememberSheetExitController"))
        assertFalse("本文件不得自写第二份阶段枚举",
            sheetSource.contains("enum class"))
        assertTrue("dismiss 入口必须走 beginExit 进离场段",
            sheetSource.contains("exit.beginExit()"))
        assertTrue("收束回调必须 finishExit 后再交宿主摘窗口",
            sheetSource.contains("exit.finishExit()"))
        assertTrue("收束延时必须取 HalfSheet 两段时长常数",
            sheetSource.contains("HalfSheetAnchors.MASK_DURATION_MS") &&
                sheetSource.contains("HalfSheetAnchors.RISE_DURATION_MS"))
    }

    @Test
    fun `在场段可见 子树保留 可接受打开`() {
        val gate = NoteDialogExitGate()

        gate.open()

        assertTrue(gate.visible)
        assertTrue(gate.isComposed)
        assertTrue(gate.canOpen)
    }

    @Test
    fun `离场段可见性翻 false 子树仍保留`() {
        val gate = NoteDialogExitGate()
        gate.open()

        gate.beginExit()

        // 关闭瞬间子树保留：离场段仍按原内容组合；可见性已翻 false，播组件内离场动画。
        assertTrue(gate.isComposed)
        assertFalse(gate.visible)
        assertFalse(gate.canOpen)
    }

    @Test
    fun `收束后摘除子树 可再次打开`() {
        val gate = NoteDialogExitGate()
        gate.open()
        gate.beginExit()

        gate.finishExit()

        assertFalse(gate.isComposed)
        assertFalse(gate.visible)
        assertTrue(gate.canOpen)

        gate.open()
        assertTrue(gate.visible)
        assertTrue(gate.isComposed)
    }

    private fun isCommentLine(line: String): Boolean {
        val trimmed = line.trim()
        return trimmed.startsWith("*") || trimmed.startsWith("//") || trimmed.startsWith("/*")
    }

    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }
}
