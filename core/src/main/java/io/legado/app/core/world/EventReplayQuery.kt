package io.legado.app.core.world

/**
 * 可回放事件条目：镜头 / 天气 / 光照引用（MAP-REPLAY-01 与 MAP-STATE-01 的接缝记录）。
 *
 * 字段口径：季节 / 天气 / 关联对象为 null 表示「不限」；时刻窗 [hourStart, hourEnd) 为
 * 当日小时区间。事件目录由内容包层装配注入，本记录只承载快照筛选所需的最小字段。
 * 不可变：字段全 `val`。
 */
data class ReplayEvent(
    val id: String,
    val season: Season?,
    val weather: Weather?,
    val objectId: String?,
    val hourStart: Double,
    val hourEnd: Double,
    /** 镜头引用（镜头机位 / 轨道键）。 */
    val camera: String,
    /** 天气 / 光照引用（天空盒 / 光照键）。 */
    val weatherRef: String,
)

/**
 * 事件回放侧只读查询：按当前时间 + 季节 + 天气 + 选中对象，从候选目录筛出可回放事件。
 *
 * 同源口径：筛选条件全部来自同一份 [WorldSnapshot]，查询器不另存状态、不直读资产源；
 * 候选目录为空或无命中时返回空表，由装配层置灰入口（MAP-REPLAY-01 kill switch），本件不崩。
 */
class EventReplayQuery(
    private val snapshot: WorldSnapshot,
) {
    /** 筛出与当前快照状态匹配的可回放事件；顺序保持入参目录序。 */
    fun filter(events: List<ReplayEvent>): List<ReplayEvent> =
        events.filter { matches(it) }

    /** 单条事件是否与当前快照匹配；null 条件为通配。 */
    private fun matches(event: ReplayEvent): Boolean {
        if (event.season != null && event.season != snapshot.season) return false
        if (event.weather != null && event.weather != snapshot.weather) return false
        if (event.objectId != null && event.objectId != snapshot.selectedObjectId) return false
        if (event.hourStart > event.hourEnd) return false
        if (snapshot.timeOfDay !in event.hourStart..event.hourEnd) return false
        return true
    }
}
