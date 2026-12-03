package io.legado.app.ui.font

/**
 * 字号缩放档位与行距联动状态机 · 模型 / 状态 / 事件 / 阈值契约（WB320，纯 Kotlin，
 * 平台无关，普通 JVM 单测可直接驱动）。
 *
 * 职责边界：本文件只声明档位边界契约、会话字号 / 行距模型、sealed 状态、事件与集中阈值；
 * 档位加减、边界夹取、越界拒绝与字号行距联动的纯规则收口在 [FontScaleResolver]，
 * 本层不持有可变状态、不接平台类型、不读全局配置、不做 sp→px 换算。
 *
 * 〔分域〕本件只做阅读字号档位状态判定：不做预览行框几何度量（归 [PreviewMetricCalculator]）、
 * 不做预览格字号档循环取样（归 [FontPreviewGridLayout]）、不做编辑器字号偏好读写（归
 * help/config 域）、不加载字体文件。
 *
 * 〔六类边界，全部落 sealed 分支或确定序，禁 `null` / 默认值兜底 / 静默降级〕
 * 1. 档位为负：入参 / 目标档位 < 0 → [FontScaleRejected.NegativeTier]；
 * 2. 档位越上界：档位 > 边界上界 → [FontScaleRejected.TierAboveUpperBound]；
 * 3. 字号基准为 0：基准字号 ≤ 0 → [FontScaleRejected.NonPositiveBaseSize]；
 * 4. 行距倍率为负：行距倍数 < 0 → [FontScaleRejected.NegativeSpacingRatio]；
 * 5. 步进为 0：档位调整步长 delta == 0 → [FontScaleRejected.ZeroStep]；
 * 6. 空事件序列：事件表为空 → [FontScaleRejected.EmptyEventSequence]。
 *
 * 〔规格锚点〕基准字号 18sp、行距 = 字号 × 1.8：`docs/落文-规格切片/切片-09-阅读页竖排.md:7`。
 * 逐档字号差规格未给，本件按兜底 [FontScaleLimits.SIZE_STEP_RATIO] 取值，B 段复核。
 */

/** 阈值集中区：改口径只改这里，禁在状态机分支里散落魔法数。 */
object FontScaleLimits {

    /** 基准字号（sp）：锚 `docs/落文-规格切片/切片-09-阅读页竖排.md:7`「字号：18sp」。 */
    const val DEFAULT_BASE_SIZE_SP: Float = 18f

    /** 基准行距倍数：锚 `docs/落文-规格切片/切片-09-阅读页竖排.md:7`「行距 = 字号 × 1.8」。 */
    const val DEFAULT_LINE_SPACING_RATIO: Float = 1.8f

    /**
     * 逐档字号差（兜底）：规格切片未给阅读字号逐档差；每相对基准档（档位 0）上下一档，
     * 字号按基准的本比例增减；最终字号由档位边界夹取，本件不另设字号闸。
     */
    const val SIZE_STEP_RATIO: Float = 0.10f

    /** 档位合法下界：档位序号从 0 起，负序号无对应档位。 */
    const val TIER_LOWER_BOUND: Int = 0
}

/**
 * 档位边界契约（不可变纯数据）。
 *
 * @property maxTier 档位合法上界（含本值）；必须 ≥ [FontScaleLimits.TIER_LOWER_BOUND]，
 *   否则落 [FontScaleRejected.InvalidBounds]。
 */
data class FontScaleTierBounds(
    val maxTier: Int,
)

/**
 * 单次档位输入快照（不可变），拒绝态原样回传，便于上层定位测量问题。
 *
 * @property currentTier 进入判定前的当前档位。
 * @property targetTier 本次事件请求的目标档位；步进事件回传调整意向值。
 * @property baseSizeSp 基准字号（sp）。
 * @property lineSpacingRatio 行距倍数。
 * @property maxTier 档位上界。
 */
data class FontScaleInputSnapshot(
    val currentTier: Int,
    val targetTier: Int,
    val baseSizeSp: Float,
    val lineSpacingRatio: Float,
    val maxTier: Int,
)

/**
 * 会话字号与行距（不可变纯数据；单位随入参基准字号走，本件不做 sp→px 换算）。
 *
 * @property tier 当前档位。
 * @property fontSizeSp 会话字号 = 基准字号 × (1 + 档位 × 逐档字号差)。
 * @property lineSpacingSp 会话行距 = 会话字号 × 行距倍数（字号变、行距随动，即联动口径）。
 * @property lineSpacingRatio 原样回传的行距倍数。
 */
data class FontScaleSession(
    val tier: Int,
    val fontSizeSp: Float,
    val lineSpacingSp: Float,
    val lineSpacingRatio: Float,
)

/**
 * 拒绝原因码：六类非法分支 + 边界契约非法 + 未激活各一枚显式码；
 * 不存在裸字符串原因、不存在 `null` 兜底。
 */
enum class FontScaleRejectReason {

    /** 档位为负：档位 < 0，负序号无对应档位；交调用方回传非负档位。 */
    NEGATIVE_TIER,

    /** 档位越上界：档位 > 边界上界；交调用方收敛到边界内。 */
    TIER_ABOVE_UPPER_BOUND,

    /** 字号基准为 0：基准字号 ≤ 0，字身占格无定义；交调用方回传有效正字号。 */
    NON_POSITIVE_BASE_SIZE,

