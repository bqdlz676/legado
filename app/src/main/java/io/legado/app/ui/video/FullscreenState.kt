package io.legado.app.ui.video

/**
 * 播放器全屏与横竖屏切换的纯状态集合（不接播放器实例、不碰 Activity / Window / 传感器类型）。
 *
 * 〔为什么需要本文件〕接线层把用户按钮、手势与传感器回调翻译成 [FullscreenEvent]，
 * 「当前态 × 事件 → 下一态 + 应执行动作」的裁决全部收口在 [FullscreenMachine]；本文件只登记
 * 屏幕态枚举、状态语义、事件来源、拒绝 / 抑制原因码与集中阈值，视觉层与播放器层不得自改状态。
 * 纯 Kotlin，无平台依赖。
 *
 * 〔边界〕本文件不持有播放器、不读系统时钟（时间一律由事件入参 `atMs` 注入）、不做 IO；
 * 时间单位毫秒（Long）。本件只管全屏进出、横竖屏切换与旋转锁定：续播位置归 WB12
 * [PlaybackResumeState]，字幕对轨归 WB26 [SubtitleSyncState]，倍速档归 WB43 [PlaybackSpeedState]，互不重叠。
 */

/**
 * 全屏 / 内嵌 × 横竖屏的集中阈值表；规格 `docs/规格-功能与交互底层-统一.md` 无播放器全屏与
 * 横竖屏切换条文，下列数值为兜底档位（理由写在各项 KDoc），B 段可用真机样本复核后回改本表。
 */
object FullscreenPolicy {

    /**
     * 传感器反转抖动抑制窗口（毫秒）：一次传感器驱动的切换结束后，窗口内再次出现的反方向
     * 传感器信号视为抖动不回切；超过窗口仍持反向才受理。
     *
     * 兜底取值理由：规格无横竖屏防抖条文；常用传感器防抖窗口在 300–800ms 之间，取 600ms 一档
     * 覆盖设备姿态短暂翻转而不误回切，超出窗口即认为用户 / 传感器稳定指向另一方向。注意本值与
     * `docs/规格-功能与交互底层-统一.md:144` 的「三点 600ms 加载循环」无关，那是加载动画节奏。
     */
    const val JITTER_WINDOW_MS: Long = 600L

    /** 进入全屏的默认目标朝向：内嵌进全屏默认转横屏（派单规则）。 */
    val DEFAULT_ENTER_FULLSCREEN: ScreenState = ScreenState.FULLSCREEN_LANDSCAPE

    /** 退出全屏的默认回落朝向：全屏退回内嵌默认回竖屏（派单规则）。 */
    val DEFAULT_EXIT_FULLSCREEN: ScreenState = ScreenState.EMBEDDED_PORTRAIT

    /**
     * 兜底说明登记位：规格无全屏 / 横竖屏条文，[JITTER_WINDOW_MS] 与屏幕态集合为派单规则下的
     * 兜底口径，非产品规格原值；调参只改本对象与 [ScreenState] 枚举一处。
     */
    @Suppress("unused")
    const val POLICY_FALLBACK_NOTE: String =
        "兜底档位：规格无全屏横竖屏条文，抖动窗口 600ms 为传感器防抖常用档，B 段按真机样本复核"
}

/** 屏幕朝向：竖屏 / 横屏；传感器与按钮都只表达朝向，全屏与否由屏幕态另立一维。 */
enum class Orientation {
    /** 竖屏（高 > 宽）。 */
    PORTRAIT,

    /** 横屏（宽 > 高）。 */
    LANDSCAPE,
}

/** 事件来源：区分显式用户操作与被动传感器回调，锁定态只放行显式来源。 */
enum class EventSource {
    /** 用户手势（点击切换按钮、双击翻转等显式手势）。 */
    GESTURE,

    /** 被动传感器回调（陀螺仪 / 重力感应随设备姿态切换）。 */
    SENSOR,

    /** 用户显式按钮（全屏按钮、锁方向按钮、方向切换按钮）。 */
    BUTTON,
}

/**
 * 屏幕态枚举：内嵌 / 全屏两维各分竖横，另加「锁定当前」标记位。
 *
 * [LOCKED_CURRENT] 只作为锁定标记出现，不承载具体朝向；被锁定的具体布局由状态对象内的
 * `screen` 保留，禁止把 [LOCKED_CURRENT] 当作切换目标态。
 */
enum class ScreenState {
    /** 内嵌竖屏：播放器嵌在页面流内，朝向竖屏。 */
    EMBEDDED_PORTRAIT,

