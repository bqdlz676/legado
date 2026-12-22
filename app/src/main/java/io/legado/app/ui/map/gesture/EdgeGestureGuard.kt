package io.legado.app.ui.map.gesture

/**
 * MAP-GESTURE-01 · 边缘防误触与长按详情语义收口（纯 JVM，平台无关）。
 *
 * 〔五手势口径〕单指拖动旋转、双指缩放、点击选点、长按详情、边缘防误触；
 * 本件只收两件规则：
 * 1. 屏幕四周边缘 [EDGE_DELTA_DP] 内为死区：不触发选点 / 详情，避免握持时手掌边缘误触；
 *    拖动旋转不致死区（旋转是全局姿态手势，不落在具体图元上）。
 * 2. 长按语义对齐规格「长按查看点选对象详情」：长按命中图元 → 打开详情；长按空白 → 不做名称显隐翻转，
 *    名称显隐归图层开关 / 缩放 LOD，不借长按空白切换。
 *
 * 〔坐标约定〕入参全部为 dp 浮点；宽高为当前画布 dp 尺寸。纯函数，无 Android 类型，可普通 JVM 单测。
 */
object EdgeGestureGuard {

    /** 边缘死区宽度（dp）：规格固定 24dp。 */
    const val EDGE_DELTA_DP: Float = 24f

    /**
     * 命中点是否落在四边死区内。
     * @param xDp / yDp 触点坐标（dp）
     * @param widthDp / heightDp 画布尺寸（dp）；非法尺寸（非正）按无死区处理，不抛
     */
    fun isWithinEdgeDeadZone(
        xDp: Float,
        yDp: Float,
        widthDp: Float,
        heightDp: Float,
    ): Boolean {
        if (widthDp <= 0f || heightDp <= 0f) return false
        if (xDp < EDGE_DELTA_DP || xDp > widthDp - EDGE_DELTA_DP) return true
        if (yDp < EDGE_DELTA_DP || yDp > heightDp - EDGE_DELTA_DP) return true
        return false
    }

    /** 点击选点是否放行：死区外且命中图元才选点；死区内吞掉这次点击。 */
    fun tapAllowed(
        xDp: Float,
        yDp: Float,
        widthDp: Float,
        heightDp: Float,
        hitObject: Boolean,
    ): Boolean = !isWithinEdgeDeadZone(xDp, yDp, widthDp, heightDp) && hitObject

    /** 长按意图结果。 */
    enum class LongPressIntent {
        /** 长按命中图元：打开该对象详情。 */
        OPEN_DETAIL,

        /** 长按空白：不翻转名称显隐，不弹详情（规格长按详情语义，名称归图层 / LOD）。 */
        IGNORE_EMPTY,

        /** 长按落在死区：吞掉，不触发任何详情。 */
        IGNORE_EDGE,
    }

    /**
     * 解析长按意图：死区 → [LongPressIntent.IGNORE_EDGE]；命中图元 → [LongPressIntent.OPEN_DETAIL]；
     * 空白 → [LongPressIntent.IGNORE_EMPTY]（不再做「长按空白显隐全部名称」的旧口径）。
     */
    fun resolveLongPress(
        xDp: Float,
        yDp: Float,
        widthDp: Float,
        heightDp: Float,
        hitObject: Boolean,
    ): LongPressIntent = when {
        isWithinEdgeDeadZone(xDp, yDp, widthDp, heightDp) -> LongPressIntent.IGNORE_EDGE
        hitObject -> LongPressIntent.OPEN_DETAIL
        else -> LongPressIntent.IGNORE_EMPTY
    }
}
