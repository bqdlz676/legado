package io.legado.app.ui.map.globe.host

import io.legado.app.ui.components.InkIconSet

/**
 * 地球仪图层 → 矢量图标映射（切片-24 `GLOBE_LAYERS` 落点）。
 *
 * 语义对应：
 *  - [MapLayer.ATMOSPHERE] 大气开关 → [InkIconSet.GLOBE_ATMOS]；
 *  - [MapLayer.CLOUD] 云层开关 → [InkIconSet.GLOBE_CLOUD]。
 *
 * 其余六层（疆域 / 城池 / 河流 / 行军路线 / 等高线 / 卫星底图）沿用既有文字 chip，无登记图标，
 * 返回 null，界面保持纯文字 chip，不拿别域图标凑位。映射收成纯 JVM 对象，对应关系由单测钉死。
 */
object GlobeLayerIcons {

    /** 图层 → 图标；无对应图标的层返回 null。 */
    fun iconFor(layer: MapLayer): Int? = when (layer) {
        MapLayer.ATMOSPHERE -> InkIconSet.GLOBE_ATMOS
        MapLayer.CLOUD -> InkIconSet.GLOBE_CLOUD
        else -> null
    }

    /** 已落位的两枚图层图标清单，供单测断言枚数与去重。 */
    val pinned: List<Int> = listOf(InkIconSet.GLOBE_ATMOS, InkIconSet.GLOBE_CLOUD)
}
