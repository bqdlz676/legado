package io.legado.app.core.host.menuplace

/**
 * 长按与选中菜单 · 菜单位置模型（纯 JVM 整数几何）。
 *
 * 输入：选中矩形 + 屏幕尺寸 + 菜单盒 + 间距；输出：锚点、朝向（上 / 下）、是否翻转、
 * 最终矩形。全部为整数运算，不持有任何 UI / 平台类型，不引用其他 host 包。
 */

/**
 * 选中矩形（左上角 + 宽高，整数）。
 */
data class PlaceRect(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
) {
    /** 上边界 = y。 */
    val top: Int get() = y

    /** 右边界 = x + width。 */
    val right: Int get() = x + width

    /** 上边界 = y。 */
    val top: Int get() = y

    /** 下边界 = y + height。 */
    val bottom: Int get() = y + height
}

/** 屏幕尺寸（整数宽高）。 */
data class PlaceScreen(val width: Int, val height: Int)

/** 菜单盒尺寸（整数宽高）。 */
data class PlaceMenu(val width: Int, val height: Int)

/** 朝向：菜单悬于选区下方 / 上方。 */
enum class PlaceOrientation { Above, Below }

/** 锚点：菜单顶边贴选区下沿 / 菜单底边贴选区上沿。 */
enum class PlaceAnchor { TopCenter, BottomCenter }

/** 最终落地矩形（整数）。 */
data class PlacedRect(val x: Int, val y: Int, val width: Int, val height: Int)

/**
 * 位置快照（不可变，外部只读）。
 *
 * @property flipped 默认朝下，空间不足翻到上方记 true。
 * @property clamped 最终矩形被屏幕边界夹过记 true。
 */
data class PlaceState(
    val selection: PlaceRect,
    val screen: PlaceScreen,
    val menu: PlaceMenu,
    val orientation: PlaceOrientation,
    val anchor: PlaceAnchor,
    val finalRect: PlacedRect,
    val flipped: Boolean,
    val clamped: Boolean,
)

/** 事件封闭集合：布局侧发动作，迁移规则收口在 [MenuplaceHost]。 */
sealed interface PlaceEvent {

    /** 布局就绪：按选区与屏幕尺寸求锚点朝向与最终矩形。 */
    data class LayoutReady(
        val selection: PlaceRect,
        val screen: PlaceScreen,
        val menu: PlaceMenu,
        val gap: Int,
    ) : PlaceEvent

    /** 布局上下文缺失 / 几何非法，落 Failed。 */
    data class LayoutMissing(val reason: String) : PlaceEvent

    /** 复位：清空位置结果，回 Empty。 */
    data object Reset : PlaceEvent
}

/** 本包内收口标记。[PLAIN] 常规；[INVALID] 事件被拒；[DEGRADED] 矩形被夹或勉强落位。 */
enum class PlaceMark { PLAIN, INVALID, DEGRADED }

/** 宿主四态：[Ready] 常规落位；[Degraded] 空间不足被夹；[Empty] 无布局；[Failed] 上下文缺失。 */
enum class PlaceStage { Ready, Degraded, Empty, Failed }