    /** 内嵌横屏：播放器嵌在页面流内，朝向横屏。 */
    EMBEDDED_LANDSCAPE,

    /** 全屏横屏：播放器铺满窗口，朝向横屏。 */
    FULLSCREEN_LANDSCAPE,

    /** 全屏竖屏：播放器铺满窗口，朝向竖屏。 */
    FULLSCREEN_PORTRAIT,

    /** 锁定当前：锁定标记位，不表达具体布局，禁止作为切换目标。 */
    LOCKED_CURRENT;

    /** 是否全屏布局；内嵌两态为 false，全屏两态为 true，标记位为 false。 */
    val isFullscreen: Boolean
        get() = this == FULLSCREEN_LANDSCAPE || this == FULLSCREEN_PORTRAIT

    /** 是否内嵌布局；内嵌两态为 true，全屏两态为 false，标记位为 false。 */
    val isEmbedded: Boolean
        get() = this == EMBEDDED_PORTRAIT || this == EMBEDDED_LANDSCAPE

    /** 该布局对应的朝向；[LOCKED_CURRENT] 无朝向，返回 null。 */
    val orientation: Orientation?
        get() = when (this) {
            EMBEDDED_PORTRAIT, FULLSCREEN_PORTRAIT -> Orientation.PORTRAIT
            EMBEDDED_LANDSCAPE, FULLSCREEN_LANDSCAPE -> Orientation.LANDSCAPE
            LOCKED_CURRENT -> null
        }

    /** 保留全屏 / 内嵌维度，把朝向换成 [orientation]；标记位与非法入参返回 null。 */
    fun withOrientation(orientation: Orientation): ScreenState? = when (this) {
        EMBEDDED_PORTRAIT, EMBEDDED_LANDSCAPE -> when (orientation) {
            Orientation.PORTRAIT -> EMBEDDED_PORTRAIT
            Orientation.LANDSCAPE -> EMBEDDED_LANDSCAPE
        }
        FULLSCREEN_LANDSCAPE, FULLSCREEN_PORTRAIT -> when (orientation) {
            Orientation.PORTRAIT -> FULLSCREEN_PORTRAIT
            Orientation.LANDSCAPE -> FULLSCREEN_LANDSCAPE
        }
        LOCKED_CURRENT -> null
    }
}

/**
 * 全屏 / 横竖屏裁决的封闭状态集合。
 *
 * 〔共同字段〕`screen` 为当前生效布局（锁定态下为被锁定的底层布局）；`locked` 表示方向是否
 * 被锁定：锁定后忽略传感器事件，仅接受显式按钮 / 手势。拒绝态保留触发前布局，便于复核。
 */
sealed class FullscreenState {

    /** 当前生效布局；锁定态下为被锁定的底层布局。 */
    abstract val screen: ScreenState

    /** 方向是否锁定。 */
    abstract val locked: Boolean

    /** 稳态：布局已落地、无在途切换；`lastChangeAtMs` 为最近一次布局落地时间（注入时钟）。 */
    data class Stable(
        override val screen: ScreenState,
        override val locked: Boolean,
        val lastChangeAtMs: Long,
    ) : FullscreenState()

    /** 切换中：已受理从 [from] 到 [to] 的切换，等待接线层落地后回 [TransitionComplete]。 */
    data class Transitioning(
        val from: ScreenState,
        val to: ScreenState,
        val source: EventSource,
        val startedAtMs: Long,
        override val locked: Boolean,
    ) : FullscreenState() {
        override val screen: ScreenState get() = from
    }

    /** 传感器抖动抑制：保留 [retained] 布局，待反转的朝向记在 [pending]；窗口内反转不回切。 */
    data class Suppressing(
        val retained: ScreenState,
        val pending: Orientation,
        val suppressedAtMs: Long,
        val source: EventSource,
        override val locked: Boolean,
    ) : FullscreenState() {
        override val screen: ScreenState get() = retained
    }

    /** 拒绝：组合 / 目标态非法，保留触发前布局与锁定标记，携带原因码。 */
    data class Rejected(
        val reason: FullscreenRejectReason,
        override val screen: ScreenState,
        override val locked: Boolean,
    ) : FullscreenState()
}

/**
 * 拒绝原因封闭集合；边界用显式分支带可读细节，不用 null / 默认值兜底。
 */
sealed class FullscreenRejectReason {

    /** 事件来源非法（来源无法识别或与事件语义冲突）；`detail` 记录可读细节。 */
    data class InvalidSource(val detail: String) : FullscreenRejectReason()

