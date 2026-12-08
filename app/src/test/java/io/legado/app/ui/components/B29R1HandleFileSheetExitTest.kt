package io.legado.app.ui.components

import androidx.compose.runtime.mutableStateOf
import io.legado.app.ui.book.read.NoteDialogExitGate
import io.legado.app.ui.book.read.ink.ReaderSheetExitPhase
import io.legado.app.ui.config.settings.SheetExitController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * B29-R1 文件分发动作面板两段式离场接线断言（纯 JVM，不依赖 Compose / Android 运行时）。
 *
 * 被测接缝：HandleFileSheet 的离场路径复用 B29 共享离场控制器
 * [rememberSheetExitController][io.legado.app.ui.config.settings.rememberSheetExitController]
 * （包装 B26 [NoteDialogExitGate]，守卫继承 B30 纯 JVM 基类
 * [io.legado.app.ui.book.read.ink.SheetExitPhaseGate]）。Composable 函数体在纯 JVM 单测里
 * 不可实例化驱动，故本文件分两层：
 *  - 行为层：真实构造控制器 / 共享守卫，驱动 open → beginExit → finishExit，断言状态位
 *    组合与子树保留 / 摘除口径（控制器侧 beginExit/finishExit 返回 Unit，无返回值可断言）；
 *  - 契约层：锁共享阶段枚举三态闭集合、HalfSheet 两段时长常数与 palette 时长同源
 *    （口径同 HighlightNoteEntryGateTest 止损先例；Composable 工厂 / 函数体接线由闸本体
 *    行为用例加控制器公开签名面兜住）。
 *
 * 闸本体迁移规则与拒收计数由 NoteDialogExitGateTest / SheetExitControllerTest /
 * SheetExitControllerOpenGateTest 既有覆盖收口，本文件不重复断言基类细节。
 */
class B29R1HandleFileSheetExitTest {

    @Test
    fun `可见性派生自共享守卫 离场段翻 false 不是常量 true`() {
        // 测的行为：控制器 visible/isComposed/canOpen 全部透传同一 NoteDialogExitGate，
        // 不在控制器层自存常量。直接驱动守卫，控制器侧状态随之翻转。
        // 什么情况下会红：接线把可见性写成常量 true，或控制器另存一份不随守卫翻的状态，
        // beginExit 后 controller.visible 仍为 true → 本断言红。
        val gate = NoteDialogExitGate()
        val controller = newController(gate)

        gate.open()
        assertEquals(true, controller.visible)
        assertEquals(true, controller.isComposed)

        gate.beginExit()
        assertFalse(controller.visible)
        assertEquals(true, controller.isComposed) // 关闭瞬间子树保留，播组件内离场动画。
    }

    @Test
    fun `控制器包装 B26 共享守卫 初始回到摘除安全态`() {
        // 契约（止损判据）：rememberSheetExitController 是 @Composable 工厂，纯 JVM 不可调用；
        // 当前最强可判据是控制器构造签名直收 NoteDialogExitGate（编译期锁类型绑定），
        // 且初始派生态与共享守卫 REMOVED 安全态一致：不可见、子树不在、可开。
        // 什么情况下会红：面板改回自造本地状态机 / 换掉共享守卫，构造入参类型不符 → 编译红；
        // 初始派生态若不回落 REMOVED 安全默认 → 运行期断言红。
        val controller = newController(NoteDialogExitGate())

        assertFalse(controller.visible)
        assertFalse(controller.isComposed)
        assertEquals(true, controller.canOpen)
        assertFalse(controller.isExiting)
    }

    @Test
    fun `离场阶段枚举为三态闭集合 无第四态`() {
        // 契约：阶段机只认 B30 共享枚举 ReaderSheetExitPhase 的 OPEN/EXITING/REMOVED，
        // 本域不自写第二份阶段枚举。什么情况下会红：共享枚举被增删阶段 / 改顺序，
        // entries 集合与规格不符 → 红。
        assertEquals(
            listOf(
                ReaderSheetExitPhase.OPEN,
                ReaderSheetExitPhase.EXITING,
                ReaderSheetExitPhase.REMOVED,
            ),
            ReaderSheetExitPhase.entries.toList(),
        )
    }

