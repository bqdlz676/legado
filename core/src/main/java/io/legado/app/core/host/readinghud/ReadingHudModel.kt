package io.legado.app.core.host.readinghud

/**
 * 阅读页 HUD 状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；
 * 本包独立声明自己的读数、快照、事件、标记与三态枚举，不引用另外两个宿主包。
 */

/**
 * HUD 读数快照（不可变）。
 *
 * @property page 当前页（钳到 [1, totalPages] 后的有效页）。
 * @property totalPages 总页数；≤0 表示尚无有效目录，HUD 进 Empty 态。
 * @property percent 阅读进度，page/totalPages 截断到两位小数（0..1 区间）。
 * @property clockText 时钟文案，由 Clock 事件外部注入，Host 不取系统时钟。
 * @property battery 电量百分比，钳到 [0, 100]。
 */
data class HudInfo(
    val page: Int,
    val totalPages: Int,
    val percent: Float,
    val clockText: String,
    val battery: Int,
)

/**
 * HUD 显示快照（不可变，外部只读）。
 *
 * @property info 当前读数。
 * @property visible HUD 是否显隐；LOW_BATTERY 态下 Toggle 被忽略，保持常显。
 * @property style 仅取 "MINIMAL" / "FULL" / "LOW_BATTERY"，其余回落 MINIMAL。
 */
data class HudState(
    val info: HudInfo,
    val visible: Boolean,
    val style: String,
)

/** HUD 链封闭事件集合：视觉侧发动作，收口规则落在 [ReadingHudHost]。 */
sealed interface HudEvent {

    /** 更新页码与总页数；totalPages ≤0 进 Empty，页码越界钳制。 */
    data class Update(val page: Int, val totalPages: Int) : HudEvent

    /** 注入时钟文案；Host 不读取系统时间。 */
    data class Clock(val text: String) : HudEvent

    /** 注入电量百分比；钳到 [0, 100]，≤15 自动切 LOW_BATTERY。 */
    data class Battery(val pct: Int) : HudEvent

    /** 切换显隐；LOW_BATTERY 态下被忽略（省电优先，HUD 常显）。 */
    data object Toggle : HudEvent

    /** 手动设置样式；非法值回落 MINIMAL 计 invalid。 */
    data class SetStyle(val s: String) : HudEvent

    /** 回到初始空快照；累计统计保留不清零。 */
    data object Reset : HudEvent
}

/**
 * 本包内收口标记。
 * [PLAIN] 常规更新；
 * [CLAMPED] 页码 / 电量越界被钳制；
 * [AUTO_LOW] 低电量自动切到 LOW_BATTERY；
 * [INVALID] 样式非法回落 MINIMAL；
 * [IGNORED] LOW_BATTERY 态 Toggle 被忽略；
 * [EMPTY] 收到 totalPages ≤0 的空目录更新。
 */
enum class HudMark {
    PLAIN,
    CLAMPED,
    AUTO_LOW,
    INVALID,
    IGNORED,
    EMPTY,
}

/** 宿主三态：[Ready] 就绪；[Degraded] 出现过 clamped/autoLow/invalid；[Empty] 无有效目录；[Failed] 预留对称位。 */
enum class HudStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
