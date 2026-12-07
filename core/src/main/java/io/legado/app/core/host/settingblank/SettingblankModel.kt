package io.legado.app.core.host.settingblank

/** 空态类别：无匹配 / 加载失败。 */
enum class BlankKind {

    NO_MATCH,
    LOAD_FAILED,
}

/**
 * 一条空态建议动作。
 *
 * @param actionKey 动作标识；视觉层据此回跳（如 openBookSource）
 * @param label 建议文案；上屏直接展示（如「试试书源」）
 */
data class BlankAdvice(
    val actionKey: String,
    val label: String,
)

/**
 * 装配完成的空态面板：类别 + 两条文案键 + 建议列表 + 是否可重试。
 *
 * @param kind 空态类别
 * @param titleKey 标题文案键； i18n 层按键取文案
 * @param bodyKey 正文文案键
 * @param advice 建议动作列表；顺序即上屏顺序
 * @param retryable 是否提供重试入口
 */
data class BlankPanel(
    val kind: BlankKind,
    val titleKey: String,
    val bodyKey: String,
    val advice: List<BlankAdvice>,
    val retryable: Boolean,
)

/**
 * 空态只读快照：当前面板 + 建议条数。
 *
 * @param panel 当前装配面板；未装配时为内置基线面板，不出现 null
 * @param adviceCount 面板内建议条数
 */
data class BlankState(
    val panel: BlankPanel,
    val adviceCount: Int,
)

/**
 * 空态装配状态机输入事件封闭集合。
 *
 * 视觉层只把场景判定与手势翻译成这些事件；文案键与建议兜底口径全部收口在
 * [SettingblankHost]，渲染层不得自行拼面板。
 */
sealed interface BlankEvent {

    /** 场景判定回执：按类别装配文案键与建议；[nowMs] 为当前时刻入参。 */
    data class Assess(
        val kind: BlankKind,
        val advicePool: List<BlankAdvice>,
        val nowMs: Long,
    ) : BlankEvent

    /** 点击重试：登记一次重试尝试，面板类别保持不变。 */
    data object Retry : BlankEvent

    /** 关闭空态：回到未装配初始态。 */
    data object Dismiss : BlankEvent

    /** 数据缺失回执：携带可读原因码，等待下一次判定回执恢复。 */
    data class Failure(
        val reasonCode: String,
    ) : BlankEvent

    /** 复位：回到未装配初始态；累计统计不清零。 */
    data object Reset : BlankEvent
}

/** 宿主显式状态枚举，供视觉层按态分流；与宿主四态一一对应。 */
enum class BlankStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
