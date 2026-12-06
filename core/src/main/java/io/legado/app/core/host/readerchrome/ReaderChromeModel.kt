package io.legado.app.core.host.readerchrome

/**
 * 阅读页顶底栏（Chrome）显隐状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；
 * 本包独立声明事件与状态枚举，不引用其他 host 包。
 *
 * 时间口径：所有毫秒时刻（排期到期、心跳 nowMs）都由事件入参携带，Host 不取系统时钟，
 * 便于纯 JVM 单测回放。
 */

/**
 * 栏位显隐快照（不可变，外部只读）。
 *
 * @property topVisible 顶栏是否可见。
 * @property bottomVisible 底栏是否可见；与顶栏各自独立记录，不因对方翻转而联动。
 * @property autoHideAtMs 自动隐藏到期时刻（事件携带的毫秒值）；null 表示未排期。
 * @property suppressed 是否处于压制期；压制期内用户显隐动作被拒收。
 */
data class ChromeState(
    val topVisible: Boolean,
    val bottomVisible: Boolean,
    val autoHideAtMs: Long?,
    val suppressed: Boolean,
)

/** 事件封闭集合：视觉侧发动作，迁移规则收口在 [ReaderChromeHost]。 */
sealed interface ChromeEvent {
    /** 同时翻转顶、底栏显隐（两栏各自取反）。 */
    data object Toggle : ChromeEvent

    /** 顶底栏一并置可见。 */
    data object Show : ChromeEvent

    /** 顶底栏一并置隐藏。 */
    data object Hide : ChromeEvent

    /**
     * 排期自动隐藏：到期时刻 = atMs + delayMs。
     * 距上次交互不足顺延窗口时不重复计时（顺延），保留既有到期时刻。
     */
    data class ScheduleHide(val atMs: Long, val delayMs: Long) : ChromeEvent

    /** 心跳：nowMs 由调用方传入；到达 / 越过到期时刻即自动隐藏两栏。 */
    data class Tick(val nowMs: Long) : ChromeEvent

    /** 压制开关：on=true 期间拒收 Show / Hide / Toggle；on=false 解除压制。 */
    data class Suppress(val on: Boolean) : ChromeEvent

    /** 复位到初始快照（累计统计不清零）。 */
    data object Reset : ChromeEvent
}

/** 本包内收口标记：最近一条事件的处置结果。 */
enum class ChromeMark {
    /** 常规接受并改态。 */
    PLAIN,

    /** 压制期内被拒收。 */
    SUPPRESSED,

    /** 排期距上次交互过近，被顺延未重复计时。 */
    DEFERRED,

    /** 心跳到点自动隐藏。 */
    AUTO_HIDDEN,

    /** 已隐状态下 Hide，幂等空转。 */
    IDEMPOTENT,

    /** 非法排期参数。 */
    INVALID,
}

/**
 * 宿主显式状态。
 *
 * - [Ready] 常规；
 * - [Degraded] 有排期被顺延；
 * - [Empty] 未初始化（尚未收到任何有效事件）；
 * - [Failed] 状态不变量被破坏。
 */
enum class ChromeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
