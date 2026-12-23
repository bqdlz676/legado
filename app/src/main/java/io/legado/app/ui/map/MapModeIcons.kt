package io.legado.app.ui.map

import io.legado.app.ui.components.InkIconSet

/**
 * 地图视图五槽 → 矢量图标映射（切片-24 `InkIconSet.MAP_MODES` 落点）。
 *
 * 为什么只钉三枚：`MAP_MODES` 规格只画了 2D / 3D / 地球仪三枚；穿越推演与星空天球
 * 两个槽位本轮无对应图标，回落纯文字 chip，不拿别域图标凑位。
 *
 * 语义对应（[MapShellController] 五槽口径）：
 *  - [MapMode.PLANAR] 平面墨卡托 → [InkIconSet.MAP_2D]；
 *  - [MapMode.SANDBOX] 3D 地形沙盘 → [InkIconSet.MAP_3D]；
 *  - [MapMode.GLOBE] 球面地球仪 → [InkIconSet.MAP_GLOBE]。
 */
object MapModeIcons {

    /** 有图标的槽位；其余槽位返回 null，界面保持原文字 chip。 */
    fun iconFor(mode: MapMode): Int? = when (mode) {
        MapMode.PLANAR -> InkIconSet.MAP_2D
        MapMode.SANDBOX -> InkIconSet.MAP_3D
        MapMode.GLOBE -> InkIconSet.MAP_GLOBE
        MapMode.CROSSING, MapMode.SKY -> null
    }

    /** 三枚有图标的视图清单，供单测断言与 [InkIconSet.MAP_MODES] 枚数、顺序一致。 */
    val pinned: Map<MapMode, Int> = mapOf(
        MapMode.PLANAR to InkIconSet.MAP_2D,
        MapMode.SANDBOX to InkIconSet.MAP_3D,
        MapMode.GLOBE to InkIconSet.MAP_GLOBE,
    )
}
