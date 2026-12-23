package io.legado.app.core.host.mapbanner

/**
 * 地图旗标状态契约（东方美学·绢帛军图；旗标随 3D 地形隆起排布，磨砂毛玻璃底衬，
 * 纯 JVM 内核，不持有 UI / 平台类型）。
 *
 * 本包与其他 host 子目录互不 import：旗标模型、状态快照、事件封闭集合、处置标记与
 * 四态枚举各自在此声明；时间由事件携带，Host 不取系统时钟。
 */

/**
 * 地图旗标快照（不可变，外部只读）。
 *
 * @property id 旗标唯一标识，聚焦与覆盖比对都按它走。
 * @property title 旗标题名，回显给接线层。
 * @property x 归一化横坐标，钳到 [0,1]（判据③）。
 * @property y 归一化纵坐标，钳到 [0,1]（判据③）。
 * @property priority 优先级；低倍缩放时仅保留 ≥2 的旗标（判据①）。
 */
data class Banner(
    val id: String,
    val title: String,
    val x: Float,
    val y: Float,
    val priority: Int,
)

/**
 * 旗标墙状态快照（不可变，外部只读）。
 *
 * @property banners 当前全量旗标。
 * @property zoom 当前缩放级别，钳到 [0.3, 4.0]（判据②）。
 * @property visible 当前可见旗标 id 列表；聚焦成功时仅保留被聚焦者。
 */
data class BannerState(
    val banners: List<Banner>,
    val zoom: Float,
    val visible: List<String>,
)

/** 事件封闭集合：数据就绪、缩放调整、聚焦、复位；迁移规则收口在 [MapBannerHost]。 */
sealed interface MapBannerEvent {
    /** 下发全量旗标；同 id 旧条目被覆盖计 overwrite（判据⑤）。 */
    data class DataReady(val list: List<Banner>) : MapBannerEvent

    /** 调整缩放级别；越界钳制（判据②）。 */
    data class SetZoom(val z: Float) : MapBannerEvent

    /** 聚焦指定旗标；不存在的 id 被拒（判据④）。 */
    data class Focus(val id: String) : MapBannerEvent

    /** 复位到空态。 */
    data object Reset : MapBannerEvent
}

/** 处置标记：常规接受 / 低倍过滤 / 越界钳制 / 同 id 覆盖 / 拒入。 */
enum class BannerMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 低倍缩放时低优先级旗标被过滤，防糊屏（判据①）。 */
    FILTERED,

    /** 缩放或坐标越界被钳回。 */
    CLAMPED,

    /** 同 id 旧条目被新数据覆盖（判据⑤）。 */
    OVERWRITE,

    /** 聚焦不存在的 id / Failed 下被挡回的动作。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded(有 filtered/clamped/overwrite) / Empty(无旗标) / Failed(携带 reason)。 */
enum class BannerStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
