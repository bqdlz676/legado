package io.legado.app.ui2.page.gesture

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import io.legado.app.ui2.page.curl.Corner
import io.legado.app.ui2.page.curl.TurnThreshold
import io.legado.app.ui2.page.curl.curlFrom
import io.legado.app.ui2.page.curl.decided
import kotlin.math.hypot

/**
 * 翻页拖拽修饰：`pointerInput` + [detectDragGestures] 监听页内拖拽。
 *
 * - 拖动中逐帧把指针位置喂给状态，并按位置推导候选页角；
 * - 松手 / 取消时用 [decided] 裁决：距离或速度任一达标即回调 [onTurn]，
 *   未达标回弹，不翻页；
 * - 事件消费以 [PageDragState.onDrag] 的返回值为准，消费后再 `consume()`，不丢事件。
 *
 * @param state 拖拽会话状态。
 * @param threshold 翻页裁决阈值。
 * @param onTurn 裁决成立时回调被翻向的页角。
 */
fun Modifier.pageDrag(
    state: PageDragState,
    threshold: TurnThreshold,
    onTurn: (Corner) -> Unit,
): Modifier = this.pointerInput(state, threshold) {
    detectDragGestures(
        onDragStart = { state.begin() },
        onDragEnd = {
            val turn = decided(state.distance, state.velocity, threshold)
            if (turn) {
                state.corner?.let(onTurn)
            }
            state.end()
        },
        onDragCancel = { state.end() },
        onDrag = { change, dragAmount ->
            val consumed = state.onDrag(change)
            if (consumed) change.consume()
            val delta = hypot(dragAmount.x.toDouble(), dragAmount.y.toDouble()).toFloat()
            state.accumulate(delta, delta)
            // pointerInput 作用域内 size 为 IntSize，宽高是 Int；curlFrom 形参为 Float，先显式换算。
            val geo = curlFrom(
                state.dx,
                state.dy,
                size.width.toFloat(),
                size.height.toFloat(),
                threshold.distance,
            )
            state.bindCorner(geo?.corner)
        },
    )
}
