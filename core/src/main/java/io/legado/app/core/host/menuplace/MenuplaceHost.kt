package io.legado.app.core.host.menuplace

import kotlin.math.max
import kotlin.math.min

/**
 * 菜单位置状态机迁移器（纯 JVM 整数几何，可单测）。
 *
 * 迁移要点：
 * - 默认朝下：菜单顶边贴选区下沿 + 间距；下方空间不足翻到上方，底边贴选区上沿 - 间距；
 * - 上下都放不下时选剩余空间较大的一侧勉强落位，纵向坐标夹进屏幕，记降级；
 * - 横向以选区水平中心为菜单中心，越出左右边界即夹回；菜单宽于屏幕时贴左边界；
 * - 几何非法（负宽高、非正屏幕 / 菜单、负间距）落 Failed；四态 Ready / Degraded / Empty / Failed。
 */
class MenuplaceHost {

    /** 当前位置快照（不可变，外部只读）。 */
    var state: PlaceState = PlaceState(
        selection = PlaceRect(0, 0, 0, 0),
        screen = PlaceScreen(0, 0),
        menu = PlaceMenu(0, 0),
        orientation = PlaceOrientation.Below,
        anchor = PlaceAnchor.TopCenter,
        finalRect = PlacedRect(0, 0, 0, 0),
        flipped = false,
        clamped = false,
    )
        private set

    /** 宿主显式状态。 */
    var stage: PlaceStage = PlaceStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: PlaceMark = PlaceMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: MenuplaceStats = MenuplaceStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: PlaceEvent): PlaceState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is PlaceEvent.LayoutReady -> onLayoutReady(event.selection, event.screen, event.menu, event.gap)
            is PlaceEvent.LayoutMissing -> onLayoutMissing(event.reason)
            PlaceEvent.Reset -> onReset()
        }
    }

    private fun onLayoutReady(sel: PlaceRect, screen: PlaceScreen, menu: PlaceMenu, gap: Int): PlaceState {
        val invalid = sel.width < 0 || sel.height < 0 ||
            screen.width <= 0 || screen.height <= 0 ||
            menu.width <= 0 || menu.height <= 0 || gap < 0
        if (invalid) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            stage = PlaceStage.Failed
            reason = "invalid geometry"
            lastMark = PlaceMark.INVALID
            publish(sel, screen, menu, PlaceOrientation.Below, PlaceAnchor.TopCenter,
                PlacedRect(0, 0, menu.width, menu.height), false, false)
            return state
        }

        val centerX = sel.x + sel.width / 2
        var x = centerX - menu.width / 2
        var clamped = false
        if (menu.width > screen.width) {
            x = 0
            clamped = true
        } else {
            val maxX = screen.width - menu.width
            if (x < 0) { x = 0; clamped = true }
            if (x > maxX) { x = maxX; clamped = true }
        }

        val belowSpace = screen.height - sel.bottom - gap
        val aboveSpace = sel.top - gap
        val belowFits = menu.height <= belowSpace
        val aboveFits = menu.height <= aboveSpace

        var orientation: PlaceOrientation
        var anchor: PlaceAnchor
        var y: Int
        var flipped = false
        var forced = false

        when {
            belowFits -> {
                orientation = PlaceOrientation.Below
                anchor = PlaceAnchor.TopCenter
                y = sel.bottom + gap
            }
            aboveFits -> {
                orientation = PlaceOrientation.Above
                anchor = PlaceAnchor.BottomCenter
                y = sel.top - gap - menu.height
                flipped = true
            }
            else -> {
                forced = true
                val useAbove = aboveSpace >= belowSpace
                orientation = if (useAbove) PlaceOrientation.Above else PlaceOrientation.Below
                anchor = if (useAbove) PlaceAnchor.BottomCenter else PlaceAnchor.TopCenter
                y = if (useAbove) sel.top - gap - menu.height else sel.bottom + gap
                val maxY = screen.height - menu.height
                if (maxY < 0) {
                    y = 0
                } else {
                    y = min(maxY, max(0, y))
                }
                clamped = true
                flipped = useAbove
            }
        }

        val degraded = clamped || forced
        stats = stats.copy(
            clampedCount = stats.clampedCount + if (clamped) 1 else 0,
            degradedCount = stats.degradedCount + if (degraded) 1 else 0,
        )
        stage = if (degraded) PlaceStage.Degraded else PlaceStage.Ready
        lastMark = if (degraded) PlaceMark.DEGRADED else PlaceMark.PLAIN
        reason = ""
        publish(sel, screen, menu, orientation, anchor, PlacedRect(x, y, menu.width, menu.height), flipped, clamped)
        return state
    }

    private fun onLayoutMissing(reason: String): PlaceState {
        stage = PlaceStage.Failed
        this.reason = reason
        lastMark = PlaceMark.INVALID
        publish(PlaceRect(0, 0, 0, 0), PlaceScreen(0, 0), PlaceMenu(0, 0),
            PlaceOrientation.Below, PlaceAnchor.TopCenter, PlacedRect(0, 0, 0, 0), false, false)
        return state
    }

    private fun onReset(): PlaceState {
        if (stage == PlaceStage.Empty) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = PlaceMark.INVALID
            return state
        }
        stage = PlaceStage.Empty
        reason = ""
        lastMark = PlaceMark.PLAIN
        publish(PlaceRect(0, 0, 0, 0), PlaceScreen(0, 0), PlaceMenu(0, 0),
            PlaceOrientation.Below, PlaceAnchor.TopCenter, PlacedRect(0, 0, 0, 0), false, false)
        return state
    }

    private fun publish(
        sel: PlaceRect,
        screen: PlaceScreen,
        menu: PlaceMenu,
        orientation: PlaceOrientation,
        anchor: PlaceAnchor,
        rect: PlacedRect,
        flipped: Boolean,
        clamped: Boolean,
    ) {
        state = PlaceState(
            selection = sel,
            screen = screen,
            menu = menu,
            orientation = orientation,
            anchor = anchor,
            finalRect = rect,
            flipped = flipped,
            clamped = clamped,
        )
    }
}
