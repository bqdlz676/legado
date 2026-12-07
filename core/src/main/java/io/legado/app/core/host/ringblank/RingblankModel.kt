package io.legado.app.core.host.ringblank

/**
 * 环上空态模型：纯 JVM 纯数据，本包独立声明记录、快照、事件与四态，
 * 不引用其他 host 包（siblingFree）。时间一律以 nowMs: Long 入参，不读系统钟。
 */

/**
 * 空态归因：
 * [ZeroProgress] 已加载但进度为 0；[NotLoaded] 数据源尚未加载完成；
 * [BeyondTotal] 进度越过总长；[Normal] 非空态，不展示空态文案。
 */
enum class BlankCause {
    ZeroProgress,
    NotLoaded,
    BeyondTotal,
    Normal,
}

/**
 * 空态快照：归因、文案键、建议键与是否展示空态。
 *
 * @property cause 本次归因。
 * @property copyKey 展示文案的 i18n 键；非空态为空串。
 * @property suggestionKey 行动建议的 i18n 键；非空态为空串。
 * @property shown 是否应在环上展示空态遮罩。
 */
data class BlankState(
    val cause: BlankCause,
    val copyKey: String,
    val suggestionKey: String,
    val shown: Boolean,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [RingblankHost]。 */
sealed interface RingblankEvent {

    /** 给出当前进度、总长、是否已加载与当前时刻；越界下标夹紧。 */
    data class Evaluate(
        val progress: Int,
        val total: Int,
        val loaded: Boolean,
        val nowMs: Long,
    ) : RingblankEvent

    /** 复位：清空空态判定（累计统计不清零）。 */
    data object Reset : RingblankEvent

    /** 数据源报缺 / 报错，携带原因；落 Failed。 */
    data class DataMissing(val reason: String) : RingblankEvent
}

/**
 * 本包内收口标记：
 * [PLAIN] 常规；[CLAMPED] 输入越界被夹紧；[INVALID] 非法输入被拒。
 */
enum class RingblankMark {
    PLAIN,
    CLAMPED,
    INVALID,
}

/**
 * 宿主显式四态：
 * [Ready] 常规阅读中；[Degraded] 进度越过总长；[Empty] 未加载或进度为 0；
 * [Failed] 数据源报错，携带原因。
 */
sealed interface RingblankStage {

    data object Ready : RingblankStage

    data object Degraded : RingblankStage

    data object Empty : RingblankStage

    data object Failed : RingblankStage
}
