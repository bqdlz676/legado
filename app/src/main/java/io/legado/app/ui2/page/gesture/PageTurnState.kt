package io.legado.app.ui2.page.gesture

import kotlin.math.abs
import kotlin.math.absoluteValue

/**
 * 翻页方向：NEXT 翻到后一页（手指向左拖），PREV 翻到前一页（手指向右拖）。
 */
enum class TurnDir { NEXT, PREV }

/**
 * 翻页手势会话状态（第五片：真翻页动画）。
 *
 * 与 [PageDragState] 同属会话态，但本状态只服务横向翻页：
 * - 记录拖拽方向、累计横向位移、拖拽路程与甩动速度估计；
 * - 进度 = 累计横向位移 / 页宽，夹在 0f..1f，供动画层按帧读取；
 * - 字段由手势修饰层回写，对外只读；会话进行中事件一律消费。
 */
class PageTurnState {

    /** 是否处于拖拽会话中。 */
    var dragging: Boolean = false
        internal set

    /** 拖拽方向；未由首段位移判定前为 null。 */
    var dir: TurnDir? = null
        internal set

    /** 当前翻页进度 0f..1f。 */
    var progress: Float = 0f
        internal set

    /** 拖拽累计路程（px），松手与距离阈值比对。 */
    var distance: Float = 0f
        internal set

    /** 最近一次事件的甩动速度估计（px/事件）。 */
    var velocity: Float = 0f
        internal set

    /** 累计横向位移（带符号，NEXT 为负、PREV 为正）。 */
    var totalDx: Float = 0f
        internal set

    /** 会话开始：复位累计量与方向。 */
    fun begin() {
        dragging = true
        dir = null
        progress = 0f
        distance = 0f
        velocity = 0f
        totalDx = 0f
    }

    /**
     * 记录一段拖拽位移，刷新进度。
     * @param deltaX 本段横向位移（带符号）。
     * @param velocityEstimate 本段速度估计（px/事件）。
     * @param width 页宽（px）；≤0 时进度保持 0。
     */
    fun update(deltaX: Float, velocityEstimate: Float, width: Float) {
        totalDx += deltaX
        distance += abs(deltaX)
        velocity = velocityEstimate
        progress = if (width > 0f) {
            (totalDx / width).absoluteValue.coerceIn(0f, 1f)
        } else {
            0f
        }
    }

    /** 会话结束：保留末值，标记非拖拽。 */
    fun end() {
        dragging = false
    }

    /** 翻页落定或回弹后复位进度，准备下一会话。 */
    fun reset() {
        dragging = false
        dir = null
        progress = 0f
        distance = 0f
        velocity = 0f
        totalDx = 0f
    }
}
