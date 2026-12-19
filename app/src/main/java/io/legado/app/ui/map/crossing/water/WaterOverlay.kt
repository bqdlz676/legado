package io.legado.app.ui.map.crossing.water

import io.legado.app.help.chrono.Chronology
import io.legado.app.help.chrono.ContextAnchor

/**
 * 水系叠层门面：读取器装配 + 纪年口径收口（ui/main 视图只经此接缝取快照）。
 *
 * 纪年口径：显式传入年份优先；未传回落共享锚点 [ContextAnchor.getYear]；朝代标签走
 * [ContextAnchor.eraOf]（内部 Chronology.dynastyOf），干支走 [Chronology.yearGanzhi]，
 * 不另造纪年换算、不写死年代档位。
 */
object WaterOverlay {

    /**
     * 年份 → 不可变快照缓存：水系资产按年份装配一次即只读复用，重复进入叠层不再全量解析；
     * 快照内列表均为只读产物，共享不改写。年份锚点缺失（null 回落共享锚点）不入缓存，
     * 避免锚点年漂移时命中旧年快照。
     */
    private val snapshotCache = mutableMapOf<Int, WaterSnapshot>()

    /**
     * 装配水系快照。
     * @param eraYear 接口年份（公元纪年，负值 = 公元前）；null = 回落共享锚点
     * @return 恒非 null 快照；缺片 / 非法条目降级留痕在 [WaterSnapshot.warnings] / [WaterSnapshot.missing]
     */
    fun load(eraYear: Int?): WaterSnapshot {
        val year = eraYear ?: ContextAnchor.getYear()
        if (year != null) {
            synchronized(snapshotCache) { snapshotCache[year]?.let { return it } }
        }
        val base = WaterReader.load(year)
        val label = year?.let { runCatching { ContextAnchor.eraOf(it) }.getOrNull() }
        val ganzhi = year?.let { runCatching { Chronology.yearGanzhi(it) }.getOrNull() }
        val snapshot = base.copy(
            eraYear = year,
            eraLabel = label,
            eraGanzhi = ganzhi,
        )
        if (year != null) {
            synchronized(snapshotCache) { snapshotCache[year] = snapshot }
        }
        return snapshot
    }
}