    /** 行距倍率为负：负倍数会把行框翻到字身另一侧；交调用方回传非负行距倍数。 */
    NEGATIVE_SPACING_RATIO,

    /** 步进为 0：调整步长 delta == 0，档位与字号都不发生变化；交调用方给非零步长。 */
    ZERO_STEP,

    /** 空事件序列：事件表为空，无可迁移状态；交调用方回传含事件的序列。 */
    EMPTY_EVENT_SEQUENCE,

    /** 边界契约非法：上界 < 下界，档位区间无定义；交调用方先修正边界。 */
    INVALID_BOUNDS,

    /** 未激活：尚无有效基准会话就要求加档 / 落档；交调用方先发起基准初始化。 */
    STATE_NOT_ACTIVE,
}

/**
 * 状态机封闭状态（sealed 互斥，顶层声明，不嵌套），不返回 `null`、不抛业务异常。
 * 真实偏好持久化、视图回填、sp→px 换算不在本件，归装配层与对应域件。
 */
sealed interface FontScaleState {

    /** 未激活：尚无一次有效基准初始化；首次由 [FontScaleEvent.ResetRequested] 迁入。 */
    object Idle : FontScaleState

    /**
     * 已激活：边界与基准校验全部通过，会话字号 / 行距见 [session]。
     *
     * @property session 当前档位对应的会话字号与行距。
     * @property baseSizeSp 本次会话沿用的基准字号。
     */
    data class Active(
        val session: FontScaleSession,
        val baseSizeSp: Float,
    ) : FontScaleState
}

/**
 * 拒绝封闭分支（顶层 sealed interface）：输入非法，不做档位迁移、不降级；
 * 原因结构化，原始入参在 [snapshot] 保留。
 */
sealed interface FontScaleRejected : FontScaleState {

    /** 拒绝原因码，见 [FontScaleRejectReason]。 */
    val reason: FontScaleRejectReason

    /** 可读说明，带回触发分支的关键数值。 */
    val detail: String

    /** 触发拒绝时的原始输入快照。 */
    val snapshot: FontScaleInputSnapshot

    /** 档位为负：当前 / 目标档位 < 0。 */
    data class NegativeTier(
        override val reason: FontScaleRejectReason,
        override val detail: String,
        override val snapshot: FontScaleInputSnapshot,
    ) : FontScaleRejected

    /** 档位越上界：档位 > 上界。 */
    data class TierAboveUpperBound(
        override val reason: FontScaleRejectReason,
        override val detail: String,
        override val snapshot: FontScaleInputSnapshot,
    ) : FontScaleRejected

    /** 字号基准为 0：基准字号 ≤ 0。 */
    data class NonPositiveBaseSize(
        override val reason: FontScaleRejectReason,
        override val detail: String,
        override val snapshot: FontScaleInputSnapshot,
    ) : FontScaleRejected

    /** 行距倍率为负。 */
    data class NegativeSpacingRatio(
        override val reason: FontScaleRejectReason,
        override val detail: String,
        override val snapshot: FontScaleInputSnapshot,
    ) : FontScaleRejected

    /** 步进为 0。 */
    data class ZeroStep(
        override val reason: FontScaleRejectReason,
        override val detail: String,
        override val snapshot: FontScaleInputSnapshot,
    ) : FontScaleRejected

    /** 空事件序列。 */
    data class EmptyEventSequence(
        override val reason: FontScaleRejectReason,
        override val detail: String,
        override val snapshot: FontScaleInputSnapshot,
    ) : FontScaleRejected

    /** 边界契约非法：上界 < 下界。 */
    data class InvalidBounds(
        override val reason: FontScaleRejectReason,
        override val detail: String,
        override val snapshot: FontScaleInputSnapshot,
    ) : FontScaleRejected

    /** 未激活：尚无有效基准会话就要求加档 / 落档。 */
    data class StateNotActive(
        override val reason: FontScaleRejectReason,
        override val detail: String,
        override val snapshot: FontScaleInputSnapshot,
    ) : FontScaleRejected
}

/** 状态机事件。裁决请求由上层翻译为本层事件后喂给 [FontScaleResolver]；本层不直接读偏好 / 框架。 */
sealed interface FontScaleEvent {

    /**
     * 以给定基准字号与行距倍数建立基准会话，档位落 0。
     *
     * @param baseSizeSp 基准字号（sp）；≤ 0 落 [FontScaleRejectReason.NON_POSITIVE_BASE_SIZE]。
     * @param lineSpacingRatio 行距倍数；< 0 落 [FontScaleRejectReason.NEGATIVE_SPACING_RATIO]。
     */
    data class ResetRequested(
        val baseSizeSp: Float,
        val lineSpacingRatio: Float,
    ) : FontScaleEvent

    /**
     * 在当前档位上按步长调整；结果夹取到 [0, maxTier]。
     *
     * @param delta 步长（正 = 加档，负 = 减档）；== 0 落 [FontScaleRejectReason.ZERO_STEP]。
     */
    data class StepChanged(val delta: Int) : FontScaleEvent

    /**
     * 直接落到目标档位；目标越界落对应拒绝分支，不做夹取。
     *
     * @param target 目标档位；< 0 落 NEGATIVE_TIER；> 上界落 TIER_ABOVE_UPPER_BOUND。
     */
    data class TierSet(val target: Int) : FontScaleEvent
}
