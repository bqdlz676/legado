package io.legado.app.ui.map.crossing.water

import io.legado.app.help.chrono.ChronologyStore
import io.legado.app.help.chrono.ContextAnchor

/**
 * 水系叠层门面：读取器装配 + 纪年口径收口（ui/main 视图只经此接缝取快照）。
 *
 * 纪年口径：显式传入年份优先；未传回落共享锚点 [ContextAnchor.getYear]；朝代标签走
 * [ContextAnchor.eraOf]（内部 Chronology.dynastyOf），干支走共享单例 [ChronologyStore]
 * （与阅读引擎同一实例），不另造纪年换算、不写死年代档位。
 */
object WaterOverlay {

    /**
     * 装配水系快照。
     * @param eraYear 接口年份（公元纪年，负值 = 公元前）；null = 回落共享锚点
     * @return 恒非 null 快照；缺片 / 非法条目降级留痕在 [WaterSnapshot.warnings] / [WaterSnapshot.missing]
     */
    fun load(eraYear: Int?): WaterSnapshot {
        val year = eraYear ?: ContextAnchor.getYear()
        val base = WaterReader.load(year)
        val label = year?.let { runCatching { ContextAnchor.eraOf(it) }.getOrNull() }
        val ganzhi = year?.let { runCatching { ChronologyStore.yearGanzhi(it) }.getOrNull() }
        return base.copy(
            eraYear = year,
            eraLabel = label,
            eraGanzhi = ganzhi,
        )
    }
}
