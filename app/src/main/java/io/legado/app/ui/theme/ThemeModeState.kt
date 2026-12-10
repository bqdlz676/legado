package io.legado.app.ui.theme

/**
 * WB296 · 深浅色「跟随系统 / 手动锁定」判定状态机模型（纯 Kotlin，零平台依赖，不读 View / Context）。
 *
 * 为什么存在：接线层需要一处可单测的中立规则，回答三件事——跟随系统时取系统上报的明暗；
 * 手动锁定期间忽略一切系统翻转；从锁定切回跟随后立即按当前系统信号出帧。本件只承载状态
 * 快照、事件契约与拒绝原因码，推进规则收口在 [ThemeModeResolver]。
 *
 * 〔语义边界 · 禁 null 兜底〕
 *  - 自定义模式缺基准色：基准为空或基准色串空白，落 [ThemeModeRejectReason.CUSTOM_BASELINE_MISSING]。
 *  - 跟随系统时系统值非法：系统上报无法识别，落 [ThemeModeRejectReason.SYSTEM_SCHEME_INVALID]。
 *  - 模式枚举未知值：选择模式为 null 或名串未识别，落 [ThemeModeRejectReason.MODE_UNKNOWN]。
 *  - 未初始化首帧：尚无选择、尚无系统信号，落 [ThemeModeState.PendingFirstFrame] 确定序停留，不猜默认明暗。
 *  - 手动锁定期间的系统翻转：生效方案保持锁定值，翻转只留痕 [ThemeModeState.Resolved.systemFlipIgnored]。
 *
 * 〔分域〕明暗档位调度（纸白 / 护眼 / 暗色 / 纯黑四档）归
 * `core/src/main/java/io/legado/app/core/theme/ThemeTierSchedule.kt`；本件只判亮 / 暗两套
 * 生效方案与跟随 / 锁定关系，不派生档位、不调色值。
 */

/** 用户选档模式：跟随系统 / 手动锁亮 / 手动锁暗 / 自定义基准；只认枚举，不收自由串。 */
enum class ThemeUserMode {

    /** 跟随系统：按系统上报明暗出帧；系统翻转即时生效。 */
    FOLLOW_SYSTEM,

    /** 手动锁亮：固定亮色纸本，系统翻转一律忽略。 */
    LOCKED_LIGHT,

    /** 手动锁暗：固定暗色夜读，系统翻转一律忽略。 */
    LOCKED_DARK,

    /** 自定义基准：按自定义基准快照的基准明暗出帧，系统翻转忽略。 */
    CUSTOM,
}

/** 生效明暗方案：亮色纸本 / 暗色夜读；本件不出第三态，未知输入走拒绝或首帧态。 */
enum class ThemeScheme {

    /** 亮色：高明度绢纸底色。 */
    LIGHT,

    /** 暗色：低明度夜读底色。 */
    DARK,
}

/** 系统上报明暗（端口注入）：只承载合法值；非法串见 [SystemReport.Invalid]。 */
enum class SystemScheme {

    /** 系统上报亮色。 */
    LIGHT,

    /** 系统上报暗色。 */
    DARK,
}

/**
 * 系统信号快照（由接线层端口注入，本件不读系统配置）。
 *
 *  - [Reported]：系统上报合法明暗。
 *  - [Absent]：首帧尚无系统信号；不猜默认明暗。
 *  - [Invalid]：上报值无法识别；跟随模式下拒绝，锁定 / 自定义模式下忽略并留痕。
 */
sealed interface SystemReport {

    /** 系统上报合法明暗。 */
    data class Reported(val scheme: SystemScheme) : SystemReport

    /** 首帧尚无系统信号；等待首条合法上报。 */
    object Absent : SystemReport

    /** 系统上报值非法 / 未识别；[raw] 带人读取原值，不就近猜亮暗。 */
    data class Invalid(val raw: String) : SystemReport
}

