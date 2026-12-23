package io.legado.app.core.host.thumbslide

/** 进度条拖拽滑块：纯 JVM 纯整数几何，本包独立声明记录、事件与四态，不引用其他 host 包。 */

/**
 * 轨道配置（像素入参，纯整数）。
 *
 * @property totalPages 总页数，必须 > 0。
 * @property trackLength 轨道长度（像素），必须 > 0。
 */
data class SlideTrackConfig(
    val totalPages: Int,
    val trackLength: Int,
)

/**
 * 滑块帧快照：中心坐标、滑块宽与贴边标记一次带出，外部只读。
 *
 * @property centerX 滑块中心横坐标（像素）。
 * @property thumbWidth 滑块宽度（像素）。
 * @property pasteLeft 是否贴左轨道边。
 * @property pasteRight 是否贴右轨道边。
 * @property page 夹紧后的当前页号（1 起）。
 * @property progress 页码映射千分比 0–1000。
 * @property configured 配置是否已登记。
 */
data class SlideThumbFrame(
    val centerX: Int,
    val thumbWidth: Int,
    val pasteLeft: Boolean,
    val pasteRight: Boolean,
    val page: Int,
    val progress: Int,
    val configured: Boolean,
)

/** 事件封闭集合：壳层发动作，几何推算收口在 [ThumbslideHost]。 */
sealed interface SlideThumbEvent {
    /** 登记总页数与轨道长度；任一非法落 Failed。 */
    data class Configure(val totalPages: Int, val trackLength: Int) : SlideThumbEvent

    /** 按页号取样滑块位置；页号越界夹紧。nowMs 为时刻入参，供接线侧打点。 */
    data class Probe(val page: Int, val nowMs: Long) : SlideThumbEvent

    /** 复位：清空配置（累计统计不清零）。 */
    data object Reset : SlideThumbEvent
}

/** 处置标记：PLAIN 常规；CLAMPED 页号越界夹紧；INVALID 参数非法；OFF 未配置；EDGE 命中端点。 */
enum class SlideThumbMark {
    PLAIN,
    CLAMPED,
    INVALID,
    OFF,
    EDGE,
}

/**
 * 宿主显式四态：[Ready] 常规；[Degraded] 发生过页号越界夹紧；[Empty] 配置未登记；[Failed] 参数非法。
 */
sealed interface SlideThumbStage {

    data object Ready : SlideThumbStage

    data object Degraded : SlideThumbStage

    data object Empty : SlideThumbStage

    data object Failed : SlideThumbStage
}
