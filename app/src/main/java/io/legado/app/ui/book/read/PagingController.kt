package io.legado.app.ui.book.read

import io.legado.app.help.config.AppConfig
import io.legado.app.service.BaseReadAloudService
import io.legado.app.ui.book.read.page.delegate.ScrollPageDelegate
import io.legado.app.ui.book.read.page.entities.PageDirection
import io.legado.app.ui.components.ComponentPalette
import io.legado.app.utils.Debounce

/**
 * 翻页输入子系统控制器：鼠标滚轮 / 旋钮、音量键、方向键与防抖翻页链路收口在此。
 * 纯搬移自 [ReadBookActivity]，方法体与字段语义逐字保留；宿主视图、段落模式态与菜单
 * 在场态经 [ReadBookActivity] 既有内部访问器透传，不改变既有行为。
 */
internal class PagingController(private val activity: ReadBookActivity) {

    /**
     * A-17：滚轮 / 按键 / 长按重复翻页节流窗（ms），转发组件库单源 [ComponentPalette.PAGE_TURN_THROTTLE_MS]；
     * 原先滚轮 200ms、按键 600ms 口径不一，现收口同一窗；动画整定完成前不叠下一页。
     */
    private val pageTurnThrottleMs: Long = ComponentPalette.PAGE_TURN_THROTTLE_MS.toLong()

    private val nextPageDebounce by lazy { Debounce { keyPage(PageDirection.NEXT) } }
    private val prevPageDebounce by lazy { Debounce { keyPage(PageDirection.PREV) } }

    /**
     * 鼠标滚轮翻页
     */
    fun mouseWheelPage(direction: PageDirection, distance: Float) {
        if (activity.menuLayoutVisible || !AppConfig.mouseWheelPage) {
            return
        }
        if (activity.paragraphModeActive) {
            activity.paragraphReadView.scrollByPixels(
                -(distance * (AppConfig.mouseWheelScrollSpeed / 2f)).toInt()
            )
        } else if (activity.readView.isScroll) {
            // 滚动视图时滚动,否则翻页
            val scrollDistance = (distance * (AppConfig.mouseWheelScrollSpeed / 2f)).toInt()
            (activity.readView.pageDelegate as? ScrollPageDelegate)?.curPage?.scroll(scrollDistance)
        } else {
            keyPageDebounce(direction, mouseWheel = true, longPress = false)
        }
    }

    /**
     * 音量键翻页
     */
    fun volumeKeyPage(direction: PageDirection, longPress: Boolean): Boolean {
        if (!AppConfig.volumeKeyPage) {
            return false
        }
        if (!AppConfig.volumeKeyPageOnPlay && BaseReadAloudService.isPlay()) {
            return false
        }
        handleKeyPage(direction, longPress)
        return true
    }

    fun handleKeyPage(direction: PageDirection, longPress: Boolean) {
        if (AppConfig.keyPageOnLongPress || direction == PageDirection.NONE) {
            keyPage(direction)
        } else {
            keyPageDebounce(direction, longPress = longPress)
        }
    }

    fun keyPageDebounce(
        direction: PageDirection,
        mouseWheel: Boolean = false,
        longPress: Boolean
    ) {
        if (longPress) {
            return
        }
        nextPageDebounce.apply {
            wait = pageTurnThrottleMs
            leading = !mouseWheel
            trailing = mouseWheel
        }
        prevPageDebounce.apply {
            wait = pageTurnThrottleMs
            leading = !mouseWheel
            trailing = mouseWheel
        }
        when (direction) {
            PageDirection.NEXT -> nextPageDebounce.invoke()
            PageDirection.PREV -> prevPageDebounce.invoke()
            else -> {}
        }
    }

    fun keyPage(direction: PageDirection) {
        if (activity.paragraphModeActive) {
            if (direction != PageDirection.NONE) activity.paragraphReadView.scrollScreen(direction == PageDirection.NEXT)
            return
        }
        activity.readView.cancelTouchGestures()
        activity.readView.cancelSelect()
        activity.readView.pageDelegate?.isCancel = false
        activity.readView.pageDelegate?.keyTurnPage(direction)
    }

    /**
     * 销毁收口：取消尚未触发的翻页防抖尾部回调。
     * 防抖句柄挂在 Debounce 伴生共享主线程 Handler 上，Activity onDestroy 清自有 Handler 消息
     * 覆盖不到；此处先摘除排队回调，避免残留回调触碰已销毁的 readView。
     * cancel 幂等，重复调用不抛异常；未使用过的 lazy 防抖器在此调用仅新建空句柄、无定时任务。
     */
    fun dispose() {
        nextPageDebounce.cancel()
        prevPageDebounce.cancel()
    }
}
