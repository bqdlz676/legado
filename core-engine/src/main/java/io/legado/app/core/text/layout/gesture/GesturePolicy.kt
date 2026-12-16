package io.legado.app.core.text.layout.gesture

/**
 * 阅读动作；[NONE] 为未命中，策略层不抛、不造默认动作。
 *
 * 方向镜像（横排 / 竖排、左翻 / 右翻）归接线层解释，本层只给中性动作名。
 */
enum class Action {
    PREV_PAGE,
    MENU,
    NEXT_PAGE,
    BRIGHTNESS,
    LONG_PRESS_SELECT,
    DOUBLE_TAP_ZOOM,
    SCROLL,
    NONE,
}

/**
 * 手势 → 动作映射。缺省口径：
 * - 左栏轻点 = 上一页；中栏轻点 = 唤出菜单；右栏轻点 = 下一页。
 * - 触边横滑 = 调亮度；触边竖滑保留给音量 / 系统手势，本层默认 [Action.NONE]。
 * - 长按 = 选字；双击 = 选词 / 缩放；非触边滑动默认 [Action.NONE]，翻页方向归接线层。
 *
 * 任何一条都可经 [overrides] 按 `(gesture, zone)` 整键覆盖；未命中返 [Action.NONE]，
 * 不抛异常、不落默认动作。
 */
class GesturePolicy(
    private val overrides: Map<Pair<Gesture, GestureZone>, Action> = emptyMap(),
) {

    /**
     * 把判定结论映射成动作。覆盖键优先于缺省表；覆盖到 [Action.NONE] 视为显式禁用该手势。
     */
    fun apply(classification: Classification): Action {
        overrides[classification.gesture to classification.zone]?.let { return it }
        return when (classification.gesture) {
            Gesture.TAP -> when (classification.zone) {
                GestureZone.LEFT -> Action.PREV_PAGE
                GestureZone.MIDDLE -> Action.MENU
                GestureZone.RIGHT -> Action.NEXT_PAGE
                GestureZone.TOP_EDGE, GestureZone.BOTTOM_EDGE -> Action.NONE
            }
            Gesture.DOUBLE_TAP -> Action.DOUBLE_TAP_ZOOM
            Gesture.LONG_PRESS -> Action.LONG_PRESS_SELECT
            Gesture.SWIPE_HORIZONTAL -> if (classification.edgeTouch) Action.BRIGHTNESS else Action.NONE
            // 竖滑（含触边）保留给后续音量 / 卷轴单，本层不主张动作。
            Gesture.SWIPE_VERTICAL -> Action.NONE
            Gesture.NONE -> Action.NONE
        }
    }
}
