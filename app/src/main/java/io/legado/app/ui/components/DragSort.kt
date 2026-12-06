package io.legado.app.ui.components

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/**
 * 落文 · 列表长按拖拽重排状态（纯 Compose 手势，对齐旧 `ItemTouchCallback` 拖拽口径）。
 *
 * 只持有当前拖拽条目键与累计纵向位移；落点邻接解析与落库归调用方（VM `moveTo`），
 * 本层不感知列表结构，也不回写顺序。
 */
class DragReorderState<K> {
    var draggedKey by mutableStateOf<K?>(null)
    internal var dragDy by mutableStateOf(0f)
}

@Composable
fun <K> rememberDragReorderState(): DragReorderState<K> = remember { DragReorderState() }

/**
 * 行内长按拖拽手势：长按进入拖拽，纵向位移越过半行高时按方向触发一次步进，
 * 由调用方解析邻接条目并回写顺序。方向 [direction]：+1 向下，-1 向上。
 *
 * @param rowHeightDp 单行估算高度（条目为两行 + 动作行时取 88dp 口径），用于越半行阈值
 */
@Composable
fun <K> Modifier.dragSortRow(
    state: DragReorderState<K>,
    key: K,
    onDragStep: (key: K, direction: Int) -> Unit,
    rowHeightDp: Int = 88,
): Modifier {
    val rowPx = with(LocalDensity.current) { rowHeightDp.dp.toPx() }
    return this.pointerInput(key) {
    detectDragGesturesAfterLongPress(
        onDragStart = {
            state.draggedKey = key
            state.dragDy = 0f
        },
        onDragEnd = {
            state.draggedKey = null
            state.dragDy = 0f
        },
        onDragCancel = {
            state.draggedKey = null
            state.dragDy = 0f
        },
        onDrag = { change, amount ->
            change.consume()
            state.dragDy += amount.y
            while (state.dragDy > rowPx / 2f) {
                onDragStep(key, 1)
                state.dragDy -= rowPx
            }
            while (state.dragDy < -rowPx / 2f) {
                onDragStep(key, -1)
                state.dragDy += rowPx
            }
        },
        )
    }
}
