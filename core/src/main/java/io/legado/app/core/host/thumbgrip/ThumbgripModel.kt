package io.legado.app.core.host.thumbgrip

/** 滑块抓取与拖动：纯 JVM 纯整数几何，本包独立声明记录、事件与四态，不引用其他 host 包。 */

/**
 * 抓取配置（像素入参，纯整数）。
 *
 * @property thumbWidth 滑块宽度（像素），必须 > 0。
 * @property trackLength 轨道长度（像素），必须 ≥ thumbWidth。
 * @property snapThreshold 吸附阈值（像素），拖动残差不超过它即回弹；必须 ≥ 0。
 */
data class GripConfig(
    val thumbWidth: Int,
    val trackLength: Int,
    val snapThreshold: Int = 8,
)

/**
 * 抓取帧快照：抓取偏移、拖动前后中心与吸附标记一次带出，外部只读。
 *
 * @property grabOffset 按下点相对滑块中心的偏移（按下点在中心右侧为正）。
 * @property oldCenter 本次拖动前的滑块中心。
 * @property center 当前滑块中心。
 * @property snapped 本次拖动是否因残差低于阈值回弹。
 * @property gripped 当前是否已抓握。
 */
data class GripFrame(
    val grabOffset: Int,
    val oldCenter: Int,
    val center: Int,
    val snapped: Boolean,
    val gripped: Boolean,
)

/** 事件封闭集合：壳层发动作，抓取规则收口在 [ThumbgripHost]。 */
sealed interface GripEvent {
    /** 登记滑块宽、轨道长与吸附阈值；任一非法落 Failed。 */
    data class Configure(
        val thumbWidth: Int,
        val trackLength: Int,
        val snapThreshold: Int = 8,
    ) : GripEvent

    /** 按下取样：记录抓取偏移；落点在滑块宽度之外记 OUTSIDE。nowMs 为时刻入参。 */
    data class Press(val pressX: Int, val nowMs: Long) : GripEvent

    /** 拖动取样：按抓取偏移反推新中心，越界夹紧；残差低于阈值回弹。nowMs 为时刻入参。 */
    data class Drag(val pointerX: Int, val nowMs: Long) : GripEvent

    /** 抬手：解除抓握（累计统计不清零）。 */
    data class Release(val nowMs: Long) : GripEvent

    /** 复位：清空配置与抓握状态。 */
    data object Reset : GripEvent
}

/** 处置标记：PLAIN 常规；INVALID 参数非法；OFF 未配置或未抓握；OUTSIDE 落点在滑块外；SNAP 回弹吸附。 */
enum class GripMark {
    PLAIN,
    INVALID,
    OFF,
    OUTSIDE,
    SNAP,
}

/**
 * 宿主显式四态：[Ready] 常规；[Degraded] 出现过滑块外按下；[Empty] 配置未登记；[Failed] 参数非法。
 */
sealed interface GripStage {

    data object Ready : GripStage

    data object Degraded : GripStage

    data object Empty : GripStage

    data object Failed : GripStage
}