    /** 目标态非法（如把 [ScreenState.LOCKED_CURRENT] 当作布局目标）；`detail` 记录请求目标。 */
    data class InvalidTarget(val detail: String) : FullscreenRejectReason()

    /** 全屏 / 内嵌维度组合非法（目标与当前所处维度无法构成合法进出）；`detail` 记录组合情况。 */
    data class IllegalCombo(val detail: String) : FullscreenRejectReason()
}

/**
 * 抑制原因封闭集合；抑制不吞显式用户操作，只压被动传感器或在途切换的重复请求。
 */
sealed class SuppressReason {

    /** 传感器反转落在抖动抑制窗口内；`elapsedMs` 距上次落地毫秒，`windowMs` 为窗口常量。 */
    data class JitterReverse(val elapsedMs: Long, val windowMs: Long) : SuppressReason()

    /** 上一次切换仍在途，本次请求按在途规则抑制；`from` / `to` 为在途切换两端。 */
    data class DuringTransition(val from: ScreenState, val to: ScreenState) : SuppressReason()

    /** 锁定态下的传感器事件被忽略；显式按钮 / 手势不在此列。 */
    data class LockedSensorIgnored(val detail: String) : SuppressReason()
}

/**
 * 状态迁移事件封闭集合；接线层只能把播放器 / 传感器 / 控件回调翻译成这里的对象，
 * 迁移规则全部归 [FullscreenMachine]。
 */
sealed class FullscreenEvent {

    /** 事件来源。 */
    abstract val source: EventSource

    /** 事件发生时间（接线层注入的时钟毫秒，本状态机不读系统时钟）。 */
    abstract val atMs: Long

    /** 请求进入全屏；默认落到全屏横屏。 */
    data class EnterFullscreen(
        override val source: EventSource,
        override val atMs: Long,
    ) : FullscreenEvent()

    /** 请求退出全屏；默认回落内嵌竖屏。 */
    data class ExitFullscreen(
        override val source: EventSource,
        override val atMs: Long,
    ) : FullscreenEvent()

    /** 请求切换到指定朝向；保留当前全屏 / 内嵌维度。 */
    data class Orient(
        val orientation: Orientation,
        override val source: EventSource,
        override val atMs: Long,
    ) : FullscreenEvent()

    /** 直接请求落到指定布局态；用于接线层已知目标布局的场景，非法组合显式拒绝。 */
    data class RequestLayout(
        val requested: ScreenState,
        override val source: EventSource,
        override val atMs: Long,
    ) : FullscreenEvent()

    /** 锁定当前朝向；锁定后忽略传感器，只接受显式按钮 / 手势。 */
    data class Lock(
        override val source: EventSource,
        override val atMs: Long,
    ) : FullscreenEvent()

    /** 解除朝向锁定，恢复传感器跟随。 */
    data class Unlock(
        override val source: EventSource,
        override val atMs: Long,
    ) : FullscreenEvent()

    /** 在途切换落地完成通知；由接线层在布局真正切换完成后回调。 */
    data class TransitionComplete(override val atMs: Long) : FullscreenEvent() {
        override val source: EventSource get() = EventSource.BUTTON
    }
}

/**
 * 归并裁决出的动作；状态机只出决策，真正改布局 / 改窗口由接线层执行。
 */
sealed class FullscreenAction {

    /** 应把布局切换到 [state]。 */
    data class ApplyLayout(val state: ScreenState) : FullscreenAction()

    /** 应把锁定标记改为 [locked]。 */
    data class SetLocked(val locked: Boolean) : FullscreenAction()

    /** 状态推进但不改变布局与锁定标记。 */
    data object Keep : FullscreenAction()

    /** 事件被拒绝：非法迁移，状态原样；`reason` 说明拒绝原因。 */
    data class Rejected(val reason: FullscreenRejectReason) : FullscreenAction()

    /** 事件被抑制：抖动 / 在途 / 锁定忽略，状态原样；`reason` 说明抑制原因。 */
    data class Suppressed(val reason: SuppressReason) : FullscreenAction()
}

/**
 * 归并结果：下一态 + 接线层应执行的动作。
 *
 * @param next 迁移后的状态；非法迁移 / 被抑制时保持入参原态
 * @param action 接线层应执行的动作（切布局 / 改锁定 / 保持 / 拒绝 / 抑制）
 */
data class FullscreenResult(
    val next: FullscreenState,
    val action: FullscreenAction,
)