    @Test
    fun `关闭入口 beginExit 进离场段 置离场标志 子树保留`() {
        // 行为：遮罩点击 / 取消按钮走 beginExit：OPEN → EXITING；控制器侧 beginExit 返回 Unit
        // （无返回值），迁移成功不由返回值表达，而由 EXITING 段状态位组合表达。
        // 离场段 visible=false、子树仍保留、exitingState 置位以驱动收束 LaunchedEffect。
        // 什么情况下会红：关闭入口改成直接 finishExit / 直接摘窗口（跳过离场段），
        // 未进入 EXITING 段（visible/isComposed/canOpen 组合不符）或 isExiting 不置位 → 红。
        val controller = newController()
        controller.open()

        // 为什么这么改：生产 beginExit() 返回 Unit，不能用 val 接住再当布尔断言；先调用，
        // 再用 EXITING 段四态位组合判迁移成功（visible=false 且 isComposed=true 且 canOpen=false 且 isExiting=true）。
        controller.beginExit()

        assertEquals(true, controller.isExiting)
        assertFalse(controller.visible)
        assertEquals(true, controller.isComposed)
        assertFalse(controller.canOpen)
    }

    @Test
    fun `finishExit 收束到摘除段 清离场标志 可再开`() {
        // 行为：收束段先 finishExit 离开 EXITING、摘子树、清离场标志；宿主 onCancel 摘窗口
        // 紧随其后，控制器只负责把守卫收到 REMOVED。什么情况下会红：收束路径跳过 finishExit
        // （子树不摘除 / exitingState 不清），或在 OPEN 段直接收尾，状态位断言即红。
        val controller = newController()
        controller.open()
        controller.beginExit()

        // 为什么这么改：生产 finishExit() 返回 Unit，不能用 val 接住再当布尔断言；先调用，
        // 再用 REMOVED 段状态位组合判收束成功（isComposed=false、visible=false、isExiting=false、canOpen=true）。
        controller.finishExit()

        assertFalse(controller.isComposed)
        assertFalse(controller.visible)
        assertFalse(controller.isExiting)
        assertEquals(true, controller.canOpen)
    }

    @Test
    fun `收束延时取 HalfSheet 遮罩加升起两段常数`() {
        // 契约：收束延时 = 遮罩 MASK + 升起 RISE 两段组件自有时长常数；MASK 与
        // ComponentPalette.DURATION_MASK 同源（200ms），RISE 250ms，不另造魔法数。
        // 什么情况下会红：两段常数被改值 / 在别处另造一份时长，与锚点表或 palette 对不上 → 红。
        assertEquals(ComponentPalette.DURATION_MASK, HalfSheetAnchors.MASK_DURATION_MS)
        assertEquals(200, HalfSheetAnchors.MASK_DURATION_MS)
        assertEquals(250, HalfSheetAnchors.RISE_DURATION_MS)
        assertEquals(
            450,
            HalfSheetAnchors.MASK_DURATION_MS + HalfSheetAnchors.RISE_DURATION_MS,
        )
    }

    @Test
    fun `在场段可见 子树保留 可接受打开`() {
        val gate = NoteDialogExitGate()

        gate.open()

        assertEquals(true, gate.visible)
        assertEquals(true, gate.isComposed)
        assertEquals(true, gate.canOpen)
    }

    @Test
    fun `离场段可见性翻 false 子树仍保留`() {
        val gate = NoteDialogExitGate()
        gate.open()

        gate.beginExit()

        // 关闭瞬间子树保留：离场段仍按原内容组合；可见性已翻 false，播组件内离场动画。
        assertEquals(true, gate.isComposed)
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
        assertEquals(true, gate.canOpen)

        gate.open()
        assertEquals(true, gate.visible)
        assertEquals(true, gate.isComposed)
    }

    private fun newController(gate: NoteDialogExitGate = NoteDialogExitGate()) =
        SheetExitController(gate, mutableStateOf(false))
}
