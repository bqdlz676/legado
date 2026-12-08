package io.legado.app.core.host.chapslide

/** 章节切换平移过渡：纯 JVM 纯数据，本包独立声明记录、事件、标记与四态，不引用其他 host 包。 */

/** 滑动方向：FORWARD 向前翻页；BACKWARD 回退翻页。 */
enum class SlideDirection {
    FORWARD,
    BACKWARD,
}

/**
 * 画布配置（宽度以像素入参，纯整数）。
 *
 * @property canvasWidth 画布宽度；必须 > 0，否则落 Failed。
 */
data class SlideConfig(
    val canvasWidth: Int,
)

/**
 * 平移帧快照：oldOffset 为旧页平移距离，newOffset 为新页平移距离，夹紧不出画布。
 *
 * @property oldOffset 旧页偏移，向前为负、回退为正。
 * @property newOffset 新页偏移。
 * @property progress 当前进度 0–1000。
 * @property configured 配置是否已登记。
 */
data class SlideFrame(
    val oldOffset: Int,
    val newOffset: Int,
    val progress: Int,
    val configured: Boolean,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [ChapslideHost]。 */
sealed interface SlideEvent {
    /** 登记画布宽度；宽度非法落 Failed。 */
    data class Configure(val canvasWidth: Int) : SlideEvent

    /** 按进度与方向取样两页偏移；进度越界夹紧。nowMs 为时刻入参，供接线侧打点。 */
    data class Probe(
        val progress: Int,
        val direction: SlideDirection,
        val nowMs: Long,
    ) : SlideEvent

    /** 复位：清空配置（累计统计不清零）。 */
    data object Reset : SlideEvent
}

/** 处置标记：PLAIN 常规；FORWARD 向前；BACKWARD 回退；CLAMPED 越界夹紧；INVALID 参数非法；OFF 未配置；EDGE 命中端点。 */
enum class SlideMark {
    PLAIN,
    FORWARD,
    BACKWARD,
    CLAMPED,
    INVALID,
    OFF,
    EDGE,
}

/**
 * 宿主显式四态：[Ready] 常规；[Degraded] 发生过进度越界夹紧；[Empty] 配置未登记；[Failed] 参数非法。
 */
sealed interface SlideStage {

    data object Ready : SlideStage

    data object Degraded : SlideStage

    data object Empty : SlideStage

    data object Failed : SlideStage
}

/** 进度量程上限：进度夹紧到 [0, PROGRESS_MAX]，按此比例折算平移距离。 */
const val PROGRESS_MAX = 1000
