package io.legado.app.core.host.thumbgap

/** 行程留白与页码映射：纯 JVM 纯整数几何，本包独立声明记录、事件与四态，不引用其他 host 包。 */

/**
 * 行程配置（像素入参，纯整数）。
 *
 * @property trackLength 轨道长度（像素），必须 > 0。
 * @property leftPad 左端留白（像素），必须 ≥ 0。
 * @property rightPad 右端留白（像素），必须 ≥ 0。
 * @property thumbWidth 滑块宽度（像素），必须 > 0。
 * @property totalPages 总页数，必须 > 0。
 */
data class GapConfig(
    val trackLength: Int,
    val leftPad: Int,
    val rightPad: Int,
    val thumbWidth: Int,
    val totalPages: Int,
)

/**
 * 行程帧快照：有效行程、千分比与落点页号一次带出，外部只读。
 *
 * @property effectiveTravel 滑块中心可移动的有效行程（像素）。
 * @property permille 页码或落点映射千分比 0–1000。
 * @property landingPage 落点页号（1 起，夹紧在总页数内）。
 * @property mappedPage 最近一次页码映射的夹紧页号。
 * @property configured 配置是否已登记。
 */
data class GapFrame(
    val effectiveTravel: Int,
    val permille: Int,
    val landingPage: Int,
    val mappedPage: Int,
    val configured: Boolean,
)

/** 事件封闭集合：壳层发动作，映射规则收口在 [ThumbgapHost]。 */
sealed interface GapEvent {
    /** 登记行程配置；任一非法落 Failed。 */
    data class Configure(
        val trackLength: Int,
        val leftPad: Int,
        val rightPad: Int,
        val thumbWidth: Int,
        val totalPages: Int,
    ) : GapEvent

    /** 页码 → 千分比；页号越界夹紧。nowMs 为时刻入参，供接线侧打点。 */
    data class Map(val page: Int, val nowMs: Long) : GapEvent

    /** 落点横坐标 → 落点页号；越界夹紧。nowMs 为时刻入参。 */
    data class Land(val pointerX: Int, val nowMs: Long) : GapEvent

    /** 复位：清空配置（累计统计不清零）。 */
    data object Reset : GapEvent
}

/** 处置标记：PLAIN 常规；CLAMPED 越界夹紧；INVALID 参数非法；OFF 未配置；EDGE 命中端点。 */
enum class GapMark {
    PLAIN,
    CLAMPED,
    INVALID,
    OFF,
    EDGE,
}

/**
 * 宿主显式四态：[Ready] 常规；[Degraded] 发生过越界夹紧；[Empty] 配置未登记；[Failed] 参数非法。
 */
sealed interface GapStage {

    data object Ready : GapStage

    data object Degraded : GapStage

    data object Empty : GapStage

    data object Failed : GapStage
}
