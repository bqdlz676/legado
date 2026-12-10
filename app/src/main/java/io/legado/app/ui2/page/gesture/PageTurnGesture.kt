package io.legado.app.ui2.page.gesture

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import io.legado.app.ui2.page.curl.TurnThreshold
import io.legado.app.ui2.page.curl.decided
import kotlin.math.abs

/**
 * 点按分区：左三分之一上一页，中三分之一呼出菜单，右三分之一下一页。
 */
enum class TurnZone { PREV, MENU, NEXT }

/**
 * 新皮翻页手势修饰层（第五片）。
 *
 * 职责：
 * - 拖拽：按横向位移驱动进度（[PageTurnState.progress]），松手按距离 / 速度阈值裁决
 *   [decided]；成立回调 [onSettle]（落页），不成立回调 [onRebound]（回弹）；
 * - 点按：三分区回调 [onTap]，分区与老皮 ML / MC / MR 语义对齐；
 * - 事件消费：拖拽会话中消费位移，点按命中分区后由宿主决定后续动作；
 * - 本层不做页序夹取、不跨章，边界与跨章一律交宿主经 `onTurn` 回老皮入口。
 *
 * @param state 会话状态。
 * @param threshold 翻页裁决阈值。
 * @param onSettle 裁决成立回调，参数为被翻向的方向。
 * @param onRebound 裁决不成立回弹回调。
 * @param onTap 点按分区回调。
 */
fun Modifier.pageTurnGesture(
    state: PageTurnState,
    threshold: TurnThreshold,
    onSettle: (TurnDir) -> Unit,
    onRebound: () -> Unit,
    onTap: (TurnZone) -> Unit,
): Modifier = this
    .pointerInput(threshold) {
        detectTapGestures(
            onTap = { pos ->
                val zone = when {
                    pos.x < size.width / 3f -> TurnZone.PREV
                    pos.x < size.width * 2f / 3f -> TurnZone.MENU
                    else -> TurnZone.NEXT
                }
                onTap(zone)
            },
        )
    }
    .pointerInput(threshold) {
        detectDragGestures(
            onDragStart = { state.begin() },
            onDragEnd = {
                val turn = decided(state.distance, state.velocity, threshold)
                val dir = state.dir ?: TurnDir.NEXT
                state.end()
                if (turn) onSettle(dir) else onRebound()
            },
            onDragCancel = { state.end() },
            onDrag = { change, dragAmount ->
                if (state.dir == null) {
                    state.dir = when {
                        dragAmount.x < 0f -> TurnDir.NEXT
                        dragAmount.x > 0f -> TurnDir.PREV
                        else -> TurnDir.NEXT
                    }
                }
                state.update(dragAmount.x, abs(dragAmount.x), size.width.toFloat())
                change.consume()
            },
        )
    }
