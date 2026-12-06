package io.legado.app.ui2.page.gesture

import androidx.compose.ui.input.pointer.PointerInputChange
import io.legado.app.ui2.page.curl.Corner

/**
 * 翻页拖拽会话状态：是否在拖、当前指针位置、判定出的页角，
 * 外加累计拖拽路程与最近一次甩动速度估计，供翻页裁决使用。
 *
 * 字段由拖拽修饰层回写，对外只读；[onDrag] 返回本次事件是否被消费，
 * 会话进行中一律消费，不丢事件。
 */
class PageDragState {

    /** 是否处于拖拽会话中。 */
    var dragging: Boolean = false
        internal set

    /** 当前指针 x（页面坐标）。 */
    var dx: Float = 0f
        internal set

    /** 当前指针 y（页面坐标）。 */
    var dy: Float = 0f
        internal set

    /** 最近一次几何判定出的页角，未判定为 null。 */
    var corner: Corner? = null
        internal set

    /** 拖拽累计路程（px），松手时与距离阈值比对。 */
    var distance: Float = 0f
        internal set

    /** 最近一次事件的甩动速度估计（px/事件），松手时与速度阈值比对。 */
    var velocity: Float = 0f
        internal set

    /** 会话开始：复位累计量与页角。 */
    fun begin() {
        dragging = true
        distance = 0f
        velocity = 0f
        corner = null
    }

    /** 会话结束：保留末值，标记非拖拽。 */
    fun end() {
        dragging = false
    }

    /**
     * 记录一次拖拽事件，刷新指针位置。
     * @return 是否消费该事件；拖拽会话中恒为 true，保证手势链路不丢事件。
     */
    fun onDrag(change: PointerInputChange): Boolean {
        dragging = true
        dx = change.position.x
        dy = change.position.y
        return true
    }

    /** 修饰层累加路程并刷新速度估计。 */
    internal fun accumulate(delta: Float, velocityEstimate: Float) {
        distance += delta
        velocity = velocityEstimate
    }

    /** 修饰层回写几何判定出的页角。 */
    internal fun bindCorner(corner: Corner?) {
        this.corner = corner
    }
}
