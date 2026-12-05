package io.legado.app.port

import io.legado.app.core.port.SelectHostState
import io.legado.app.core.port.SelectHostPort
import io.legado.app.core.port.SelectHostRange

/**
 * [SelectHostPort] 的唯一生产实现（占位骨架，待 R3 接线）。
 *
 * 现状回源（grep 命中行，供接线对照，本类当前不直调这些件）：
 *  - 选区开关状态：
 *    `app/src/main/java/io/legado/app/ui/book/read/page/ReadView.kt:198`
 *    `var isTextSelected = false`
 *  - 选区两端定位：
 *    `app/src/main/java/io/legado/app/ui/book/read/page/ReadView.kt:717`
 *    `val startPos = textPos.copy()`
 *    `app/src/main/java/io/legado/app/ui/book/read/page/ReadView.kt:735`
 *    `curPage.selectStartMoveIndex(startPos)`
 *  - 点按选词入口：
 *    `app/src/main/java/io/legado/app/ui/book/read/page/ReadView.kt:882`
 *    `private fun selectText(x: Float, y: Float) {`
 *
 * TODO(R3 接线)：把 `snapshot` / `selectRange` / `clearSelection` 桥到仓内既有选区视图；
 * 手势冲突按 长按 > 掀角 > 缩放 裁决。在核实可调用的既有 API 之前，本类不臆造视图方法名。
 * 当前实现：`selectRange` / `clearSelection` 静默收束；`snapshot` 返回显式失败态空选区，
 * [alertCode] 为 `null`。core 侧消费方只依赖 [SelectHostPort] 接口，grep 不到本实现类名（R4）。
 */
class SelectHostAdapter : SelectHostPort {

    override fun snapshot(): SelectHostState = SelectHostState(
        range = SelectHostRange(0, 0),
        handles = emptyList(),
    )

    override fun selectRange(range: SelectHostRange) {
        // TODO(R3)：接仓内既有选区定位；无已核实 API 前不落选区，失败不外抛。
    }

    override fun clearSelection() {
        // TODO(R3)：接仓内既有取消选择；无已核实 API 前状态收敛为空选区。
    }

    override fun alertCode(): String? = null
}