/** 自定义模式基准快照：自定义主题以哪套基准明暗为底，基准色值串由接线层落色。 */
data class ThemeCustomBaseline(

    /** 基准明暗：自定义主题派生所依的亮 / 暗底。 */
    val scheme: ThemeScheme,

    /** 基准色值串（如 "#F7F1E6"）；空白 / 缺省在入口显式拒绝。 */
    val baselineColor: String,
)

/** 自定义基准槽位：非自定义模式为 [None]，避免在状态快照里塞 null。 */
sealed interface ThemeCustomBaselineSlot {

    /** 非自定义模式：无基准快照。 */
    object None : ThemeCustomBaselineSlot

    /** 自定义模式：持有基准快照。 */
    data class Defined(val baseline: ThemeCustomBaseline) : ThemeCustomBaselineSlot
}

/** 入口拒绝原因码：与 [ThemeModeState.Rejected] 分支一一对应，供上层按码提示，不靠匹配字符串猜状态。 */
enum class ThemeModeRejectReason {

    /** 跟随系统时系统上报值非法 / 未识别；不就近猜亮暗。 */
    SYSTEM_SCHEME_INVALID,

    /** 自定义模式缺基准色：基准为空或基准色串空白。 */
    CUSTOM_BASELINE_MISSING,

    /** 模式枚举未知值：选择模式为 null 或名串未识别；不猜默认档。 */
    MODE_UNKNOWN,
}

/**
 * 判定状态机终态（调用方按分支穷尽，禁 null 兜底、禁静默降级）。
 *
 * 生命周期：首帧 [PendingFirstFrame] → [Resolved]（跟随 / 锁定 / 自定义生效）/
 * [Rejected]（边界输入留痕）；[Rejected] 为终端态，后续系统信号不擦除留痕，须由新选择事件恢复。
 */
sealed interface ThemeModeState {

    /**
     * 未初始化首帧：尚无用户选择、尚无有效系统信号；确定序停留待首条事件，不猜默认明暗。
     *
     * @property lastReport 已收到的最近系统信号（首帧多为 [SystemReport.Absent]），供切回跟随时取用。
     */
    data class PendingFirstFrame(
        val lastReport: SystemReport = SystemReport.Absent,
    ) : ThemeModeState

    /**
     * 已生效：选择模式、生效方案与基准槽位齐备。
     *
     * @property selection 用户选择模式。
     * @property effective 实际生效明暗方案。
     * @property baseline 自定义基准槽位；非自定义为 [ThemeCustomBaselineSlot.None]。
     * @property lastReport 最近一次系统信号快照。
     * @property systemFlipIgnored 锁定 / 自定义期间是否收到过与生效方案相反的系统翻转；仅留痕，不改生效值。
     */
    data class Resolved(
        val selection: ThemeUserMode,
        val effective: ThemeScheme,
        val baseline: ThemeCustomBaselineSlot,
        val lastReport: SystemReport,
        val systemFlipIgnored: Boolean,
    ) : ThemeModeState

    /**
     * 拒绝：边界输入显式留痕；[reason] 归类，[message] 带人读取值，不回退默认档。
     */
    data class Rejected(
        val reason: ThemeModeRejectReason,
        val message: String,
    ) : ThemeModeState
}

/** 判定事件；本状态机无内存池，事件只携带本次输入，上一态由归约形参传入。 */
sealed interface ThemeModeEvent {

    /**
     * 用户选择模式。
     *
     * @property mode 选择模式；null 落 [ThemeModeRejectReason.MODE_UNKNOWN]。
     * @property baseline 自定义基准；非自定义模式忽略；自定义缺基准落
     * [ThemeModeRejectReason.CUSTOM_BASELINE_MISSING]。
     */
    data class SelectMode(
        val mode: ThemeUserMode?,
        val baseline: ThemeCustomBaseline?,
    ) : ThemeModeEvent

    /**
     * 收到系统明暗信号（端口注入）。
     *
     * @property report 系统信号快照。
     */
    data class ObserveSystem(val report: SystemReport) : ThemeModeEvent

    /** 按已存选择与最近系统信号重新出一帧；首帧未初始化落 [ThemeModeState.PendingFirstFrame]。 */
    object ResolveFrame : ThemeModeEvent
}
