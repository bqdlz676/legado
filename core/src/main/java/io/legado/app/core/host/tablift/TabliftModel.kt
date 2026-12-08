package io.legado.app.core.host.tablift

/**
 * 页签按压抬起纯数据模型（纯 JVM 整数计算，不做渲染、不碰触摸框架）。
 *
 * 本包收口：按压进度 0–1000 推出抬起高度 lift、阴影长度 shadowLen 与是否触发切换 toggled；
 * 进度达到阈 500 记切换，进度顶到 1000 记饱和。不持有平台类型，事件、标记、状态独立声明，
 * 不引用其他 host 包。
 */

/**
 * 按压输出快照（不可变，外部只读）。
 *
 * @property progress 当前按压进度，合法域 [0, 1000]。
 * @property lift 抬起高度（整数像素），合法域 [0, 240]。
 * @property shadowLen 阴影长度（整数像素），合法域 [0, 120]。
 * @property toggled 是否越过切换阈 500。
 */
data class TabliftState(
    val progress: Int,
    val lift: Int,
    val shadowLen: Int,
    val toggled: Boolean,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [TabliftHost]。 */
sealed interface TabliftEvent {

    /** 按压进度更新；nowMs 由壳层传入，Host 不取系统时钟。 */
    data class Press(val progress: Int, val nowMs: Long) : TabliftEvent

    /** 手指抬起：抬起高度与阴影回弹，切换结果按上次按压锁存。 */
    data class Release(val nowMs: Long) : TabliftEvent

    /** 复位：回到未按压空态。 */
    data object Reset : TabliftEvent
}

/** 本包内收口标记：常规 / 触发切换 / 饱和 / 非法 / 被拒。 */
enum class TabliftMark {

    /** 常规按压，未越阈。 */
    PLAIN,

    /** 越过切换阈 500。 */
    TOGGLED,

    /** 进度顶到 1000，抬起高度饱和。 */
    SATURATED,

    /** 进度不可解释，进 Failed。 */
    INVALID,

    /** Failed / 空态下被挡回的动作。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded（饱和）/ Empty（未按压）/ Failed（携带 reason）。 */
sealed interface TabliftStage {

    data object Ready : TabliftStage

    data object Degraded : TabliftStage

    data object Empty : TabliftStage

    data object Failed : TabliftStage
}
