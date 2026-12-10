package io.legado.app.port

import io.legado.app.core.port.InkHostState
import io.legado.app.core.port.InkHostTool
import io.legado.app.core.port.InkHostPort

/**
 * [InkHostPort] 的唯一生产实现（占位骨架，待 R3 接线）。
 *
 * 现状回源（grep 命中行，供接线对照，本类当前不直调这些件）：
 *  - 画板状态集合 / 工具：
 *    `app/src/main/java/io/legado/app/ui/components/inkslate/InkSlateModel.kt:173`
 *    `val strokes: List<Stroke> = emptyList(),`
 *    `app/src/main/java/io/legado/app/ui/components/inkslate/InkSlateModel.kt:175`
 *    `val tool: InkTool = InkTool.BRUSH,`
 *  - 撤销可行性：
 *    `app/src/main/java/io/legado/app/ui/components/inkslate/InkSlateModel.kt:186`
 *    `val canUndo: Boolean get() = strokes.isNotEmpty() || currentStroke != null`
 *  - 阅读页笔迹视图集合：
 *    `app/src/main/java/io/legado/app/ui/book/read/page/InkView.kt:73`
 *    `private val strokes = ArrayList<Stroke>()`
 *
 * TODO(R3 接线)：把 `snapshot` / `applyTool` / `undo` 桥到仓内既有画板模型；撤销步数
 * 受 [InkHostPort.MAX_UNDO_DEPTH] 上限约束。在核实可调用的既有 API 之前，本类不臆造
 * 模型方法名。当前实现：`applyTool` 静默收束；`snapshot` / `undo` 返回显式失败态空态，
 * [alertCode] 为 `null`。core 侧消费方只依赖 [InkHostPort] 接口，grep 不到本实现类名（R4）。
 */
class InkHostAdapter : InkHostPort {

    private val fallbackTool = InkHostTool("brush", "画笔")

    override fun snapshot(): InkHostState = InkHostState(
        strokes = emptyList(),
        tool = fallbackTool,
        undoDepth = 0,
    )

    override fun applyTool(tool: InkHostTool) {
        // TODO(R3)：接仓内既有画板工具切换；无已核实 API 前不落工具，失败不外抛。
    }

    override fun undo(): InkHostState = snapshot()

    override fun alertCode(): String? = null
}
